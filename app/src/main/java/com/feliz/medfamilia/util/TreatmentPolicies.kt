package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import com.feliz.medfamilia.data.model.TreatmentSuspension
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Reglas puras del ciclo de vida de un tratamiento y de la propiedad.
 */
object TreatmentPolicies {

    /** Propietario principal; retrocompatible con documentos antiguos. */
    fun ownerId(treatment: Treatment): String =
        treatment.ownerId.ifBlank {
            treatment.createdBy.ifBlank { treatment.userId }
        }

    fun isOwner(treatment: Treatment, uid: String): Boolean =
        uid.isNotBlank() && ownerId(treatment) == uid

    fun isFinalized(treatment: Treatment): Boolean =
        treatment.archived ||
            treatment.estado.equals("Finalizado", ignoreCase = true) ||
            treatment.estado.equals("Completado", ignoreCase = true) ||
            treatment.estado.equals("Archivado", ignoreCase = true)

    fun isCompleted(treatment: Treatment): Boolean =
        treatment.estado.equals("Completado", ignoreCase = true)

    fun isSuspended(treatment: Treatment): Boolean =
        !isFinalized(treatment) && treatment.estado.equals("Suspendido", ignoreCase = true)

    fun isActive(treatment: Treatment): Boolean =
        !isFinalized(treatment) && !isSuspended(treatment)

    /** Las administraciones solo se registran con el tratamiento activo. */
    fun canRegisterAdministrations(treatment: Treatment): Boolean =
        isActive(treatment)

    /** La configuracion general no se modifica tras finalizar. */
    fun canEdit(treatment: Treatment): Boolean = isActive(treatment)

    /** Eliminar una familia es una operacion exclusiva del propietario. */
    fun canDeleteFamily(family: Family, uid: String): Boolean =
        FamilySuccessionPolicy.isOwner(family, uid)

    /**
     * Convierte un tratamiento compartido en privado de su creador original.
     * No duplica el registro ni altera fechas, historial o auditoria.
     */
    fun privatize(treatment: Treatment): Treatment {
        val owner = ownerId(treatment)
        return treatment.copy(
            familyId = "",
            userId = owner,
            ownerId = owner,
            createdBy = treatment.createdBy.ifBlank { owner }
        )
    }

    /**
     * La autoridad principal (finalizar, suspender, reactivar, reabrir,
     * desvincular, cambiar propiedad) pertenece al propietario original.
     */
    fun canManage(treatment: Treatment, uid: String): Boolean = isOwner(treatment, uid)
}

enum class TreatmentShareDecision {
    AUTO_SHARE,
    REQUIRES_APPROVAL,
    ALREADY_SHARED,
    FORBIDDEN
}

/** Reglas puras para compartir o vincular tratamientos con una familia sin duplicar registros. */
object TreatmentSharePolicy {

    fun evaluateShareEligibility(
        treatment: Treatment?,
        targetFamily: Family,
        permCtx: EffectiveFamilyPermissionContext?,
        uid: String,
        isNewDraft: Boolean = false
    ): TreatmentShareDecision {
        if (uid.isBlank() || targetFamily.familyId.isBlank() || targetFamily.deleted) {
            return TreatmentShareDecision.FORBIDDEN
        }
        if (!isNewDraft && (treatment == null || !TreatmentPolicies.canManage(treatment, uid))) {
            return TreatmentShareDecision.FORBIDDEN
        }
        if (treatment != null && treatment.familyId == targetFamily.familyId && targetFamily.familyId.isNotBlank()) {
            return TreatmentShareDecision.ALREADY_SHARED
        }
        if (permCtx == null || permCtx.isSuspended) {
            return TreatmentShareDecision.FORBIDDEN
        }
        if (permCtx.isPrimaryAdmin) {
            return TreatmentShareDecision.AUTO_SHARE
        }
        if (targetFamily.requireTreatmentShareApproval) {
            return TreatmentShareDecision.REQUIRES_APPROVAL
        }
        if (!permCtx.permissions.treatLinkToFamily) {
            return TreatmentShareDecision.REQUIRES_APPROVAL
        }
        return TreatmentShareDecision.AUTO_SHARE
    }

