package com.feliz.medfamilia.data.legal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnovatechLegalContentTest {

    private val allowedInternalRoutes = setOf(
        "legal_center",
        "faq_innovatech",
        "faq_medfamily",
        "about_innovatech",
        "about_medfamily",
        "credits",
        "licenses"
    )

    @Test
    fun `all legal documents resolve by routeKey and hyphenated slug`() {
        LegalDocumentId.entries.forEach { id ->
            assertEquals(id, LegalDocumentId.fromRouteKey(id.routeKey))
            assertEquals(id, LegalDocumentId.fromRouteKey(id.routeKey.replace("_", "-")))
            val doc = InnovatechLegalContent.get(id)
            assertTrue(doc.title.isNotBlank())
            assertTrue(doc.sections.isNotEmpty())
            assertTrue(doc.lastUpdated.isNotBlank())
        }
        assertNull(LegalDocumentId.fromRouteKey("documento_inexistente"))
    }

    @Test
    fun `all related legal links point to valid native routes without external urls`() {
        LegalDocumentId.entries.forEach { id ->
            val doc = InnovatechLegalContent.get(id)
            doc.relatedLinks.forEach { link ->
                assertFalse("Enlace externo inesperado: ${link.route}", link.route.startsWith("http"))
                val valid = if (link.route.startsWith("legal_doc/")) {
                    val key = link.route.removePrefix("legal_doc/")
                    LegalDocumentId.fromRouteKey(key) != null
                } else {
                    link.route in allowedInternalRoutes
                }
                assertTrue("Ruta inválida en ${id.routeKey}: ${link.route}", valid)
            }
        }
    }

    @Test
    fun `corporate identity and business license never invent official registry numbers`() {
        assertEquals("INNOVATECH", InnovatechLegalContent.COMMERCIAL_NAME)
        assertTrue(InnovatechLegalContent.REGISTRY.contains("sin RNC", ignoreCase = true))
        val licenseDoc = InnovatechLegalContent.get(LegalDocumentId.BUSINESS_LICENSE)
        assertNotNull(licenseDoc)
        assertTrue(licenseDoc.noticeBanner.contains("no constituye una licencia emitida por el gobierno", ignoreCase = true))
    }
}
