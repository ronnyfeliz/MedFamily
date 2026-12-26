package com.feliz.medfamilia.util

sealed class UsernameValidationResult {
    data object Valid : UsernameValidationResult()
    data class Invalid(val message: String) : UsernameValidationResult()
}

object UsernameValidator {

    private const val MIN_LENGTH = 3
    private const val MAX_LENGTH = 30
    private val ALLOWED_REGEX = Regex("^[a-zA-Z0-9_]+$")
    private val ONLY_DIGITS_REGEX = Regex("^[0-9]+$")

    private val RESERVED_NAMES = setOf(
        "admin", "administrator", "root", "system", "support", "soporte",
        "medfamily", "medfamilia", "innovatech", "null", "undefined",
        "api", "help", "ayuda", "info", "contacto", "official", "oficial"
    )

    fun normalize(username: String): String = username.trim().lowercase()

    fun validate(username: String): UsernameValidationResult {
        val trimmed = username.trim()
        if (trimmed.isEmpty()) {
            return UsernameValidationResult.Invalid("El nombre de usuario no puede estar vacío")
        }
        if (trimmed.contains(" ")) {
            return UsernameValidationResult.Invalid("No se permiten espacios")
        }
        if (trimmed.length < MIN_LENGTH) {
            return UsernameValidationResult.Invalid("Debe tener al menos $MIN_LENGTH caracteres")
        }
        if (trimmed.length > MAX_LENGTH) {
            return UsernameValidationResult.Invalid("No puede superar los $MAX_LENGTH caracteres")
        }
        if (!ALLOWED_REGEX.matches(trimmed)) {
            return UsernameValidationResult.Invalid("Solo se permiten letras, números y guion bajo (_)")
        }
        if (ONLY_DIGITS_REGEX.matches(trimmed)) {
            return UsernameValidationResult.Invalid("No puede estar compuesto únicamente por números")
        }
        if (normalize(trimmed) in RESERVED_NAMES) {
            return UsernameValidationResult.Invalid("Este nombre de usuario está reservado por el sistema")
        }
        return UsernameValidationResult.Valid
    }
}
