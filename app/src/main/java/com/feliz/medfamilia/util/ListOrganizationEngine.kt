package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPaymentStatus
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment
import java.text.Normalizer
import java.util.Locale

enum class CatalogViewMode(val label: String) {
    LIST("Lista"),
    GRID("Cuadrícula")
}

enum class CatalogSortOption(val label: String, val group: String) {
    NAME_ASC("Nombre: A → Z", "Orden alfabético"),
    NAME_DESC("Nombre: Z → A", "Orden alfabético"),
    START_NEWEST("Más reciente a más antiguo", "Fecha de creación o inicio"),
    START_OLDEST("Más antiguo a más reciente", "Fecha de creación o inicio"),
    END_SOONEST("Finalización más próxima", "Fecha de finalización"),
    END_FARTHEST("Finalización más lejana", "Fecha de finalización"),
    NO_END_DATE_FIRST("Sin fecha de finalización primero", "Fecha de finalización"),
    PROGRESS_HIGH("Mayor progreso a menor progreso", "Progreso"),
    PROGRESS_LOW("Menor progreso a mayor progreso", "Progreso"),
    NEXT_ACTIVITY_SOONEST("Próxima sesión / toma más cercana", "Actividad"),
    NEXT_ACTIVITY_FARTHEST("Próxima sesión / toma más lejana", "Actividad"),
    LAST_ACTIVITY_RECENT("Actividad más reciente", "Actividad"),
    LAST_ACTIVITY_OLDEST("Actividad más antigua", "Actividad"),
    STATUS_ACTIVE_FIRST("Activos primero", "Estado"),
    STATUS_PAUSED_FIRST("Pausados primero", "Estado"),
    STATUS_FINISHED_FIRST("Finalizados primero", "Estado"),
    STATUS_CANCELLED_FIRST("Cancelados primero", "Estado")
}

data class TreatmentFilterState(
    val query: String = "",
    val patientName: String = "",
    val treatmentName: String = "",
    val medicationName: String = "",
    val statusCategory: String = "", // "" | ACTIVO | PAUSADO | FINALIZADO | CANCELADO | ARCHIVADO
    val onlyWithoutEndDate: Boolean = false,
    val startDateFrom: String = "",  // yyyy-MM-dd
    val startDateTo: String = "",    // yyyy-MM-dd
    val endDateFrom: String = "",    // yyyy-MM-dd
    val endDateTo: String = ""       // yyyy-MM-dd
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            patientName.takeIf { it.isNotBlank() },
            treatmentName.takeIf { it.isNotBlank() },
            medicationName.takeIf { it.isNotBlank() },
            statusCategory.takeIf { it.isNotBlank() },
            startDateFrom.takeIf { it.isNotBlank() } ?: startDateTo.takeIf { it.isNotBlank() },
            endDateFrom.takeIf { it.isNotBlank() } ?: endDateTo.takeIf { it.isNotBlank() }
        ).size + if (onlyWithoutEndDate) 1 else 0

    val hasAnyActiveFilter: Boolean
        get() = query.isNotBlank() || activeFilterCount > 0
}

data class TherapyFilterState(
    val query: String = "",
    val patientName: String = "",
    val therapyName: String = "",
    val specialty: String = "",
    val therapistName: String = "",
    val centerName: String = "",
    val statusCategory: String = "", // "" | ACTIVE | PAUSED | FINISHED | CANCELLED | ARCHIVED
    val costFilter: String = "",     // "" | FREE | PAID | PENDING_PAYMENTS
    val sessionFilter: String = "",  // "" | HAS_PENDING | HAS_COMPLETED
    val startDateFrom: String = "",  // yyyy-MM-dd
    val startDateTo: String = "",    // yyyy-MM-dd
    val endDateFrom: String = "",    // yyyy-MM-dd
    val endDateTo: String = ""       // yyyy-MM-dd
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            patientName.takeIf { it.isNotBlank() },
            therapyName.takeIf { it.isNotBlank() },
            specialty.takeIf { it.isNotBlank() },
            therapistName.takeIf { it.isNotBlank() },
            centerName.takeIf { it.isNotBlank() },
            statusCategory.takeIf { it.isNotBlank() },
            costFilter.takeIf { it.isNotBlank() },
            sessionFilter.takeIf { it.isNotBlank() },
            startDateFrom.takeIf { it.isNotBlank() } ?: startDateTo.takeIf { it.isNotBlank() },
            endDateFrom.takeIf { it.isNotBlank() } ?: endDateTo.takeIf { it.isNotBlank() }
        ).size

    val hasAnyActiveFilter: Boolean
        get() = query.isNotBlank() || activeFilterCount > 0
}

