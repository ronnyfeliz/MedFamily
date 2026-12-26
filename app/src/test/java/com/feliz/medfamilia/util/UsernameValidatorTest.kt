package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernameValidatorTest {

    @Test
    fun `valid username passes`() {
        assertTrue(UsernameValidator.validate("Ronny_Feliz04") is UsernameValidationResult.Valid)
    }

    @Test
    fun `normalization is lowercase and trimmed`() {
        assertEquals("ronnyfeliz", UsernameValidator.normalize("  RonnyFeliz  "))
        assertEquals("ronnyfeliz", UsernameValidator.normalize("RONNYFELIZ"))
    }

    @Test
    fun `short username fails`() {
        assertTrue(UsernameValidator.validate("ab") is UsernameValidationResult.Invalid)
    }

    @Test
    fun `long username fails`() {
        assertTrue(UsernameValidator.validate("a".repeat(31)) is UsernameValidationResult.Invalid)
    }

    @Test
    fun `username with spaces fails`() {
        assertTrue(UsernameValidator.validate("ronny feliz") is UsernameValidationResult.Invalid)
    }

    @Test
    fun `username with special chars fails`() {
        assertTrue(UsernameValidator.validate("ronny@feliz!") is UsernameValidationResult.Invalid)
    }

    @Test
    fun `only digits username fails`() {
        assertTrue(UsernameValidator.validate("123456") is UsernameValidationResult.Invalid)
    }

    @Test
    fun `reserved username fails`() {
        assertTrue(UsernameValidator.validate("Admin") is UsernameValidationResult.Invalid)
        assertTrue(UsernameValidator.validate("MedFamily") is UsernameValidationResult.Invalid)
        assertTrue(UsernameValidator.validate("Innovatech") is UsernameValidationResult.Invalid)
    }
}
