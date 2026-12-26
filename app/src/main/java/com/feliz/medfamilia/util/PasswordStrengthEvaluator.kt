package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.nulabinc.zxcvbn.Pattern
import com.nulabinc.zxcvbn.Zxcvbn
import com.nulabinc.zxcvbn.matchers.Match
import kotlin.math.min

/**
 * Evaluador centralizado y completamente local (sin envío externo de datos) de la resistencia
 * real de contraseñas frente a ataques de diccionario, secuencias, repeticiones y patrones
 * espaciales de teclado, basado en [Zxcvbn] y heurísticas específicas para español/contexto.
 */
data class PasswordStrengthReport(
    val strength: PasswordStrength,
    val score: Int,
    val guessesLog10: Double,
    val warning: String?,
    val recommendations: List<String>,
    val meetsAcceptancePolicy: Boolean,
    val acceptanceStatusText: String
)

object PasswordStrengthEvaluator {

    private const val MAX_EVALUATED_LENGTH = 72

    private val zxcvbn by lazy { Zxcvbn() }
    private val evalLock = Any()

    /**
     * Términos frecuentes en español o propios de la aplicación que no están en los
     * diccionarios en inglés de zxcvbn, para detectar combinaciones débiles comunes.
     */
    private val SPANISH_COMMON_PASSWORDS = listOf(
        "contrasena", "contraseña", "clavemagica", "clave", "seguridad",
        "medfamily", "medfamilia", "innovatech", "paciente", "tratamiento",
        "familia", "salud", "bienvenido", "tequiero", "teamo", "corazon",
        "estrella", "princesa", "campeon", "futbol", "colombia", "mexico",
        "venezuela", "argentina", "espana", "chile", "peru", "usuario",
        "administrador", "admin", "secreto", "medicamento", "pastilla"
    )

    private val KEYBOARD_ROW_PATTERNS = listOf(
        "qwertyuiop", "asdfghjklñ", "asdfghjkl", "zxcvbnm",
        "1qaz2wsx", "qazwsx", "1q2w3e4r"
    )

    private val CONSECUTIVE_REPEAT_REGEX = Regex("(.)\\1{2,}")
    private val REPEATED_CHUNK_REGEX = Regex("(.{2,6})\\1{2,}")

    fun evaluate(
        password: String,
        userContextInputs: List<String> = emptyList(),
        acceptanceValidator: (String) -> String? = InputValidator::validateNewPassword
    ): PasswordStrengthReport {
        val validationError = acceptanceValidator(password)
        val meetsPolicy = validationError == null

        if (password.isEmpty()) {
            return PasswordStrengthReport(
                strength = PasswordStrength.VERY_WEAK,
                score = 0,
                guessesLog10 = 0.0,
                warning = null,
                recommendations = emptyList(),
                meetsAcceptancePolicy = false,
                acceptanceStatusText = validationError ?: "Ingresa una contraseña."
            )
        }

        val capped = if (password.length > MAX_EVALUATED_LENGTH) {
            password.substring(0, MAX_EVALUATED_LENGTH)
        } else {
            password
        }

        val sanitizedUserTokens = buildSanitizedContextTokens(userContextInputs)
        val sanitizedInputs = (SPANISH_COMMON_PASSWORDS + sanitizedUserTokens).distinct()

        val zxcvbnResult = synchronized(evalLock) {
            zxcvbn.measure(capped, sanitizedInputs)
        }

        val rawScore: Int
        val guessesLog10: Double
        val matches: List<Match>
        try {
            rawScore = zxcvbnResult.score
            guessesLog10 = zxcvbnResult.guessesLog10
            matches = zxcvbnResult.sequence.orEmpty()
        } finally {
            zxcvbnResult.wipe()
        }

        val diagnostics = analyzeMatches(
            password = capped,
            matches = matches,
            userTokens = sanitizedUserTokens,
            guessesLog10 = guessesLog10,
            rawScore = rawScore
        )

        val effectiveScore = diagnostics.adjustedScore
        val strength = PasswordStrength.fromScore(effectiveScore)

        val acceptanceText = if (meetsPolicy) {
            if (effectiveScore <= 2) {
                "Validación: cumple los requisitos mínimos de aceptación, pero su resistencia frente a adivinación es limitada."
            } else {
                "Validación: cumple los requisitos mínimos de aceptación."
            }
        } else {
            "Validación: $validationError"
        }

        return PasswordStrengthReport(
            strength = strength,
            score = effectiveScore,
            guessesLog10 = guessesLog10,
            warning = diagnostics.warning,
            recommendations = diagnostics.recommendations,
            meetsAcceptancePolicy = meetsPolicy,
            acceptanceStatusText = acceptanceText
        )
    }

