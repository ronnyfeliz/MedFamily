package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackPolicyTest {

    @Test
    fun `parseCategory resolves valid values and defaults to ERROR`() {
        assertEquals(FeedbackCategory.ERROR, FeedbackPolicy.parseCategory("error"))
        assertEquals(FeedbackCategory.SUGGESTION, FeedbackPolicy.parseCategory("SUGGESTION"))
        assertEquals(FeedbackCategory.OPINION, FeedbackPolicy.parseCategory("Opinion"))
        assertEquals(FeedbackCategory.ERROR, FeedbackPolicy.parseCategory("desconocida"))
        assertEquals(FeedbackCategory.ERROR, FeedbackPolicy.parseCategory(null))
    }

    @Test
    fun `validate enforces rating for opinion and message bounds for all types`() {
        assertNotNull(
            FeedbackPolicy.validate(FeedbackDraft(category = FeedbackCategory.OPINION, rating = 0, message = "Me encanta"))
        )
        assertNull(
            FeedbackPolicy.validate(FeedbackDraft(category = FeedbackCategory.OPINION, rating = 5, message = "Muy buena app"))
        )
        assertNotNull(
            FeedbackPolicy.validate(FeedbackDraft(category = FeedbackCategory.ERROR, message = "abc"))
        )
        assertNull(
            FeedbackPolicy.validate(FeedbackDraft(category = FeedbackCategory.SUGGESTION, message = "Añadir modo compacto"))
        )
        assertNotNull(
            FeedbackPolicy.validate(FeedbackDraft(category = FeedbackCategory.ERROR, message = "a".repeat(3001)))
        )
    }

    @Test
    fun `buildJsonPayload safely escapes quotes newlines and omits device info when disabled`() {
        val json = FeedbackPolicy.buildJsonPayload(
            draft = FeedbackDraft(
                category = FeedbackCategory.ERROR,
                subject = "Fallo \"grave\"",
                module = "Chat familiar",
                steps = "1. Abrir\n2. Pulsar",
                message = "Se cierra con \\barra",
                allowContact = true,
                includeDeviceInfo = false
            ),
            appKey = "secret_key",
            uid = "u1",
            userName = "Ronny",
            userEmail = "r@example.com",
            appVersion = "1.0.1",
            deviceInfo = "Pixel 8"
        )
        assertTrue(json.contains(""""category":"ERROR""""))
        assertTrue(json.contains(""""subject":"Fallo \"grave\"""""))
        assertTrue(json.contains(""""steps":"1. Abrir\n2. Pulsar""""))
        assertTrue(json.contains(""""message":"Se cierra con \\barra""""))
        assertTrue(!json.contains("deviceInfo"))
        assertTrue(!json.contains("appVersion"))
    }

    @Test
    fun `parseBackendResponse interprets success, backend error, and HTTP errors`() {
        val ok = FeedbackPolicy.parseBackendResponse(200, """{"ok":true,"messageId":42}""")
        assertTrue(ok.isSuccess)

        val err = FeedbackPolicy.parseBackendResponse(200, """{"ok":false,"error":"No autorizado."}""")
        assertTrue(err.isFailure)
        assertEquals("No autorizado.", err.exceptionOrNull()?.message)

        val htmlErr = FeedbackPolicy.parseBackendResponse(503, "<html>Unavailable</html>")
        assertTrue(htmlErr.isFailure)
        assertTrue(htmlErr.exceptionOrNull()?.message.orEmpty().contains("503"))
    }

    @Test
    fun `formatUsernameHandle and resolveFeedbackUserField keep handle distinct from full name`() {
        assertEquals("@ronnyfeliz", FeedbackPolicy.formatUsernameHandle("ronnyfeliz"))
        assertEquals("@ronnyfeliz", FeedbackPolicy.formatUsernameHandle("  @@ronnyfeliz  "))
        assertEquals("", FeedbackPolicy.formatUsernameHandle("   "))
        assertEquals("@ronnyfeliz", FeedbackPolicy.resolveFeedbackUserField("Ronny Feliz", "ronnyfeliz"))
        assertEquals("Ronny Feliz", FeedbackPolicy.resolveFeedbackUserField("Ronny Feliz", ""))
        assertEquals("Usuario", FeedbackPolicy.resolveFeedbackUserField("", null))

        val json = FeedbackPolicy.buildJsonPayload(
            draft = FeedbackDraft(category = FeedbackCategory.ERROR, message = "Prueba de usuario"),
            appKey = "secret_key",
            uid = "u1",
            userName = "@ronnyfeliz",
            userEmail = "r@example.com",
            appVersion = "1.0.1",
            deviceInfo = "Xiaomi",
            userFullName = "Ronny Feliz",
            userHandle = "ronnyfeliz"
        )
        assertTrue(json.contains(""""userName":"@ronnyfeliz""""))
        assertTrue(json.contains(""""userFullName":"Ronny Feliz""""))
        assertTrue(json.contains(""""userHandle":"@ronnyfeliz""""))
    }
}
