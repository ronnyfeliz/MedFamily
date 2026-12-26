package com.feliz.medfamilia.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import com.feliz.medfamilia.R
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

data class AppLanguageOption(
    val code: String,
    val nativeName: String,
    val isAvailable: Boolean
)

/**
 * Centraliza la gestión de idioma, formato regional y mapeo seguro de claves canónicas
 * de Firestore sin alterar jamás los valores almacenados en base de datos.
 */
object AppLocaleManager {

    const val DEFAULT_LANGUAGE = "es"
    const val LANG_ES = "es"
    const val LANG_EN = "en"
    const val LANG_FR = "fr"
    const val LANG_IT = "it"
    const val LANG_PT = "pt"

    val SUPPORTED_LANGUAGE_CODES: Set<String> = setOf(LANG_ES, LANG_EN, LANG_FR, LANG_IT, LANG_PT)

    val ALL_LANGUAGE_OPTIONS: List<AppLanguageOption> = listOf(
        AppLanguageOption(LANG_ES, "Español", true),
        AppLanguageOption(LANG_EN, "English", true),
        AppLanguageOption(LANG_FR, "Français", true),
        AppLanguageOption(LANG_IT, "Italiano", true),
        AppLanguageOption(LANG_PT, "Português", true),
        AppLanguageOption("ja", "日本語", false),
        AppLanguageOption("zh", "中文", false),
        AppLanguageOption("ko", "한국어", false),
        AppLanguageOption("ru", "Русский", false),
        AppLanguageOption("nl", "Nederlands", false),
        AppLanguageOption("da", "Dansk", false),
        AppLanguageOption("sv", "Svenska", false),
        AppLanguageOption("nan", "臺語", false),
        AppLanguageOption("tr", "Türkçe", false),
        AppLanguageOption("el", "Ελληνικά", false),
        AppLanguageOption("ar", "العربية", false),
        AppLanguageOption("th", "ไทย", false),
        AppLanguageOption("id", "Bahasa Indonesia", false),
        AppLanguageOption("gd", "Gàidhlig", false),
        AppLanguageOption("hi", "हिन्दी", false),
        AppLanguageOption("no", "Norsk", false),
        AppLanguageOption("is", "Íslenska", false),
        AppLanguageOption("fi", "Suomi", false),
        AppLanguageOption("cs", "Čeština", false),
        AppLanguageOption("lt", "Lietuvių", false),
        AppLanguageOption("sk", "Slovenčina", false),
        AppLanguageOption("vi", "Tiếng Việt", false),
        AppLanguageOption("ga", "Gaeilge", false),
        AppLanguageOption("bg", "Български", false),
        AppLanguageOption("hu", "Magyar", false),
        AppLanguageOption("sl", "Slovenščina", false),
        AppLanguageOption("ht", "Kreyòl ayisyen", false),
        AppLanguageOption("uk", "Українська", false),
        AppLanguageOption("de", "Deutsch", false),
        AppLanguageOption("ro", "Română", false),
        AppLanguageOption("be", "Беларуская", false),
        AppLanguageOption("hr", "Hrvatski", false),
        AppLanguageOption("ka", "ქართული", false),
        AppLanguageOption("sr", "Српски", false),
        AppLanguageOption("sq", "Shqip", false),
        AppLanguageOption("pl", "Polski", false),
        AppLanguageOption("fil", "Filipino", false),
        AppLanguageOption("he", "עברית", false),
        AppLanguageOption("fa", "فارسی", false)
    )

    private val SPANISH_LOCALE: Locale = Locale.forLanguageTag("es")
    private val SPANISH_DO_LOCALE: Locale = Locale.forLanguageTag("es-DO")
    private val ENGLISH_LOCALE: Locale = Locale.forLanguageTag("en")
    private val FRENCH_LOCALE: Locale = Locale.forLanguageTag("fr")
    private val ITALIAN_LOCALE: Locale = Locale.forLanguageTag("it")
    private val PORTUGUESE_LOCALE: Locale = Locale.forLanguageTag("pt")

    fun normalizeLanguageCode(raw: String?): String {
        val clean = raw?.trim()?.lowercase(Locale.ROOT)?.substringBefore("-")?.substringBefore("_").orEmpty()
        return if (clean in SUPPORTED_LANGUAGE_CODES) clean else DEFAULT_LANGUAGE
    }

    fun isAvailable(code: String): Boolean = normalizeLanguageCode(code) == code && code in SUPPORTED_LANGUAGE_CODES

    fun optionLabel(code: String): String {
        val normalized = normalizeLanguageCode(code)
        return ALL_LANGUAGE_OPTIONS.firstOrNull { it.code == normalized }?.nativeName ?: "Español"
    }

    fun resolveLocale(code: String = SettingsManager.getLanguageSafe()): Locale =
        when (normalizeLanguageCode(code)) {
            LANG_EN -> ENGLISH_LOCALE
            LANG_FR -> FRENCH_LOCALE
            LANG_IT -> ITALIAN_LOCALE
            LANG_PT -> PORTUGUESE_LOCALE
            else -> SPANISH_LOCALE
        }

    fun activeLocale(): Locale = resolveLocale(SettingsManager.getLanguageSafe())

    fun spanishDominicanLocale(): Locale = SPANISH_DO_LOCALE

    fun syncDefaultLocale(context: Context) {
        val code = SettingsManager.peekLanguage(context)
        Locale.setDefault(resolveLocale(code))
    }