    private data class MatchDiagnostics(
        val adjustedScore: Int,
        val warning: String?,
        val recommendations: List<String>
    )

    private fun analyzeMatches(
        password: String,
        matches: List<Match>,
        userTokens: Set<String>,
        guessesLog10: Double,
        rawScore: Int
    ): MatchDiagnostics {
        val lower = password.lowercase()
        val uniqueCharCount = password.toSet().size

        val hasSequenceMatch = matches.any { it.pattern == Pattern.Sequence } ||
            hasManualNumericOrAlphaSequence(lower)
        val hasRepeatMatch = matches.any { it.pattern == Pattern.Repeat } ||
            CONSECUTIVE_REPEAT_REGEX.containsMatchIn(password) ||
            REPEATED_CHUNK_REGEX.containsMatchIn(lower)
        val hasSpatialMatch = matches.any { it.pattern == Pattern.Spatial } ||
            KEYBOARD_ROW_PATTERNS.any { row -> lower.contains(row.take(5)) || lower.reversed().contains(row.take(5)) }
        val hasDateMatch = matches.any { it.pattern == Pattern.Date || it.pattern == Pattern.Regex }
        val dictMatches = matches.filter { it.pattern == Pattern.Dictionary }

        val matchedUserInput = dictMatches.any { m ->
            val word = m.matchedWord?.toString()?.lowercase().orEmpty()
            word in userTokens
        } || userTokens.any { tok -> tok.length >= 3 && lower.contains(tok) }

        val matchedTopCommonPassword = dictMatches.any { m ->
            (m.dictionaryName == "passwords" && m.rank <= 500) ||
                m.matchedWord?.toString()?.lowercase() in SPANISH_COMMON_PASSWORDS
        }
        val matchedGeneralCommon = dictMatches.isNotEmpty()
        val usedL33t = dictMatches.any { it.l33t }
        val usedSimpleCaseOrReverse = dictMatches.any { m ->
            m.reversed || (m.token != null && m.token.any { it.isUpperCase() } && m.token.none { it.isDigit() })
        }

        // Calcular cobertura de patrones predecibles para impedir que claves largas tipo
        // "1234567890123456", "aaaaaaaaaaaaaaaa" o "Password123!" alcancen nivel Fuerte.
        val predictableCoverage = matches
            .filter { it.pattern != Pattern.Bruteforce }
            .sumOf { (it.j - it.i + 1).coerceAtLeast(0) }
            .coerceAtMost(password.length)
        val predictableRatio = if (password.isEmpty()) 1.0 else predictableCoverage.toDouble() / password.length.toDouble()

        val wordCount = password.trim().split(Regex("[\\s\\-_.,;:/]+")).count { it.length >= 3 }
        val isMultiWordPassphrase = wordCount >= 3 && uniqueCharCount >= 10 && !hasSequenceMatch && !hasRepeatMatch

        var adjusted = rawScore.coerceIn(0, 4)

        // Penalizaciones de seguridad reales
        when {
            password.length < 6 || uniqueCharCount <= 2 -> adjusted = 0
            hasRepeatMatch && predictableRatio >= 0.70 -> adjusted = min(adjusted, 1)
            hasSequenceMatch && predictableRatio >= 0.70 -> adjusted = min(adjusted, 1)
            hasSpatialMatch && predictableRatio >= 0.70 -> adjusted = min(adjusted, 1)
            matchedUserInput -> adjusted = min(adjusted, 1)
            matchedTopCommonPassword && predictableRatio >= 0.65 && guessesLog10 < 10.5 -> {
                adjusted = min(adjusted, 2)
            }
        }

        // Si el grueso de la contraseña es una única palabra común + año/secuencia/símbolo ("Password123!")
        val nonBruteMatches = matches.filter { it.pattern != Pattern.Bruteforce }
        if (nonBruteMatches.size <= 2 &&
            predictableRatio >= 0.75 &&
            !isMultiWordPassphrase &&
            guessesLog10 < 10.2
        ) {
            adjusted = min(adjusted, 2)
            if (guessesLog10 < 7.8) adjusted = min(adjusted, 1)
        }

        // Una frase larga de palabras independientes poco predecible merece reconocimiento alto
        if (isMultiWordPassphrase && password.length >= 22 && guessesLog10 >= 10.0 && adjusted < 3) {
            adjusted = 3
        }
        if (isMultiWordPassphrase && password.length >= 28 && guessesLog10 >= 12.0) {
            adjusted = 4
        }

        // Construcción de advertencia principal y recomendaciones contextuales reales
        var warning: String? = null
        val recs = linkedSetOf<String>()

        if (matchedUserInput) {
            warning = "Evita utilizar datos personales como tu nombre, usuario o correo."
        } else if (hasRepeatMatch && (predictableRatio >= 0.5 || uniqueCharCount <= 4)) {
            warning = "Esta contraseña contiene demasiados caracteres repetidos."
            recs += "Sustituye los bloques repetidos por palabras independientes o combinaciones variadas."
        } else if (hasSequenceMatch) {
            warning = "Esta contraseña contiene una secuencia predecible."
            recs += "Evita secuencias numéricas o alfabéticas como 123456 o abcdef."
        } else if (hasSpatialMatch) {
            warning = "Contiene un patrón de teclado predecible."
            recs += "Evita recorrer filas o columnas contiguas del teclado (como qwerty o 1qaz)."
        } else if (matchedTopCommonPassword) {
            warning = "Evita utilizar contraseñas comunes o ampliamente conocidas."
        } else if (hasDateMatch && predictableRatio >= 0.5) {
            warning = "Contiene fechas o años fáciles de adivinar."
            recs += "Evita usar años recientes o fechas personales dentro de tu clave."
        } else if (matchedGeneralCommon && adjusted <= 2) {
            warning = "Contiene palabras o combinaciones fáciles de predecir."
        } else if (password.length < 10) {
            warning = "Es demasiado corta para resistir ataques de adivinación."
        }

        if (usedL33t && adjusted <= 2) {
            recs += "Cambiar letras por símbolos o números predecibles (como @ por a o 3 por e) no la hace segura."
        } else if (usedSimpleCaseOrReverse && matchedGeneralCommon && adjusted <= 2) {
            recs += "Invertir una palabra común o usar una mayúscula inicial aporta muy poca resistencia."
        }

        if (adjusted <= 2 && recs.size < 2) {
            recs += "Considera utilizar una frase de contraseña más larga formada por palabras independientes."
        } else if (adjusted == 3 && warning == null) {
            recs += "Buena resistencia estimada. Puedes añadir otra palabra independiente si buscas máxima protección."
        } else if (adjusted == 4) {
            recs.clear()
            recs += "Excelente resistencia estimada frente a ataques de adivinación sin conexión."
        }

        return MatchDiagnostics(
            adjustedScore = adjusted.coerceIn(0, 4),
            warning = warning,
            recommendations = recs.take(2)
        )
    }

