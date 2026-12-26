package com.feliz.medfamilia.util

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

sealed class AgeValidationResult {
    data class Valid(val ageYears: Int, val birthDateIso: String) : AgeValidationResult()
    data class Invalid(val title: String, val message: String) : AgeValidationResult()
}

object AgeValidator {

    const val MINIMUM_AGE = 16

    fun validateBirthDateMillis(
        birthDateMillis: Long?,
        today: LocalDate = LocalDate.now()
    ): AgeValidationResult {
        if (birthDateMillis == null) {
            return AgeValidationResult.Invalid(
                title = "Fecha de nacimiento requerida",
                message = "Selecciona tu fecha de nacimiento para continuar."
            )
        }
        val birthDate = Instant.ofEpochMilli(birthDateMillis)
            .atZone(ZoneId.of("UTC"))
            .toLocalDate()
        return validateBirthDate(birthDate, today)
    }

    fun validateBirthDate(
        birthDate: LocalDate,
        today: LocalDate = LocalDate.now()
    ): AgeValidationResult {
        if (birthDate.isAfter(today)) {
            return AgeValidationResult.Invalid(
                title = "Fecha inválida",
                message = "La fecha de nacimiento no puede ser una fecha futura."
            )
        }
        val age = Period.between(birthDate, today).years
        if (age < MINIMUM_AGE) {
            return AgeValidationResult.Invalid(
                title = "No puedes crear una cuenta todavía",
                message = "Para registrarte en MedFamily debes tener al menos 16 años. Según tu fecha de nacimiento, todavía no cumples con la edad mínima requerida."
            )
        }
        return AgeValidationResult.Valid(ageYears = age, birthDateIso = birthDate.toString())
    }
}
