package com.feliz.medfamilia.util

enum class PasswordStrength(val label: String, val score: Int) {
    VERY_WEAK("Muy débil", 0),
    WEAK("Débil", 1),
    MEDIUM("Media", 2),
    STRONG("Fuerte", 3),
    VERY_STRONG("Muy fuerte", 4);

    companion object {
        fun fromScore(score: Int): PasswordStrength = when {
            score <= 0 -> VERY_WEAK
            score == 1 -> WEAK
            score == 2 -> MEDIUM
            score == 3 -> STRONG
            else -> VERY_STRONG
        }
    }
}

object InputValidator {
    const val USERNAME_MIN = 3
    const val USERNAME_MAX = 30
    const val FULL_NAME_MIN = 2
    const val FULL_NAME_MAX = 100
    const val PASSWORD_MIN = 12
    const val PASSWORD_MAX = 64
    const val EMAIL_MAX = 254
    const val MED_NAME_MAX = 80
    const val TREATMENT_NAME_MAX = 100
    const val DESCRIPTION_MAX = 500
    const val NOTES_MAX = 1000

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val HAS_LETTER_OR_DIGIT = Regex("[\\p{L}\\p{N}]")

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) return "El correo electrónico es obligatorio"
        if (trimmed.length > EMAIL_MAX) return "El correo supera el límite de $EMAIL_MAX caracteres"
        if (!EMAIL_REGEX.matches(trimmed)) return "Ingresa un correo electrónico válido"
        return null
    }

    fun validateFullName(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.length < FULL_NAME_MIN) return "Debe tener al menos $FULL_NAME_MIN caracteres"
        if (trimmed.length > FULL_NAME_MAX) return "No puede superar los $FULL_NAME_MAX caracteres"
        if (!HAS_LETTER_OR_DIGIT.containsMatchIn(trimmed)) return "Debe contener letras o caracteres válidos"
        return null
    }

    fun validateNewPassword(password: String): String? {
        if (password.length < PASSWORD_MIN) return "La contraseña debe tener al menos $PASSWORD_MIN caracteres"
        if (password.length > PASSWORD_MAX) return "La contraseña no puede superar los $PASSWORD_MAX caracteres"
        return null
    }

    /**
     * Evalúa exclusivamente la resistencia estimada frente a intentos de adivinación,
     * de forma independiente a [validateNewPassword] (que valida requisitos mínimos de aceptación).
     */
    fun evaluatePasswordStrength(
        password: String,
        userContextInputs: List<String> = emptyList()
    ): PasswordStrength =
        PasswordStrengthEvaluator.evaluate(
            password = password,
            userContextInputs = userContextInputs,
            acceptanceValidator = ::validateNewPassword
        ).strength

    fun evaluatePasswordReport(
        password: String,
        userContextInputs: List<String> = emptyList(),
        acceptanceValidator: (String) -> String? = ::validateNewPassword
    ): PasswordStrengthReport =
        PasswordStrengthEvaluator.evaluate(
            password = password,
            userContextInputs = userContextInputs,
            acceptanceValidator = acceptanceValidator
        )

    fun validatePositiveInt(raw: String, fieldName: String): String? {
        val value = raw.toIntOrNull() ?: return "$fieldName debe ser un número entero válido"
        if (value < 0) return "$fieldName no puede ser negativo"
        return null
    }
}