    fun canApproveShareRequest(permCtx: EffectiveFamilyPermissionContext?): Boolean {
        if (permCtx == null || permCtx.isSuspended) return false
        return permCtx.isPrimaryAdmin || permCtx.permissions.treatApproveRequests
    }

    fun canRejectShareRequest(permCtx: EffectiveFamilyPermissionContext?): Boolean {
        if (permCtx == null || permCtx.isSuspended) return false
        return permCtx.isPrimaryAdmin || permCtx.permissions.treatRejectRequests
    }

    fun evaluateRequestResponsePermission(
        family: Family?,
        request: TreatmentShareRequest,
        permCtx: EffectiveFamilyPermissionContext?,
        actorUid: String,
        approve: Boolean
    ): Result<Unit> {
        if (actorUid.isBlank() || permCtx == null || family == null) {
            return Result.failure(SecurityException("No tienes membresía activa en esta familia."))
        }
        if (permCtx.isSuspended) {
            return Result.failure(SecurityException("Tus permisos en esta familia están suspendidos."))
        }
        if (request.status != "PENDING") {
            return Result.failure(IllegalStateException("Esta solicitud ya fue procesada (${request.status})."))
        }
        if (approve) {
            if (!canApproveShareRequest(permCtx)) {
                return Result.failure(SecurityException("No tienes permiso para aprobar solicitudes de tratamientos."))
            }
            if (request.requestedByUid == actorUid && !family.allowSelfTreatmentShareApproval) {
                return Result.failure(
                    SecurityException("No puedes aprobar tu propia solicitud salvo que el administrador principal habilite esa política.")
                )
            }
        } else {
            if (!canRejectShareRequest(permCtx)) {
                return Result.failure(SecurityException("No tienes permiso para rechazar solicitudes de tratamientos."))
            }
        }
        return Result.success(Unit)
    }

    fun canCancelShareRequest(
        request: TreatmentShareRequest,
        permCtx: EffectiveFamilyPermissionContext?,
        actorUid: String
    ): Boolean {
        if (actorUid.isBlank() || request.status != "PENDING") return false
        if (request.requestedByUid == actorUid) return true
        return permCtx != null && !permCtx.isSuspended && permCtx.isPrimaryAdmin
    }

    fun familyInitials(familyName: String): String {
        val parts = familyName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "FM"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        }
    }
}

/**
 * Calculo del tiempo transcurrido de un tratamiento.
 *
 * Distingue tiempo calendario de tiempo efectivo (sin contar suspensiones) y
 * usa fechas reales de calendario, nunca promedios de 30 días.
 */
object TreatmentTimeCalculator {

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val fallbackFormatters = listOf(
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("d/M/yyyy")
    )

    fun parseDate(value: String?): LocalDate? {
        if (value.isNullOrBlank()) return null
        val trimmed = value.trim()
        runCatching { return LocalDate.parse(trimmed, formatter) }
        for (fmt in fallbackFormatters) {
            runCatching { return LocalDate.parse(trimmed, fmt) }
        }
        return null
    }

    fun calendarText(treatment: Treatment, today: LocalDate = LocalDate.now()): String {
        val start = parseDate(treatment.fechaInicio) ?: return ""
        val end = effectiveEndDate(treatment, today)
        if (end.isBefore(start)) return ""
        return formatPeriod(Period.between(start, end))
    }

    fun effectiveText(treatment: Treatment, today: LocalDate = LocalDate.now()): String {
        val start = parseDate(treatment.fechaInicio) ?: return ""
        val end = effectiveEndDate(treatment, today)
        if (end.isBefore(start)) return ""
        val days = effectiveDays(start, end, treatment.suspensions)
        return formatTotalDays(days)
    }