    private fun buildSanitizedContextTokens(inputs: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        for (raw in inputs) {
            val trimmed = raw.trim().lowercase()
            if (trimmed.length < 3) continue
            out += trimmed
            trimmed.split(Regex("[^\\p{L}\\p{N}]+")).forEach { part ->
                if (part.length >= 3) out += part
            }
        }
        return out
    }

    private fun hasManualNumericOrAlphaSequence(lower: String): Boolean {
        if (lower.length < 4) return false
        var run = 1
        var prevDiff = 0
        for (idx in 1 until lower.length) {
            val prev = lower[idx - 1]
            val curr = lower[idx]
            val sameClass = (prev.isDigit() && curr.isDigit()) || (prev in 'a'..'z' && curr in 'a'..'z')
            val diff = curr.code - prev.code
            if (sameClass && (diff == 1 || diff == -1)) {
                run = if (diff == prevDiff) run + 1 else 2
                prevDiff = diff
                if (run >= 4) return true
            } else {
                run = 1
                prevDiff = 0
            }
        }
        return false
    }

    fun localizedStrengthLabel(context: Context, strength: PasswordStrength): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (strength) {
            PasswordStrength.VERY_WEAK -> ctx.getString(R.string.pw_str_very_weak)
            PasswordStrength.WEAK -> ctx.getString(R.string.pw_str_weak)
            PasswordStrength.MEDIUM -> ctx.getString(R.string.pw_str_medium)
            PasswordStrength.STRONG -> ctx.getString(R.string.pw_str_strong)
            PasswordStrength.VERY_STRONG -> ctx.getString(R.string.pw_str_very_strong)
        }
    }

    fun evaluate(
        context: Context,
        password: String,
        userContextInputs: List<String> = emptyList(),
        acceptanceValidator: (String) -> String? = InputValidator::validateNewPassword
    ): PasswordStrengthReport {
        val base = evaluate(password, userContextInputs, acceptanceValidator)
        val ctx = AppLocaleManager.localizedContext(context)
        if (ctx.resources.configuration.locales[0]?.language == AppLocaleManager.LANG_ES) return base

        val warning = when (base.warning) {
            "Evita utilizar datos personales como tu nombre, usuario o correo." -> ctx.getString(R.string.pw_warn_user_info)
            "Esta contraseña contiene demasiados caracteres repetidos." -> ctx.getString(R.string.pw_warn_repeat)
            "Esta contraseña contiene una secuencia predecible." -> ctx.getString(R.string.pw_warn_seq)
            "Contiene un patrón de teclado predecible." -> ctx.getString(R.string.pw_warn_spatial)
            "Evita utilizar contraseñas comunes o ampliamente conocidas." -> ctx.getString(R.string.pw_warn_common)
            "Contiene fechas o años fáciles de adivinar." -> ctx.getString(R.string.pw_warn_date)
            "Contiene palabras o combinaciones fáciles de predecir." -> ctx.getString(R.string.pw_warn_dict)
            "Es demasiado corta para resistir ataques de adivinación." -> ctx.getString(R.string.pw_warn_short)
            else -> base.warning
        }
        val recommendations = base.recommendations.map { rec ->
            when (rec) {
                "Sustituye los bloques repetidos por palabras independientes o combinaciones variadas." -> ctx.getString(R.string.pw_rec_repeat)
                "Evita secuencias numéricas o alfabéticas como 123456 o abcdef." -> ctx.getString(R.string.pw_rec_seq)
                "Evita recorrer filas o columnas contiguas del teclado (como qwerty o 1qaz)." -> ctx.getString(R.string.pw_rec_spatial)
                "Evita usar años recientes o fechas personales dentro de tu clave." -> ctx.getString(R.string.pw_rec_date)
                "Cambiar letras por símbolos o números predecibles (como @ por a o 3 por e) no la hace segura." -> ctx.getString(R.string.pw_rec_l33t)
                "Invertir una palabra común o usar una mayúscula inicial aporta muy poca resistencia." -> ctx.getString(R.string.pw_rec_reverse)
                "Considera utilizar una frase de contraseña más larga formada por palabras independientes." -> ctx.getString(R.string.pw_rec_passphrase)
                "Buena resistencia estimada. Puedes añadir otra palabra independiente si buscas máxima protección." -> ctx.getString(R.string.pw_rec_good)
                "Excelente resistencia estimada frente a ataques de adivinación sin conexión." -> ctx.getString(R.string.pw_rec_excellent)
                else -> rec
            }
        }
        val acceptanceText = when {
            password.isEmpty() -> ctx.getString(R.string.pw_enter_password)
            base.meetsAcceptancePolicy && base.score <= 2 -> ctx.getString(R.string.pw_accept_limited)
            base.meetsAcceptancePolicy -> ctx.getString(R.string.pw_accept_ok)
            else -> {
                val err = acceptanceValidator(password).orEmpty()
                ctx.getString(R.string.pw_accept_err_fmt, err)
            }
        }
        return base.copy(
            warning = warning,
            recommendations = recommendations,
            acceptanceStatusText = acceptanceText
        )
    }
}
