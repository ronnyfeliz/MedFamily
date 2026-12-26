package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.FamilyMember

/**
 * Resolución centralizada de nombres visibles de usuarios e integrantes familiares.
 * Regla estricta: el UID se usa únicamente como identificador interno y jamás debe mostrarse
 * como sustituto del nombre (ni completo ni truncado, ni sustituido por correo electrónico).
 */
object UserDisplayNameResolver {

    const val FALLBACK_LOADING = "Cargando integrante"
    const val FALLBACK_UNNAMED = "Integrante sin nombre"

    private val FIREBASE_UID_REGEX = Regex("^[A-Za-z0-9_-]{20,36}$")

    fun isEmailAddress(value: String): Boolean {
        val clean = value.trim()
        return clean.contains('@') && !clean.contains(' ') && clean.contains('.')
    }

    /**
     * Detecta si un texto corresponde a un UID de Firebase (exacto, truncado a 8 caracteres
     * como hacía el respaldo antiguo, o con patrón alfanumérico típico de UID sin espacios).
     */
    fun isLikelyRawUid(value: String, knownUid: String = ""): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) return true
        val cleanUid = knownUid.trim()
        if (cleanUid.isNotEmpty()) {
            if (clean.equals(cleanUid, ignoreCase = true)) return true
            if (cleanUid.length >= 8 && clean.equals(cleanUid.take(8), ignoreCase = true)) return true
        }
        if (FIREBASE_UID_REGEX.matches(clean) && clean.any { it.isDigit() } && clean.any { it.isLetter() }) {
            return true
        }
        return false
    }

    fun isValidDisplayName(value: String?, knownUid: String = ""): Boolean {
        val clean = value?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (clean.equals(FALLBACK_LOADING, ignoreCase = true)) return false
        if (clean.equals(FALLBACK_UNNAMED, ignoreCase = true)) return false
        if (isEmailAddress(clean)) return false
        if (isLikelyRawUid(clean, knownUid)) return false
        return true
    }

    fun resolveDisplayName(
        candidateName: String?,
        knownUid: String = "",
        resolvedProfiles: Map<String, String> = emptyMap(),
        isLoading: Boolean = false
    ): String {
        val uid = knownUid.trim()
        if (uid.isNotEmpty()) {
            val fromMap = resolvedProfiles[uid]
            if (isValidDisplayName(fromMap, uid)) {
                return fromMap!!.trim()
            }
        }
        if (isValidDisplayName(candidateName, uid)) {
            return candidateName!!.trim()
        }
        return if (isLoading) FALLBACK_LOADING else FALLBACK_UNNAMED
    }

    fun resolveMemberName(
        member: FamilyMember,
        resolvedProfiles: Map<String, String> = emptyMap(),
        isLoading: Boolean = false
    ): String = resolveDisplayName(
        candidateName = member.name,
        knownUid = member.uid,
        resolvedProfiles = resolvedProfiles,
        isLoading = isLoading
    )

    fun formatMemberWithRole(
        member: FamilyMember,
        resolvedProfiles: Map<String, String> = emptyMap(),
        isLoading: Boolean = false
    ): String {
        val displayName = resolveMemberName(member, resolvedProfiles, isLoading)
        val role = member.role.trim().ifBlank { "cuidador" }
        return "$displayName ($role)"
    }

    fun mentionHandle(
        username: String?,
        displayName: String?,
        knownUid: String = ""
    ): String {
        val cleanUsername = username?.trim().orEmpty()
        if (cleanUsername.isNotEmpty() && !isLikelyRawUid(cleanUsername, knownUid)) {
            return cleanUsername
        }
        if (isValidDisplayName(displayName, knownUid)) {
            val collapsed = displayName!!.trim().replace(Regex("\\s+"), "").lowercase()
            if (collapsed.isNotEmpty()) return collapsed
        }
        return "integrante"
    }
}
