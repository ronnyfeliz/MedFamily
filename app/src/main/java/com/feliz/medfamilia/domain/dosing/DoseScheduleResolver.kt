package com.feliz.medfamilia.domain.dosing

import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.TreatmentStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class ScheduledDoseSlot(
    val date: String,
    val time: String,
    val prescribedQuantity: Double,
    val unit: DoseUnit,
    val customUnit: String = "",
    val planId: String,
    val planVersion: Int,
    val notes: String = ""
)

object DoseScheduleResolver {

    fun resolveForDate(
        treatmentStatus: TreatmentStatus,
        plans: List<AdministrationPlan>,
        targetDate: LocalDate
    ): List<ScheduledDoseSlot> {
        if (treatmentStatus != TreatmentStatus.ACTIVE) return emptyList()

        val activePlan = selectEffectivePlan(plans, targetDate) ?: return emptyList()
        if (activePlan.needsReview) return emptyList()
        if (activePlan.modality == DosingModality.PRN) return emptyList()

        val dateIso = targetDate.toString()

        if (activePlan.modality == DosingModality.CUSTOM_CALENDAR) {
            return activePlan.customEntries
                .filter { it.date == dateIso && it.quantity > 0.0 }
                .sortedBy { it.time }
                .map { entry ->
                    ScheduledDoseSlot(
                        date = dateIso,
                        time = entry.time,
                        prescribedQuantity = entry.quantity,
                        unit = entry.unit,
                        customUnit = entry.customUnit,
                        planId = activePlan.planId,
                        planVersion = activePlan.version,
                        notes = entry.notes
                    )
                }
        }

        if (activePlan.modality == DosingModality.PHASED || activePlan.modality == DosingModality.PROGRESSIVE) {
            val phase = activePlan.phases.firstOrNull { phase ->
                val start = runCatching { LocalDate.parse(phase.startDate) }.getOrNull() ?: return@firstOrNull false
                val end = phase.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                !targetDate.isBefore(start) && (end == null || !targetDate.isAfter(end))
            } ?: return emptyList()

            if (phase.quantity <= 0.0) return emptyList()
            if (phase.daysOfWeek.isNotEmpty() && targetDate.dayOfWeek.value !in phase.daysOfWeek) {
                return emptyList()
            }

            return phase.schedules.sorted().map { time ->
                ScheduledDoseSlot(
                    date = dateIso,
                    time = time,
                    prescribedQuantity = phase.quantity,
                    unit = phase.unit,
                    customUnit = phase.customUnit,
                    planId = activePlan.planId,
                    planVersion = activePlan.version
                )
            }
        }

        val qty = activePlan.defaultQuantity ?: return emptyList()
        if (qty <= 0.0) return emptyList()

        if (activePlan.modality == DosingModality.INTERMITTENT) {
            if (targetDate.dayOfWeek.value !in activePlan.daysOfWeek) {
                return emptyList()
            }
        }

        return activePlan.schedules.sorted().map { time ->
            ScheduledDoseSlot(
                date = dateIso,
                time = time,
                prescribedQuantity = qty,
                unit = activePlan.unit,
                customUnit = activePlan.customUnit,
                planId = activePlan.planId,
                planVersion = activePlan.version
            )
        }
    }

    fun selectEffectivePlan(plans: List<AdministrationPlan>, targetDate: LocalDate): AdministrationPlan? {
        return plans
            .filter { plan ->
                val from = runCatching { LocalDate.parse(plan.effectiveFromDate) }.getOrNull() ?: return@filter false
                val until = plan.effectiveUntilDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                !targetDate.isBefore(from) && (until == null || !targetDate.isAfter(until))
            }
            .maxByOrNull { it.version }
    }
}

object PlanVersionManager {

    fun createNewVersion(
        previousPlan: AdministrationPlan,
        newEffectiveFromDate: LocalDate,
        changeReason: String,
        updatedByUid: String,
        transform: (AdministrationPlan) -> AdministrationPlan
    ): Pair<AdministrationPlan, AdministrationPlan> {
        val prevEnd = ChronoUnit.DAYS.addTo(newEffectiveFromDate, -1).toString()
        val closedPrevious = previousPlan.copy(effectiveUntilDate = prevEnd)
        val nextVersion = transform(
            previousPlan.copy(
                version = previousPlan.version + 1,
                effectiveFromDate = newEffectiveFromDate.toString(),
                effectiveUntilDate = null,
                createdByUid = updatedByUid,
                createdAt = System.currentTimeMillis(),
                changeReason = changeReason
            )
        )
        return closedPrevious to nextVersion
    }
}

