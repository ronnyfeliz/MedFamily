package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

data class FamilyAvatarStyleOption(
    val id: String,
    val labelEs: String,
    val labelEn: String,
    val licenseNote: String
)

data class FamilyAvatarCandidate(
    val styleId: String,
    val seed: String,
    val url: String
)

/**
 * Reglas puras para personalización visual (avatares e iniciales) y control estricto
 * de permisos de edición de la información familiar.
 *
 * Única fuente de verdad compartida entre UI (FamilyScreen / FamilyChatScreen) y
 * repositorios, alineada 1:1 con `match /families/{familyId}` en firestore.rules:
 * únicamente el creador, propietario actual o un administrador designado no suspendido
 * pueden editar el nombre, la descripción o el avatar de la familia.
 */
object FamilyAvatarPolicy {

    const val MODE_INITIALS = "INITIALS"
    const val MODE_IMAGE = "IMAGE"

    const val DICEBEAR_HOST = "api.dicebear.com"
    const val DICEBEAR_BASE_URL = "https://api.dicebear.com/9.x"
    const val MAX_AVATAR_URL_LENGTH = 512
    const val MAX_AVATAR_STYLE_LENGTH = 40
    const val MAX_AVATAR_SEED_LENGTH = 80

    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    private val STYLE_REGEX = Regex("^[a-z0-9-]{1,40}$")

    val AVAILABLE_STYLES: List<FamilyAvatarStyleOption> = listOf(
        FamilyAvatarStyleOption("shapes", "Formas", "Shapes", "CC0 1.0"),
        FamilyAvatarStyleOption("glass", "Cristal", "Glass", "CC0 1.0"),
        FamilyAvatarStyleOption("rings", "Anillos", "Rings", "CC0 1.0"),
        FamilyAvatarStyleOption("icons", "Iconos", "Icons", "MIT"),
        FamilyAvatarStyleOption("thumbs", "Pulgares", "Thumbs", "CC0 1.0"),
        FamilyAvatarStyleOption("bottts-neutral", "Robots", "Bots", "Free for personal/commercial use"),
        FamilyAvatarStyleOption("fun-emoji", "Emojis", "Emojis", "CC BY 4.0"),
        FamilyAvatarStyleOption("identicon", "Geométrico", "Identicon", "CC0 1.0")
    )

    val INITIALS_PALETTE: List<String> = listOf(
        "#1565C0",
        "#00897B",
        "#2E7D32",
        "#6A1B9A",
        "#EF6C00",
        "#C62828",
        "#283593",
        "#00695C",
        "#455A64",
        "#AD1457"
    )

    /**
     * Regla estricta de edición de identidad familiar:
     * Solo Creador, Propietario actual o Administrador designado activo (no suspendido).
     * Excluye explícitamente cuidadores con permisos parciales, solo lectura y flags de chat.
     */
    fun canEditFamilyIdentity(
        family: Family?,
        actorMember: FamilyMember?,
        actorUid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (family == null || family.deleted || actorUid.isBlank()) return false
        if (FamilyPermissionsPolicy.isPrimaryAdmin(family, actorUid)) return true
        if (actorMember == null || actorMember.uid != actorUid) return false
        return FamilyPermissionsPolicy.isDesignatedAdmin(family, actorMember, nowMillis)
    }

    fun normalizeMode(raw: String?): String =
        if (raw.equals(MODE_IMAGE, ignoreCase = true)) MODE_IMAGE else MODE_INITIALS

    fun resolveInitials(familyName: String): String =
        TreatmentSharePolicy.familyInitials(familyName)

    fun resolveInitialsColorHex(familyName: String, familyId: String = "", customHex: String = ""): String {
        val clean = customHex.trim()
        if (HEX_COLOR_REGEX.matches(clean)) return clean.uppercase(Locale.ROOT)
        val key = familyId.ifBlank { familyName }.trim()
        if (key.isEmpty()) return INITIALS_PALETTE.first()
        var hash = 0
        for (ch in key) {
            hash = 31 * hash + ch.code
        }
        val index = (hash and 0x7FFFFFFF) % INITIALS_PALETTE.size
        return INITIALS_PALETTE[index]
    }

