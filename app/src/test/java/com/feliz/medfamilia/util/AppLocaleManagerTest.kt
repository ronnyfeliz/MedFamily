package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AppLocaleManagerTest {

    @Test
    fun normalizeLanguageCode_allowsOnlySupportedLanguagesAndFallsBackToSpanish() {
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("es"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("es-DO"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("ES_US"))
        assertEquals("en", AppLocaleManager.normalizeLanguageCode("en"))
        assertEquals("en", AppLocaleManager.normalizeLanguageCode("en-US"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageCode("fr"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageCode("fr-FR"))
        assertEquals("it", AppLocaleManager.normalizeLanguageCode("it"))
        assertEquals("it", AppLocaleManager.normalizeLanguageCode("it-IT"))
        assertEquals("pt", AppLocaleManager.normalizeLanguageCode("pt"))
        assertEquals("pt", AppLocaleManager.normalizeLanguageCode("pt-BR"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("ja"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode(null))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode(""))
    }

    @Test
    fun languageOptions_keepUntranslatedLanguagesMarkedComingSoon() {
        val all = AppLocaleManager.ALL_LANGUAGE_OPTIONS
        val available = all.filter { it.isAvailable }.map { it.code }
        val comingSoon = all.filterNot { it.isAvailable }.map { it.code }

        assertEquals(44, all.size)
        assertEquals(all.size, all.map { it.code }.toSet().size)
        assertEquals(listOf("es", "en", "fr", "it", "pt"), available)
        assertEquals(39, comingSoon.size)
        assertTrue(
            comingSoon.containsAll(
                listOf(
                    "ja", "zh", "ko", "ru", "nl",
                    "da", "sv", "nan", "tr", "el", "ar", "th", "id", "gd", "hi",
                    "no", "is", "fi", "cs", "lt", "sk", "vi", "ga", "bg", "hu",
                    "sl", "ht", "uk", "de", "ro", "be", "hr", "ka", "sr", "sq",
                    "pl", "fil", "he", "fa"
                )
            )
        )
        assertFalse(AppLocaleManager.isAvailable("ja"))
        assertFalse(AppLocaleManager.isAvailable("de"))
        assertFalse(AppLocaleManager.isAvailable("nan"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("nan"))
        assertEquals("es", AppLocaleManager.normalizeLanguageCode("de"))
        assertTrue(AppLocaleManager.isAvailable("en"))
        assertTrue(AppLocaleManager.isAvailable("fr"))
        assertTrue(AppLocaleManager.isAvailable("it"))
        assertTrue(AppLocaleManager.isAvailable("pt"))
    }

    @Test
    fun canonicalStatusKey_mapsPersistedSpanishValuesWithoutAlteringThem() {
        assertEquals(AppLocaleManager.CanonicalStatus.ACTIVE, AppLocaleManager.canonicalStatusKey("Activo"))
        assertEquals(AppLocaleManager.CanonicalStatus.ARCHIVED, AppLocaleManager.canonicalStatusKey("Archivado"))
        assertEquals(AppLocaleManager.CanonicalStatus.FINISHED, AppLocaleManager.canonicalStatusKey("Finalizado"))
        assertEquals(AppLocaleManager.CanonicalStatus.COMPLETED, AppLocaleManager.canonicalStatusKey("Completado"))
        assertEquals(AppLocaleManager.CanonicalStatus.SUSPENDED, AppLocaleManager.canonicalStatusKey("Suspendido"))
        assertEquals(AppLocaleManager.CanonicalStatus.TAKEN, AppLocaleManager.canonicalStatusKey("tomado"))
        assertEquals(AppLocaleManager.CanonicalStatus.PENDING, AppLocaleManager.canonicalStatusKey("pendiente"))
        assertEquals(AppLocaleManager.CanonicalStatus.MISSED, AppLocaleManager.canonicalStatusKey("olvidado"))
        assertEquals(AppLocaleManager.CanonicalStatus.NOT_TAKEN, AppLocaleManager.canonicalStatusKey("no_tomado"))
        assertEquals(AppLocaleManager.CanonicalStatus.UNKNOWN, AppLocaleManager.canonicalStatusKey("otro_estado"))
    }

    @Test
    fun formatDatesAndCurrency_respectActiveLocale() {
        val sampleDate = LocalDate.of(2026, 12, 24)
        SettingsManager.setLanguage("en")
        assertTrue(AppLocaleManager.formatShortDate(sampleDate, sampleDate).contains("Dec", ignoreCase = true))
        val usd = AppLocaleManager.formatCurrency(1250.5, "USD")
        assertTrue(usd.contains("1,250.50") || usd.contains("1250.50"))

        SettingsManager.setLanguage("fr")
        assertTrue(AppLocaleManager.formatShortDate(sampleDate, sampleDate).contains("déc", ignoreCase = true))

        SettingsManager.setLanguage("it")
        assertTrue(AppLocaleManager.formatShortDate(sampleDate, sampleDate).contains("dic", ignoreCase = true))

        SettingsManager.setLanguage("pt")
        assertTrue(AppLocaleManager.formatShortDate(sampleDate, sampleDate).contains("dez", ignoreCase = true))

        SettingsManager.setLanguage("es")
        assertTrue(AppLocaleManager.formatShortDate(sampleDate, sampleDate).contains("dic", ignoreCase = true))
    }

    @Test
    fun settingsManager_keepsLightAsDefaultThemeMode() {
        assertEquals("light", SettingsManager.getThemeMode())
    }
}