data class TreatmentDisplayItem(
    val treatment: Treatment,
    val progress: TreatmentProgress,
    val medicationNames: List<String> = emptyList(),
    val medicationsCount: Int = medicationNames.size,
    val nextActivitySortKey: String = "", // e.g. "2026-12-15 08:00"
    val nextActivityLabel: String = "",
    val lastActivitySortKey: String = ""  // e.g. "2026-12-14 21:00" or timestamp millis padded
)

data class TherapyDisplayItem(
    val therapy: Therapy,
    val progress: TherapyProgressSummary,
    val financials: TherapyFinancialSummary,
    val sessions: List<TherapySession> = emptyList(),
    val canViewCosts: Boolean = true,
    val nextActivitySortKey: String = "",
    val nextActivityLabel: String = "",
    val lastActivitySortKey: String = ""
)

object ListOrganizationEngine {

    fun parseViewMode(raw: String): CatalogViewMode =
        CatalogViewMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CatalogViewMode.LIST

    fun parseSortOption(raw: String): CatalogSortOption =
        CatalogSortOption.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CatalogSortOption.START_NEWEST

    fun normalizeText(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
    }

    private fun dateInRange(iso: String, fromIso: String, toIso: String): Boolean {
        if (fromIso.isBlank() && toIso.isBlank()) return true
        val norm = iso.trim()
        if (norm.isBlank()) return false
        if (fromIso.isNotBlank() && norm < fromIso) return false
        if (toIso.isNotBlank() && norm > toIso) return false
        return true
    }

    fun normalizeTreatmentStatusCategory(treatment: Treatment): String {
        if (treatment.archived) return "ARCHIVADO"
        return when (treatment.estado.trim().lowercase(Locale.ROOT)) {
            "activo" -> "ACTIVO"
            "suspendido", "pausado" -> "PAUSADO"
            "finalizado", "completado" -> "FINALIZADO"
            "cancelado" -> "CANCELADO"
            else -> "ACTIVO"
        }
    }

    fun normalizeTherapyStatusCategory(therapy: Therapy): String {
        if (therapy.archived) return "ARCHIVED"
        return TherapyEngine.parseTherapyStatus(therapy.status).name
    }