    fun buildDiceBearUrl(styleId: String, seed: String, size: Int = 256): String {
        val safeStyle = styleId.trim().lowercase(Locale.ROOT).takeIf { STYLE_REGEX.matches(it) } ?: "shapes"
        val cleanSeed = seed.trim().ifBlank { "MedFamily" }.take(MAX_AVATAR_SEED_LENGTH)
        val encodedSeed = URLEncoder.encode(cleanSeed, Charsets.UTF_8.name()).replace("+", "%20")
        val clampedSize = size.coerceIn(64, 512)
        return "$DICEBEAR_BASE_URL/$safeStyle/png?seed=$encodedSeed&size=$clampedSize"
    }

    fun buildCandidates(
        styleId: String,
        baseSeed: String,
        batchIndex: Int = 0,
        count: Int = 12
    ): List<FamilyAvatarCandidate> {
        val safeStyle = styleId.trim().lowercase(Locale.ROOT).takeIf { STYLE_REGEX.matches(it) } ?: "shapes"
        val normalizedBase = baseSeed.trim().ifBlank { "Familia" }.take(40)
        val safeBatch = batchIndex.coerceAtLeast(0)
        return (1..count.coerceIn(1, 24)).map { idx ->
            val variantSeed = if (safeBatch == 0) {
                "$normalizedBase-$idx"
            } else {
                "$normalizedBase-v${safeBatch + 1}-$idx"
            }
            FamilyAvatarCandidate(
                styleId = safeStyle,
                seed = variantSeed,
                url = buildDiceBearUrl(safeStyle, variantSeed)
            )
        }
    }

    fun isValidDiceBearAvatarUrl(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (url.isEmpty() || url.length > MAX_AVATAR_URL_LENGTH) return false
        if (url.any { it.isWhitespace() || it.isISOControl() }) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals(DICEBEAR_HOST, ignoreCase = true)) return false
        val path = uri.path.orEmpty()
        return Regex("^/9\\.x/[a-z0-9-]+/png$").matches(path)
    }

    fun validateSelection(
        avatarMode: String,
        avatarUrl: String,
        avatarStyle: String,
        avatarSeed: String,
        avatarColorHex: String
    ): Result<Unit> {
        val mode = avatarMode.trim().uppercase(Locale.ROOT)
        if (mode != MODE_INITIALS && mode != MODE_IMAGE) {
            return Result.failure(IllegalArgumentException("Modo de avatar no válido."))
        }
        val cleanColor = avatarColorHex.trim()
        if (cleanColor.isNotEmpty() && !HEX_COLOR_REGEX.matches(cleanColor)) {
            return Result.failure(IllegalArgumentException("Color de iniciales inválido."))
        }
        val cleanStyle = avatarStyle.trim()
        if (cleanStyle.isNotEmpty() && !STYLE_REGEX.matches(cleanStyle)) {
            return Result.failure(IllegalArgumentException("Estilo de avatar inválido."))
        }
        if (avatarSeed.trim().length > MAX_AVATAR_SEED_LENGTH) {
            return Result.failure(IllegalArgumentException("La semilla del avatar excede el límite permitido."))
        }
        val cleanUrl = avatarUrl.trim()
        if (mode == MODE_IMAGE) {
            if (cleanUrl.isEmpty()) {
                return Result.failure(IllegalArgumentException("Selecciona una imagen o cambia al modo de iniciales."))
            }
            if (cleanUrl.length > MAX_AVATAR_URL_LENGTH || cleanUrl.any { it.isWhitespace() || it.isISOControl() }) {
                return Result.failure(IllegalArgumentException("La URL del avatar no es válida."))
            }
            val uri = runCatching { URI(cleanUrl) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("La URL del avatar no tiene un formato válido."))
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("Solo se permiten avatares mediante HTTPS seguro."))
            }
            val check = ChatUrlValidator.validateMediaUrl(cleanUrl, allowGif = false)
            if (check.isFailure && !isValidDiceBearAvatarUrl(cleanUrl)) {
                return Result.failure(
                    check.exceptionOrNull() ?: IllegalArgumentException("El origen de la imagen del avatar no está permitido.")
                )
            }
        } else if (cleanUrl.isNotEmpty()) {
            // En modo iniciales la URL se limpia antes de guardar.
            return Result.failure(IllegalArgumentException("El modo de iniciales no debe conservar una URL de imagen."))
        }
        return Result.success(Unit)
    }

    /** URL efectiva del avatar propio de la familia (sin mezclar ni respaldar con la foto del chat familiar). */
    fun effectivePhotoUrl(family: Family?): String {
        if (family == null) return ""
        val mode = normalizeMode(family.avatarMode)
        if (mode == MODE_IMAGE && family.avatarUrl.isNotBlank()) return family.avatarUrl.trim()
        return ""
    }
}
