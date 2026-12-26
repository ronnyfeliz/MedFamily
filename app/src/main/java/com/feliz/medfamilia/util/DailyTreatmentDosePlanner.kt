package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.model.TreatmentStatus
import com.feliz.medfamilia.domain.dosing.DoseScheduleResolver
import java.time.LocalDate

/**
 * Unifica de forma pura (sin dependencias de Android/Firestore) los planes de dosificación
 * (`AdministrationPlan`) y los horarios clásicos (`MedicationSchedule`) al generar los
 * registros diarios (`MedicationLog`) de un tratamiento.
 *
 * Garantías:
 * 1. Respeta estrictamente el ámbito (`familyId == ""` solo planes propios; `familyId != ""` solo de esa familia).
 * 2. Nunca modifica historiales ni dosis existentes.
 * 3. Deduplica por `(medicationId, horaProgramada normalizada)` y por `logId` determinista.
 * 4. Si un medicamento tiene un plan vigente no-PRN y sin `needsReview`, prioriza las tomas del plan;
 *    si su plan vigente es PRN o requiere revisión, no inventa registros diarios fijos desde horarios antiguos.
 */
object DailyTreatmentDosePlanner {

    fun buildPlanScheduleKey(normalizedTimeHhMm: String): String =
        "plan_${normalizedTimeHhMm.trim()}"

    fun buildPlanLogId(medicationId: String, normalizedTimeHhMm: String, dateIso: String): String {
        val cleanMed = medicationId.trim()
        val compactTime = normalizedTimeHhMm.trim().replace(":", "")
        val cleanDate = dateIso.trim()
        if (cleanMed.isBlank() || compactTime.isBlank() || cleanDate.isBlank()) return ""
        return "${cleanMed}_plan_${compactTime}_$cleanDate"
    }

    fun filterScopedPlans(
        plans: List<AdministrationPlan>,
        treatmentFamilyId: String,
        currentUid: String
    ): List<AdministrationPlan> = plans.filter { plan ->
        if (treatmentFamilyId.isBlank()) {
            plan.familyId.isBlank() && (currentUid.isBlank() || plan.userId == currentUid)
        } else {
            plan.familyId == treatmentFamilyId
        }
    }

