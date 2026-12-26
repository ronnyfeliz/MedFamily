package com.feliz.medfamilia.util

/**
 * Validación centralizada de justificaciones obligatorias para:
 * - Reversiones de registros de administración (TOMADO / NO TOMADO -> PENDIENTE).
 * - Tomas registradas fuera de la ventana horaria configurada.
 *
 * Reutilizada por UI, ViewModels y FirebaseRepository para mantener reglas
 * consistentes en frontend y backend (alineada con `firestore.rules`).
 */
object DoseJustificationPolicy {

    const val MAX_REASON_LENGTH = 500
    const val ACTION_REVERSION = "REVERSION"
    const val ACTION_OFF_SCHEDULE = "OFF_SCHEDULE"

    const val ERR_REVERSAL_REQUIRED = "Debes indicar el motivo de la reversión."
    const val ERR_OFF_SCHEDULE_REQUIRED = "Debes indicar el motivo por el que tomaste el medicamento fuera de horario."
    const val ERR_REASON_TOO_LONG = "La justificación no puede superar los 500 caracteres."

    fun validateMandatoryReason(
        raw: String?,
        emptyErrorMessage: String = ERR_REVERSAL_REQUIRED
    ): Result<String> {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException(emptyErrorMessage))
        }
        if (clean.length > MAX_REASON_LENGTH) {
            return Result.failure(IllegalArgumentException(ERR_REASON_TOO_LONG))
        }
        return Result.success(clean)
    }

    fun validateOffScheduleReason(
        fueraDeHorario: Boolean,
        raw: String?
    ): Result<String?> {
        if (!fueraDeHorario) return Result.success(null)
        return validateMandatoryReason(raw, ERR_OFF_SCHEDULE_REQUIRED)
    }

    fun isReversalTransition(previousEstado: String, nextEstado: String): Boolean {
        val prev = previousEstado.trim().lowercase()
        val next = nextEstado.trim().lowercase()
        val prevTaken = prev == "tomado"
        val prevMissed = prev == "olvidado" || prev == "no_tomado" || prev == "no tomado"
        val nextPending = next == "pendiente"
        val nextTaken = next == "tomado"
        val nextMissed = next == "olvidado" || next == "no_tomado" || next == "no tomado"
        return ((prevTaken || prevMissed) && nextPending) ||
            (prevTaken && nextMissed) ||
            (prevMissed && nextTaken)
    }

    fun buildReversalObservation(
        previousStateLabel: String,
        newStateLabel: String,
        reason: String
    ): String {
        val clean = reason.trim()
        return if (clean.isNotEmpty()) {
            "Reversión de administración ($previousStateLabel → $newStateLabel). Motivo: $clean"
        } else {
            "Reversión de administración ($previousStateLabel → $newStateLabel)."
        }
    }
}
