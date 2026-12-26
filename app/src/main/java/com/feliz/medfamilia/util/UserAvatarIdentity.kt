package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.User
import java.util.Locale

enum class UserAvatarMode {
    PHOTO,
    PRESET,
    INITIALS
}

data class ResolvedAvatarIdentity(
    val uid: String,
    val displayName: String,
    val mode: UserAvatarMode,
    val photoUrl: String,
    val presetAvatarId: String,
    val initials: String,
    val cacheKey: String
)

/**
 * Resolución centralizada e isolada por UID para fotos de perfil, avatares e iniciales.
 * Regla estricta: jamás se reutilizan photoUrl ni displayName del usuario autenticado
 * para representar a otro integrante distinto de authUid.
 */
object UserAvatarIdentity {

    private val SPANISH_NAME_CONNECTORS = setOf(
        "de", "del", "la", "las", "los", "y", "da", "das", "do", "dos", "van", "von"
    )

    fun extractInitials(
        fullName: String,
        username: String = "",
        knownUid: String = ""
    ): String {
        val cleanName = fullName.trim()
        val usableName = if (UserDisplayNameResolver.isValidDisplayName(cleanName, knownUid)) cleanName else ""
        val rawTokens = usableName
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.any(Char::isLetterOrDigit) }

        val meaningfulTokens = rawTokens
            .filterNot { it.lowercase(Locale.ROOT) in SPANISH_NAME_CONNECTORS }
            .ifEmpty { rawTokens }

        if (meaningfulTokens.isNotEmpty()) {
            return when {
                meaningfulTokens.size >= 3 -> {
                    val first = firstLetterOrDigit(meaningfulTokens[0])
                    val surname = firstLetterOrDigit(meaningfulTokens[2])
                    "$first$surname".uppercase(Locale.ROOT)
                }
                meaningfulTokens.size == 2 -> {
                    val first = firstLetterOrDigit(meaningfulTokens[0])
                    val second = firstLetterOrDigit(meaningfulTokens[1])
                    "$first$second".uppercase(Locale.ROOT)
                }
                else -> {
                    meaningfulTokens[0]
                        .filter(Char::isLetterOrDigit)
                        .take(2)
                        .uppercase(Locale.ROOT)
                }
            }.ifBlank { "?" }
        }

        val cleanUsername = username.trim().removePrefix("@")
        if (cleanUsername.isNotEmpty() &&
            !UserDisplayNameResolver.isEmailAddress(cleanUsername) &&
            !UserDisplayNameResolver.isLikelyRawUid(cleanUsername, knownUid)
        ) {
            return cleanUsername
                .filter(Char::isLetterOrDigit)
                .take(2)
                .uppercase(Locale.ROOT)
                .ifBlank { "?" }
        }

        return "?"
    }

    private fun firstLetterOrDigit(token: String): String =
        token.firstOrNull(Char::isLetterOrDigit)?.toString().orEmpty()

    fun resolveAvatarIdentity(
        user: User?,
        fallbackUid: String = "",
        fallbackName: String = "",
        authUid: String = "",
        authDisplayName: String = "",
        authPhotoUrl: String = "",
        overrideAvatarType: String? = null,
        overrideAvatarId: String? = null,
        overrideUseDefault: Boolean? = null
    ): ResolvedAvatarIdentity {
        val uid = user?.userId?.trim().orEmpty().ifBlank { fallbackUid.trim() }
        val isCurrentAuthUser = uid.isNotBlank() && authUid.trim().isNotBlank() && uid == authUid.trim()

        val displayName = when {
            UserDisplayNameResolver.isValidDisplayName(user?.nombre, uid) -> user!!.nombre.trim()
            UserDisplayNameResolver.isValidDisplayName(fallbackName, uid) -> fallbackName.trim()
            isCurrentAuthUser && UserDisplayNameResolver.isValidDisplayName(authDisplayName, uid) -> authDisplayName.trim()
            else -> ""
        }

        val username = user?.username?.trim().orEmpty()
        val initials = extractInitials(
            fullName = displayName,
            username = username,
            knownUid = uid
        )

        val avatarType = (overrideAvatarType ?: user?.avatarType ?: "DEFAULT").trim().uppercase(Locale.ROOT)
        val avatarId = (overrideAvatarId ?: user?.avatarId.orEmpty()).trim()
        val useDefault = overrideUseDefault ?: user?.useDefaultAvatar ?: true

        val userProfilePhoto = user?.profileImageUrl?.trim().orEmpty()
        val resolvedPhotoUrl = when {
            userProfilePhoto.isNotBlank() -> userProfilePhoto
            isCurrentAuthUser -> authPhotoUrl.trim()
            else -> ""
        }

        val explicitInitials = !useDefault && avatarType == "INITIALS"
        val explicitPreset = !useDefault && avatarType == "PRESET" && avatarId.isNotBlank()

        val mode = when {
            explicitInitials -> UserAvatarMode.INITIALS
            explicitPreset -> UserAvatarMode.PRESET
            resolvedPhotoUrl.isNotBlank() && avatarType != "INITIALS" -> UserAvatarMode.PHOTO
            avatarType == "PRESET" && avatarId.isNotBlank() -> UserAvatarMode.PRESET
            else -> UserAvatarMode.INITIALS
        }

        val cacheKey = if (mode == UserAvatarMode.PHOTO && resolvedPhotoUrl.isNotBlank()) {
            val scopeKey = uid.ifBlank { "no_uid" }
            "user_avatar_${scopeKey}_${resolvedPhotoUrl.hashCode()}"
        } else {
            ""
        }

        return ResolvedAvatarIdentity(
            uid = uid,
            displayName = displayName.ifBlank { UserDisplayNameResolver.FALLBACK_UNNAMED },
            mode = mode,
            photoUrl = if (mode == UserAvatarMode.PHOTO) resolvedPhotoUrl else "",
            presetAvatarId = if (mode == UserAvatarMode.PRESET) avatarId else "",
            initials = initials,
            cacheKey = cacheKey
        )
    }

    fun avatarCacheKey(uid: String, photoUrl: String): String {
        val cleanUid = uid.trim().ifBlank { "no_uid" }
        val cleanUrl = photoUrl.trim()
        return if (cleanUrl.isNotEmpty()) "user_avatar_${cleanUid}_${cleanUrl.hashCode()}" else ""
    }
}
