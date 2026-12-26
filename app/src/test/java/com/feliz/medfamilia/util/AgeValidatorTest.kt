package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AgeValidatorTest {

    private val today = LocalDate.of(2026, 12, 9)

    @Test
    fun `user aged 15 is rejected`() {
        val birthDate = LocalDate.of(2011, 12, 9)
        val result = AgeValidator.validateBirthDate(birthDate, today)
        assertTrue(result is AgeValidationResult.Invalid)
        assertEquals("No puedes crear una cuenta todavía", (result as AgeValidationResult.Invalid).title)
    }

    @Test
    fun `user turning 16 tomorrow is rejected`() {
        val birthDate = LocalDate.of(2010, 12, 10)
        val result = AgeValidator.validateBirthDate(birthDate, today)
        assertTrue(result is AgeValidationResult.Invalid)
    }

    @Test
    fun `user turning 16 today is allowed`() {
        val birthDate = LocalDate.of(2010, 12, 9)
        val result = AgeValidator.validateBirthDate(birthDate, today)
        assertTrue(result is AgeValidationResult.Valid)
        assertEquals(16, (result as AgeValidationResult.Valid).ageYears)
    }

    @Test
    fun `user over 16 is allowed`() {
        val birthDate = LocalDate.of(2000, 5, 15)
        val result = AgeValidator.validateBirthDate(birthDate, today)
        assertTrue(result is AgeValidationResult.Valid)
        assertEquals(26, (result as AgeValidationResult.Valid).ageYears)
    }

    @Test
    fun `future birth date is rejected`() {
        val birthDate = LocalDate.of(2027, 1, 1)
        val result = AgeValidator.validateBirthDate(birthDate, today)
        assertTrue(result is AgeValidationResult.Invalid)
    }
}