    fun wrapContext(base: Context, languageCode: String = SettingsManager.peekLanguage(base)): Context {
        val safe = normalizeLanguageCode(languageCode)
        val locale = resolveLocale(safe)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun localizedContext(context: Context): Context =
        wrapContext(context, SettingsManager.peekLanguage(context))

    /**
     * Aplica el idioma seleccionado en toda la aplicación.
     * En Android 13+ sincroniza con LocaleManager (Ajustes → Idioma de la app) y en API 26–32
     * recrea la Activity para recargar recursos nativos sin romper Activity casts ni diálogos.
     */
    fun selectLanguage(context: Context, languageCode: String) {
        val safe = normalizeLanguageCode(languageCode)
        val previous = SettingsManager.peekLanguage(context)
        SettingsManager.setLanguage(safe, commit = true)
        Locale.setDefault(resolveLocale(safe))

        var triggeredSystemRecreate = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            if (localeManager != null) {
                val targetList = LocaleList.forLanguageTags(safe)
                if (localeManager.applicationLocales != targetList) {
                    localeManager.applicationLocales = targetList
                    triggeredSystemRecreate = true
                }
            }
        }
        if (!triggeredSystemRecreate && previous != safe) {
            context.findActivity()?.recreate()
        }
    }

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun formatCurrency(amount: Double, currencyCode: String = "DOP"): String {
        val locale = if (currencyCode.equals("DOP", ignoreCase = true) && activeLocale().language == LANG_ES) {
            SPANISH_DO_LOCALE
        } else {
            activeLocale()
        }
        return runCatching {
            val fmt = NumberFormat.getCurrencyInstance(locale)
            fmt.currency = Currency.getInstance(currencyCode.uppercase(Locale.ROOT))
            fmt.format(amount)
        }.getOrElse {
            String.format(locale, "%s %.2f", currencyCode.uppercase(Locale.ROOT), amount)
        }
    }

    fun formatShortDate(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val locale = activeLocale()
        val pattern = if (date.year == today.year) "d MMM" else "d MMM yyyy"
        return date.format(DateTimeFormatter.ofPattern(pattern, locale)).replace(".", "")
    }

    fun formatLongDate(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("d MMM yyyy", activeLocale())).replace(".", "")

    fun formatDateTime(dateTime: LocalDateTime, use24Hour: Boolean = SettingsManager.is24HourClock()): String {
        val pattern = if (use24Hour) "dd/MM/yyyy HH:mm" else "dd/MM/yyyy h:mm a"
        return dateTime.format(DateTimeFormatter.ofPattern(pattern, activeLocale()))
    }

    /**
     * Mapeo seguro clave canónica Firestore ↔ etiqueta localizada.
     * Los valores guardados en Firestore y validados en firestore.rules permanecen intactos.
     */
    enum class CanonicalStatus {
        ACTIVE,
        ARCHIVED,
        FINISHED,
        COMPLETED,
        SUSPENDED,
        PAUSED,
        CANCELLED,
        TAKEN,
        PENDING,
        MISSED,
        NOT_TAKEN,
        UNKNOWN
    }

    fun canonicalStatusKey(raw: String): CanonicalStatus {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "activo", "activa", "active" -> CanonicalStatus.ACTIVE
            "archivado", "archivada", "archived" -> CanonicalStatus.ARCHIVED
            "finalizado", "finalizada", "finished" -> CanonicalStatus.FINISHED
            "completado", "completada", "completed" -> CanonicalStatus.COMPLETED
            "suspendido", "suspendida", "suspended" -> CanonicalStatus.SUSPENDED
            "pausado", "pausada", "paused" -> CanonicalStatus.PAUSED
            "cancelado", "cancelada", "cancelled", "canceled" -> CanonicalStatus.CANCELLED
            "tomado", "taken" -> CanonicalStatus.TAKEN
            "pendiente", "pending" -> CanonicalStatus.PENDING
            "olvidado", "omitido", "omitida", "missed", "skipped" -> CanonicalStatus.MISSED
            "no_tomado", "no tomado", "not_taken" -> CanonicalStatus.NOT_TAKEN
            else -> CanonicalStatus.UNKNOWN
        }
    }

    fun localizedStatusLabel(context: Context, raw: String): String {
        val ctx = localizedContext(context)
        return when (canonicalStatusKey(raw)) {
            CanonicalStatus.ACTIVE -> ctx.getString(R.string.status_active)
            CanonicalStatus.ARCHIVED -> ctx.getString(R.string.status_archived)
            CanonicalStatus.FINISHED -> ctx.getString(R.string.status_finished)
            CanonicalStatus.COMPLETED -> ctx.getString(R.string.status_completed)
            CanonicalStatus.SUSPENDED -> ctx.getString(R.string.status_suspended)
            CanonicalStatus.PAUSED -> ctx.getString(R.string.status_paused)
            CanonicalStatus.CANCELLED -> ctx.getString(R.string.status_cancelled)
            CanonicalStatus.TAKEN -> ctx.getString(R.string.status_taken)
            CanonicalStatus.PENDING -> ctx.getString(R.string.status_pending)
            CanonicalStatus.MISSED -> ctx.getString(R.string.status_missed)
            CanonicalStatus.NOT_TAKEN -> ctx.getString(R.string.status_not_taken)
            CanonicalStatus.UNKNOWN -> raw
        }
    }
}