    /**
     * Fecha en la que se detiene el contador. Un tratamiento activo muestra el
     * tiempo transcurrido hasta hoy aunque tenga una fecha fin prevista; un
     * finalizado se detiene en su fecha efectiva y un archivado en su archivo.
     */
    fun effectiveEndDate(treatment: Treatment, today: LocalDate = LocalDate.now()): LocalDate {
        if (treatment.estado.equals("Completado", ignoreCase = true)) {
            return parseDate(treatment.completedDate) ?: parseDate(treatment.fechaFin) ?: today
        }
        if (treatment.estado.equals("Finalizado", ignoreCase = true)) {
            return parseDate(treatment.fechaFin) ?: today
        }
        if (treatment.archived) {
            return archivedDate(treatment) ?: today
        }
        return today
    }

    private fun archivedDate(treatment: Treatment): LocalDate? {
        val millis = treatment.deletedAt ?: return null
        if (millis <= 0L) return null
        return Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
    }

    /**
     * Dias efectivos = dias calendario menos la interseccion con cada periodo
     * de suspension. Una suspension indefinida abierta se extiende hasta hoy.
     */
    fun effectiveDays(
        start: LocalDate,
        end: LocalDate,
        suspensions: List<TreatmentSuspension>
    ): Long {
        val total = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0L)
        if (suspensions.isEmpty()) return total
        var suspended = 0L
        for (period in suspensions) {
            val from = parseDate(period.fromDate) ?: continue
            val to = if (period.indefinite || period.toDate.isBlank()) {
                end
            } else {
                parseDate(period.toDate) ?: end
            }
            val overlapStart = maxOf(start, from)
            val overlapEnd = minOf(end, to)
            if (overlapEnd.isAfter(overlapStart) || overlapEnd == overlapStart) {
                suspended += ChronoUnit.DAYS.between(overlapStart, overlapEnd).coerceAtLeast(0L)
            }
        }
        return (total - suspended).coerceAtLeast(0L)
    }

    fun formatPeriod(period: Period): String {
        // Para duraciones cortas se usan semanas reales (3 semanas).
        if (period.years == 0 && period.months == 0 && period.days >= 7) {
            val weeks = period.days / 7
            val rest = period.days % 7
            val base = plural(weeks, "semana", "semanas")
            return if (rest > 0) "$base y ${plural(rest, "día", "días")}" else base
        }
        val parts = mutableListOf<String>()
        if (period.years > 0) parts += plural(period.years, "año", "años")
        if (period.months > 0) parts += plural(period.months, "mes", "meses")
        if (period.days > 0) parts += plural(period.days, "día", "días")
        if (parts.isEmpty()) return "0 días"
        // Regla de estilo: 3 años, 2 meses y 10 días.
        return if (parts.size == 1) parts[0]
        else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
    }

    fun formatTotalDays(days: Long): String {
        if (days <= 0L) return "0 días"
        if (days < 7L) return plural(days.toInt(), "día", "días")
        if (days < 30L) {
            val weeks = (days / 7L).toInt()
            val rest = (days % 7L).toInt()
            val base = plural(weeks, "semana", "semanas")
            return if (rest > 0) "$base y ${plural(rest, "día", "días")}" else base
        }
        val years = (days / 365L).toInt()
        val months = ((days % 365L) / 30L).toInt()
        val rest = ((days % 365L) % 30L).toInt()
        val parts = mutableListOf<String>()
        if (years > 0) parts += plural(years, "año", "años")
        if (months > 0) parts += plural(months, "mes", "meses")
        if (rest > 0) parts += plural(rest, "día", "días")
        if (parts.isEmpty()) return "0 días"
        return if (parts.size == 1) parts[0]
        else parts.dropLast(1).joinToString(", ") + " y " + parts.last()
    }

    private fun plural(value: Int, singular: String, plural: String): String =
        if (value == 1) "1 $singular" else "$value $plural"
}
