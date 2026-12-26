package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidatorTest {

    @Test
    fun `password strength enum defines five ordered security levels`() {
        assertEquals("Muy débil", PasswordStrength.VERY_WEAK.label)
        assertEquals("Débil", PasswordStrength.WEAK.label)
        assertEquals("Media", PasswordStrength.MEDIUM.label)
        assertEquals("Fuerte", PasswordStrength.STRONG.label)
        assertEquals("Muy fuerte", PasswordStrength.VERY_STRONG.label)
        assertEquals(listOf(0, 1, 2, 3, 4), PasswordStrength.entries.map { it.score })
    }

    @Test
    fun `long predictable, repetitive, and common passwords are never rated strong`() {
        val seqReport = InputValidator.evaluatePasswordReport("1234567890123456")
        assertTrue("Expected <= WEAK for 1234567890123456, got ${seqReport.strength}", seqReport.strength <= PasswordStrength.WEAK)
        assertTrue(seqReport.meetsAcceptancePolicy)
        assertTrue(
            seqReport.warning.orEmpty().contains("secuencia", ignoreCase = true) ||
                seqReport.recommendations.any { it.contains("secuencia", ignoreCase = true) }
        )

        val repReport = InputValidator.evaluatePasswordReport("aaaaaaaaaaaaaaaa")
        assertTrue("Expected <= WEAK for aaaaaaaaaaaaaaaa, got ${repReport.strength}", repReport.strength <= PasswordStrength.WEAK)
        assertTrue(repReport.meetsAcceptancePolicy)
        assertTrue(repReport.warning.orEmpty().contains("repetidos", ignoreCase = true))

        val pwd123 = InputValidator.evaluatePasswordReport("Password123!")
        assertTrue("Password123! must not be strong, got ${pwd123.strength}", pwd123.strength < PasswordStrength.STRONG)
        assertTrue(pwd123.recommendations.isNotEmpty() || !pwd123.warning.isNullOrBlank())

        assertTrue(InputValidator.evaluatePasswordStrength("123456") == PasswordStrength.VERY_WEAK)
        assertTrue(InputValidator.evaluatePasswordStrength("password1234") <= PasswordStrength.WEAK)
        assertTrue(InputValidator.evaluatePasswordStrength("Qwerty123456!") <= PasswordStrength.WEAK)
        assertTrue(InputValidator.evaluatePasswordStrength("aaaa1111BBBB") <= PasswordStrength.WEAK)
        assertTrue(InputValidator.evaluatePasswordStrength("Contrasena123!") <= PasswordStrength.MEDIUM)
    }

    @Test
    fun `personal context inputs penalize passwords derived from user profile`() {
        val personal = InputValidator.evaluatePasswordReport(
            password = "JuanPerez2026!",
            userContextInputs = listOf("Juan Pérez", "juanperez", "juan.perez@medfamily.app")
        )
        assertTrue("Expected <= WEAK when using personal name, got ${personal.strength}", personal.strength <= PasswordStrength.WEAK)
        assertTrue(personal.warning.orEmpty().contains("datos personales", ignoreCase = true))
    }

    @Test
    fun `long unpredictable passphrases and random high-entropy keys achieve strong ratings`() {
        val passphrase = InputValidator.evaluatePasswordReport("bosque-volcan-brujula-cristal-martes")
        assertTrue("Expected >= STRONG for independent passphrase, got ${passphrase.strength}", passphrase.strength >= PasswordStrength.STRONG)
        assertTrue(passphrase.meetsAcceptancePolicy)

        val veryLongPassphrase = InputValidator.evaluatePasswordReport("tango-limon-puerto-espejo-cactus-veloz")
        assertEquals(PasswordStrength.VERY_STRONG, veryLongPassphrase.strength)

        val randomHighEntropy = InputValidator.evaluatePasswordReport("K9#vQ2!mLp7\$zRx4@wB")
        assertTrue("Expected >= STRONG for random high entropy, got ${randomHighEntropy.strength}", randomHighEntropy.strength >= PasswordStrength.STRONG)
    }

    @Test
    fun `short passwords fail acceptance policy separately from security score`() {
        val shortReport = InputValidator.evaluatePasswordReport("Ab9#zQ")
        assertFalse(shortReport.meetsAcceptancePolicy)
        assertTrue(shortReport.acceptanceStatusText.contains("12", ignoreCase = true))
        assertTrue(shortReport.strength <= PasswordStrength.WEAK)
    }

    @Test
    fun `full name allows unicode and rejects symbols only`() {
        assertNull(InputValidator.validateFullName("María José Pérez-López"))
        assertNotNull(InputValidator.validateFullName("   "))
        assertNotNull(InputValidator.validateFullName("---"))
        assertNotNull(InputValidator.validateFullName("A"))
    }

    @Test
    fun `email validation rejects malformed and accepts valid`() {
        assertNull(InputValidator.validateEmail("usuario@medfamily.app"))
        assertNotNull(InputValidator.validateEmail("correo-invalido"))
        assertNotNull(InputValidator.validateEmail(""))
    }

    @Test
    fun `positive int rejects negative numbers`() {
        assertNull(InputValidator.validatePositiveInt("10", "Cantidad"))
        assertNotNull(InputValidator.validatePositiveInt("-5", "Cantidad"))
    }
}