    private fun buildTreatmentComparator(sort: CatalogSortOption): Comparator<TreatmentDisplayItem> {
        val tieBreaker = compareBy<TreatmentDisplayItem>(
            { normalizeText(it.treatment.nombre) },
            { it.treatment.fechaInicio },
            { it.treatment.treatmentId }
        )

        val primary: Comparator<TreatmentDisplayItem> = when (sort) {
            CatalogSortOption.NAME_ASC -> compareBy { normalizeText(it.treatment.nombre) }
            CatalogSortOption.NAME_DESC -> compareByDescending { normalizeText(it.treatment.nombre) }
            CatalogSortOption.START_NEWEST -> compareByDescending<TreatmentDisplayItem> {
                it.treatment.fechaInicio.ifBlank { "0000-00-00" }
            }.thenByDescending { it.treatment.createdAt }
            CatalogSortOption.START_OLDEST -> compareBy<TreatmentDisplayItem> {
                it.treatment.fechaInicio.ifBlank { "9999-12-31" }
            }.thenBy { if (it.treatment.createdAt > 0L) it.treatment.createdAt else Long.MAX_VALUE }
            CatalogSortOption.END_SOONEST -> compareBy {
                val effEnd = it.treatment.fechaFin.ifBlank { it.treatment.completedDate }
                effEnd.ifBlank { "9999-12-31" }
            }
            CatalogSortOption.END_FARTHEST -> compareByDescending {
                val effEnd = it.treatment.fechaFin.ifBlank { it.treatment.completedDate }
                effEnd.ifBlank { "0000-00-00" }
            }
            CatalogSortOption.NO_END_DATE_FIRST -> compareBy<TreatmentDisplayItem> {
                if (it.treatment.fechaFin.isBlank() && it.treatment.completedDate.isBlank()) 0 else 1
            }.thenBy { it.treatment.fechaFin.ifBlank { it.treatment.completedDate }.ifBlank { "9999-12-31" } }
            CatalogSortOption.PROGRESS_HIGH -> compareByDescending { it.progress.percentage }
            CatalogSortOption.PROGRESS_LOW -> compareBy { it.progress.percentage }
            CatalogSortOption.NEXT_ACTIVITY_SOONEST -> compareBy {
                it.nextActivitySortKey.ifBlank { "9999-12-31 99:99" }
            }
            CatalogSortOption.NEXT_ACTIVITY_FARTHEST -> compareByDescending {
                it.nextActivitySortKey.ifBlank { "0000-00-00 00:00" }
            }
            CatalogSortOption.LAST_ACTIVITY_RECENT -> compareByDescending {
                it.lastActivitySortKey.ifBlank { it.treatment.fechaInicio.ifBlank { "0000-00-00 00:00" } }
            }
            CatalogSortOption.LAST_ACTIVITY_OLDEST -> compareBy {
                it.lastActivitySortKey.ifBlank { it.treatment.fechaInicio.ifBlank { "9999-12-31 99:99" } }
            }
            CatalogSortOption.STATUS_ACTIVE_FIRST -> compareBy { statusPriorityTreatment(it.treatment, "ACTIVO") }
            CatalogSortOption.STATUS_PAUSED_FIRST -> compareBy { statusPriorityTreatment(it.treatment, "PAUSADO") }
            CatalogSortOption.STATUS_FINISHED_FIRST -> compareBy { statusPriorityTreatment(it.treatment, "FINALIZADO") }
            CatalogSortOption.STATUS_CANCELLED_FIRST -> compareBy { statusPriorityTreatment(it.treatment, "CANCELADO") }
        }
        return primary.then(tieBreaker)
    }

    private fun statusPriorityTreatment(treatment: Treatment, preferred: String): Int {
        val norm = normalizeTreatmentStatusCategory(treatment)
        if (norm == preferred) return 0
        return when (norm) {
            "ACTIVO" -> 1
            "PAUSADO" -> 2
            "FINALIZADO" -> 3
            "CANCELADO" -> 4
            else -> 5
        }
    }

    fun filterAndSortTreatments(
        items: List<TreatmentDisplayItem>,
        filter: TreatmentFilterState,
        sort: CatalogSortOption
    ): List<TreatmentDisplayItem> {
        val normQuery = normalizeText(filter.query)
        val normNameQuery = normalizeText(filter.treatmentName)
        val normMedQuery = normalizeText(filter.medicationName)
        val normPat = normalizeText(filter.patientName)

        return items.asSequence()
            .filter { item ->
                val tr = item.treatment
                val cat = normalizeTreatmentStatusCategory(tr)
                // Si el usuario no pidió ARCHIVADO explícitamente, no mostrar archivados por defecto salvo si elige "ARCHIVADO"
                if (filter.statusCategory.isBlank() && tr.archived) return@filter false
                if (filter.statusCategory.isNotBlank() && cat != filter.statusCategory) return@filter false

                if (normPat.isNotBlank() && normalizeText(tr.patientName) != normPat) return@filter false
                if (normNameQuery.isNotBlank() && !normalizeText(tr.nombre).contains(normNameQuery)) return@filter false
                if (normMedQuery.isNotBlank() && item.medicationNames.none { normalizeText(it).contains(normMedQuery) }) return@filter false

                if (filter.onlyWithoutEndDate && (tr.fechaFin.isNotBlank() || tr.completedDate.isNotBlank())) {
                    return@filter false
                }
                if (!dateInRange(tr.fechaInicio, filter.startDateFrom, filter.startDateTo)) return@filter false
                val endIso = tr.fechaFin.ifBlank { tr.completedDate }
                if (!dateInRange(endIso, filter.endDateFrom, filter.endDateTo)) return@filter false

                if (normQuery.isNotBlank()) {
                    val haystack = buildList {
                        add(tr.nombre)
                        add(tr.patientName)
                        add(tr.responsibleProfessional)
                        add(tr.tipoTratamiento)
                        addAll(item.medicationNames)
                    }.map { normalizeText(it) }
                    val tokens = normQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
                    if (!tokens.all { tok -> haystack.any { it.contains(tok) } }) return@filter false
                }
                true
            }
            .sortedWith(buildTreatmentComparator(sort))
            .toList()
    }