object LegacyMedicationAdapter {

    private val NUMBER_REGEX = Regex("^(\\d+(?:[.,]\\d+)?)\\s*(.*)$")

    fun toAdministrationPlan(
        medication: Medication,
        rawDose: String = "",
        schedules: List<String> = emptyList(),
        treatmentId: String = "",
        effectiveFromDate: String = LocalDate.now().toString()
    ): AdministrationPlan {
        val rawDosis = rawDose.trim()
        val match = NUMBER_REGEX.find(rawDosis)
        val parsedQty = match?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
        val unitText = match?.groupValues?.get(2)?.trim()?.lowercase().orEmpty()
            .ifBlank { medication.tipo.trim().lowercase() }

        val unit = when {
            unitText.contains("ml") || unitText.contains("mililitro") -> DoseUnit.ML
            unitText.contains("gota") -> DoseUnit.DROPS
            unitText.contains("cápsula") || unitText.contains("capsula") -> DoseUnit.CAPSULES
            unitText.contains("sobre") -> DoseUnit.SACHETS
            unitText.contains("inyecci") -> DoseUnit.INJECTIONS
            unitText.contains("aplicaci") -> DoseUnit.APPLICATIONS
            unitText.contains("pastilla") || unitText.contains("tableta") || unitText.contains("comp") -> DoseUnit.TABLETS
            unitText.isNotBlank() -> DoseUnit.OTHER
            else -> DoseUnit.TABLETS
        }

        val needsReview = parsedQty == null || parsedQty <= 0.0

        return AdministrationPlan(
            planId = "legacy_${medication.medicationId}",
            userId = medication.userId,
            patientId = medication.patientId,
            treatmentId = treatmentId,
            medicationId = medication.medicationId,
            version = 1,
            effectiveFromDate = effectiveFromDate,
            modality = DosingModality.FIXED,
            unit = unit,
            customUnit = if (unit == DoseUnit.OTHER) unitText else "",
            presentation = medication.tipo,
            defaultQuantity = if (needsReview) null else parsedQty,
            schedules = schedules,
            needsReview = needsReview
        )
    }
}

data class ScheduledAdherenceSummary(
    val totalScheduled: Int,
    val takenAsPrescribed: Int,
    val takenDifferentDose: Int,
    val notTaken: Int,
    val pending: Int,
    val adherencePercent: Int
)

data class PrnUsageSummary(
    val totalAdministrations: Int,
    val totalQuantityAdministered: Double,
    val reasons: List<String>
)

object AdherenceReportCalculator {

    fun calculateScheduled(logs: List<com.feliz.medfamilia.data.model.AdministrationLog>): ScheduledAdherenceSummary {
        val scheduled = logs.filter { it.prnReason.isBlank() && it.supersededByLogId == null }
        val asPrescribed = scheduled.count { it.status == com.feliz.medfamilia.data.model.AdministrationStatus.TAKEN_AS_PRESCRIBED }
        val diffDose = scheduled.count { it.status == com.feliz.medfamilia.data.model.AdministrationStatus.TAKEN_DIFFERENT_DOSE }
        val notTaken = scheduled.count { it.status == com.feliz.medfamilia.data.model.AdministrationStatus.NOT_TAKEN }
        val pending = scheduled.count { it.status == com.feliz.medfamilia.data.model.AdministrationStatus.PENDING }
        val completed = asPrescribed + diffDose
        val denominator = completed + notTaken
        val pct = if (denominator > 0) (completed * 100) / denominator else 0
        return ScheduledAdherenceSummary(
            totalScheduled = scheduled.size,
            takenAsPrescribed = asPrescribed,
            takenDifferentDose = diffDose,
            notTaken = notTaken,
            pending = pending,
            adherencePercent = pct
        )
    }

    fun calculatePrn(logs: List<com.feliz.medfamilia.data.model.AdministrationLog>): PrnUsageSummary {
        val prnLogs = logs.filter { it.prnReason.isNotBlank() && it.supersededByLogId == null }
        return PrnUsageSummary(
            totalAdministrations = prnLogs.size,
            totalQuantityAdministered = prnLogs.sumOf { it.administeredQuantity },
            reasons = prnLogs.map { it.prnReason }.distinct()
        )
    }
}