    fun planMissingDailyLogs(
        date: LocalDate,
        treatmentId: String,
        familyId: String,
        uid: String,
        medications: List<TreatmentMedication>,
        existingLogs: List<MedicationLog>,
        schedulesByMed: Map<String, List<MedicationSchedule>>,
        plansByMed: Map<String, List<AdministrationPlan>>,
        scheduledAtMillisProvider: (String, String) -> Long? = { d, h ->
            DoseAutoClosurePolicy.computeScheduledAtMillis(d, h)
        }
    ): List<MedicationLog> {
        val dateIso = date.toString()
        val existingLogIds = existingLogs.map { it.logId }.filter { it.isNotBlank() }.toMutableSet()
        val existingMedTimeKeys = existingLogs.mapNotNull { log ->
            val t = MedicationNotificationPolicy.normalizeHhMm(log.horaProgramada)
            if (log.medicationId.isBlank() || t.isBlank()) null else "${log.medicationId}|$t"
        }.toMutableSet()

        val generated = mutableListOf<MedicationLog>()

        for (med in medications) {
            val scopedPlans = filterScopedPlans(plansByMed[med.medicationId].orEmpty(), familyId, uid)
            val effectivePlan = DoseScheduleResolver.selectEffectivePlan(scopedPlans, date)

            if (effectivePlan != null) {
                if (effectivePlan.needsReview || effectivePlan.modality == DosingModality.PRN) {
                    continue
                }
                val slots = DoseScheduleResolver.resolveForDate(
                    treatmentStatus = TreatmentStatus.ACTIVE,
                    plans = scopedPlans,
                    targetDate = date
                )
                for (slot in slots) {
                    val normTime = MedicationNotificationPolicy.normalizeHhMm(slot.time)
                    if (normTime.isBlank()) continue
                    val medTimeKey = "${med.medicationId}|$normTime"
                    val logId = buildPlanLogId(med.medicationId, normTime, dateIso)
                    if (logId.isBlank() || logId in existingLogIds || medTimeKey in existingMedTimeKeys) {
                        continue
                    }
                    existingLogIds += logId
                    existingMedTimeKeys += medTimeKey
                    generated += MedicationLog(
                        logId = logId,
                        medicationId = med.medicationId,
                        scheduleId = buildPlanScheduleKey(normTime),
                        treatmentId = treatmentId,
                        familyId = familyId,
                        userId = uid,
                        fecha = dateIso,
                        horaProgramada = normTime,
                        ventanaFin = MedicationFormSpec.defaultWindowEnd(normTime),
                        estado = "pendiente",
                        medicationName = med.nombre,
                        medicationType = med.tipo,
                        scheduledAtMillis = scheduledAtMillisProvider(dateIso, normTime) ?: 0L
                    )
                }
                continue
            }

            // Sin plan vigente para esta fecha: usar horarios clásicos (`medication_schedule`).
            val schedules = schedulesByMed[med.medicationId].orEmpty()
                .filter { RecordVisibility.isActive(it) && MedicationFormSpec.shouldRemindOnDate(it, date) }
            for (schedule in schedules) {
                val normTime = MedicationNotificationPolicy.normalizeHhMm(schedule.horaProgramada)
                if (normTime.isBlank()) continue
                val medTimeKey = "${med.medicationId}|$normTime"
                val logId = MedicationNotificationPolicy.buildDeterministicLogId(
                    med.medicationId,
                    schedule.scheduleId,
                    dateIso
                )
                if (logId.isBlank() || logId in existingLogIds || medTimeKey in existingMedTimeKeys) {
                    continue
                }
                existingLogIds += logId
                existingMedTimeKeys += medTimeKey
                generated += MedicationLog(
                    logId = logId,
                    medicationId = med.medicationId,
                    scheduleId = schedule.scheduleId,
                    treatmentId = treatmentId,
                    familyId = familyId,
                    userId = uid,
                    fecha = dateIso,
                    horaProgramada = schedule.horaProgramada,
                    ventanaFin = schedule.ventanaFin,
                    estado = "pendiente",
                    medicationName = med.nombre,
                    medicationType = med.tipo,
                    scheduledAtMillis = scheduledAtMillisProvider(dateIso, schedule.horaProgramada) ?: 0L
                )
            }
        }

        return generated
    }

    /**
     * Reconcilia candidatos recién generados con el estado autoritativo devuelto por
     * Firestore: jamás reemplaza un registro existente (`tomado`, `olvidado`, `pendiente`
     * o revertido) ni duplica por `(medicationId, horaProgramada normalizada)`.
     */
    fun reconcileWithAuthoritativeLogs(
        authoritativeLogs: List<MedicationLog>,
        candidates: List<MedicationLog>
    ): List<MedicationLog> {
        val byId = LinkedHashMap<String, MedicationLog>()
        val medTimeSeen = mutableSetOf<String>()
        authoritativeLogs.forEach { log ->
            if (log.logId.isNotBlank()) byId[log.logId] = log
            val t = MedicationNotificationPolicy.normalizeHhMm(log.horaProgramada)
            if (log.medicationId.isNotBlank() && t.isNotBlank()) {
                medTimeSeen += "${log.medicationId}|$t"
            }
        }
        candidates.forEach { candidate ->
            val t = MedicationNotificationPolicy.normalizeHhMm(candidate.horaProgramada)
            val key = if (candidate.medicationId.isNotBlank() && t.isNotBlank()) {
                "${candidate.medicationId}|$t"
            } else ""
            if (candidate.logId in byId) return@forEach
            if (key.isNotBlank() && key in medTimeSeen) return@forEach
            if (candidate.logId.isNotBlank()) byId[candidate.logId] = candidate
            if (key.isNotBlank()) medTimeSeen += key
        }
        return byId.values.toList()
    }
}