    private fun statusPriorityTherapy(therapy: Therapy, preferred: String): Int {
        val norm = normalizeTherapyStatusCategory(therapy)
        if (norm == preferred) return 0
        return when (norm) {
            TherapyStatus.ACTIVE.name -> 1
            TherapyStatus.PAUSED.name -> 2
            TherapyStatus.FINISHED.name -> 3
            TherapyStatus.CANCELLED.name -> 4
            else -> 5
        }
    }

    private fun buildTherapyComparator(sort: CatalogSortOption): Comparator<TherapyDisplayItem> {
        val tieBreaker = compareBy<TherapyDisplayItem>(
            { normalizeText(it.therapy.nombre) },
            { it.therapy.startDate },
            { it.therapy.therapyId }
        )

        val primary: Comparator<TherapyDisplayItem> = when (sort) {
            CatalogSortOption.NAME_ASC -> compareBy { normalizeText(it.therapy.nombre) }
            CatalogSortOption.NAME_DESC -> compareByDescending { normalizeText(it.therapy.nombre) }
            CatalogSortOption.START_NEWEST -> compareByDescending<TherapyDisplayItem> {
                it.therapy.startDate.ifBlank { "0000-00-00" }
            }.thenByDescending { it.therapy.createdAt }
            CatalogSortOption.START_OLDEST -> compareBy<TherapyDisplayItem> {
                it.therapy.startDate.ifBlank { "9999-12-31" }
            }.thenBy { if (it.therapy.createdAt > 0L) it.therapy.createdAt else Long.MAX_VALUE }
            CatalogSortOption.END_SOONEST -> compareBy {
                val effEnd = it.therapy.actualEndDate.ifBlank { it.therapy.estimatedEndDate }
                effEnd.ifBlank { "9999-12-31" }
            }
            CatalogSortOption.END_FARTHEST -> compareByDescending {
                val effEnd = it.therapy.actualEndDate.ifBlank { it.therapy.estimatedEndDate }
                effEnd.ifBlank { "0000-00-00" }
            }
            CatalogSortOption.NO_END_DATE_FIRST -> compareBy<TherapyDisplayItem> {
                if (it.therapy.unlimitedSessions || (it.therapy.estimatedEndDate.isBlank() && it.therapy.actualEndDate.isBlank())) 0 else 1
            }.thenBy { it.therapy.actualEndDate.ifBlank { it.therapy.estimatedEndDate }.ifBlank { "9999-12-31" } }
            CatalogSortOption.PROGRESS_HIGH -> compareByDescending { it.progress.progressPercent }
            CatalogSortOption.PROGRESS_LOW -> compareBy { it.progress.progressPercent }
            CatalogSortOption.NEXT_ACTIVITY_SOONEST -> compareBy {
                it.nextActivitySortKey.ifBlank { "9999-12-31 99:99" }
            }
            CatalogSortOption.NEXT_ACTIVITY_FARTHEST -> compareByDescending {
                it.nextActivitySortKey.ifBlank { "0000-00-00 00:00" }
            }
            CatalogSortOption.LAST_ACTIVITY_RECENT -> compareByDescending {
                it.lastActivitySortKey.ifBlank { it.therapy.startDate.ifBlank { "0000-00-00 00:00" } }
            }
            CatalogSortOption.LAST_ACTIVITY_OLDEST -> compareBy {
                it.lastActivitySortKey.ifBlank { it.therapy.startDate.ifBlank { "9999-12-31 99:99" } }
            }
            CatalogSortOption.STATUS_ACTIVE_FIRST -> compareBy { statusPriorityTherapy(it.therapy, TherapyStatus.ACTIVE.name) }
            CatalogSortOption.STATUS_PAUSED_FIRST -> compareBy { statusPriorityTherapy(it.therapy, TherapyStatus.PAUSED.name) }
            CatalogSortOption.STATUS_FINISHED_FIRST -> compareBy { statusPriorityTherapy(it.therapy, TherapyStatus.FINISHED.name) }
            CatalogSortOption.STATUS_CANCELLED_FIRST -> compareBy { statusPriorityTherapy(it.therapy, TherapyStatus.CANCELLED.name) }
        }
        return primary.then(tieBreaker)
    }

    fun filterAndSortTherapies(
        items: List<TherapyDisplayItem>,
        filter: TherapyFilterState,
        sort: CatalogSortOption
    ): List<TherapyDisplayItem> {
        val normQuery = normalizeText(filter.query)
        val normPat = normalizeText(filter.patientName)
        val normName = normalizeText(filter.therapyName)
        val normSpec = normalizeText(filter.specialty)
        val normProf = normalizeText(filter.therapistName)
        val normCenter = normalizeText(filter.centerName)

        return items.asSequence()
            .filter { item ->
                val th = item.therapy
                val cat = normalizeTherapyStatusCategory(th)
                if (filter.statusCategory.isBlank() && th.archived) return@filter false
                if (filter.statusCategory.isNotBlank() && cat != filter.statusCategory) return@filter false

                if (normPat.isNotBlank() && normalizeText(th.patientName) != normPat) return@filter false
                if (normName.isNotBlank() && !normalizeText(th.nombre).contains(normName)) return@filter false
                if (normSpec.isNotBlank() && normalizeText(th.therapyType) != normSpec) return@filter false
                if (normProf.isNotBlank()) {
                    val profMatch = (listOf(th.therapistName) + th.additionalTherapists)
                        .any { normalizeText(it) == normProf }
                    if (!profMatch) return@filter false
                }
                if (normCenter.isNotBlank() && normalizeText(th.centerName) != normCenter) return@filter false

                if (filter.costFilter.isNotBlank()) {
                    if (!item.canViewCosts) return@filter false
                    val isFree = TherapyEngine.parseCostMode(th.costMode) == TherapyCostMode.FREE
                    when (filter.costFilter) {
                        "FREE" -> if (!isFree) return@filter false
                        "PAID" -> if (isFree) return@filter false
                        "PENDING_PAYMENTS" -> if (isFree || (item.financials.pendingTotalCost <= 0.01 && item.financials.paymentStatus != TherapyPaymentStatus.OVERDUE)) return@filter false
                    }
                }

                when (filter.sessionFilter) {
                    "HAS_PENDING" -> if (item.progress.pendingCount <= 0) return@filter false
                    "HAS_COMPLETED" -> if (item.progress.completedCount <= 0) return@filter false
                }

                if (!dateInRange(th.startDate, filter.startDateFrom, filter.startDateTo)) return@filter false
                val effEnd = th.actualEndDate.ifBlank { th.estimatedEndDate }
                if (!dateInRange(effEnd, filter.endDateFrom, filter.endDateTo)) return@filter false

                if (normQuery.isNotBlank()) {
                    val haystack = (listOf(
                        th.nombre,
                        th.patientName,
                        th.therapyType,
                        th.specialty,
                        th.therapistName,
                        th.centerName
                    ) + th.additionalTherapists).map { normalizeText(it) }
                    val tokens = normQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
                    if (!tokens.all { tok -> haystack.any { it.contains(tok) } }) return@filter false
                }
                true
            }
            .sortedWith(buildTherapyComparator(sort))
            .toList()
    }
}
