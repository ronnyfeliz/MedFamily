package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.FamilyTypingSummary
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.TypingMemberEntry
import com.feliz.medfamilia.data.model.User

/**
 * Pure JVM policy for ephemeral real-time typing indicators in Family Chat.
 * Computes expiration, throttling, privacy filtering, and Spanish labels
 * without ever polluting messages, history, exports, unread counters, or notifications.
 */
object TypingIndicatorPolicy {

    /** Remote lease lifetime; protects against crashed apps or lost connectivity. */
    const val TYPING_LEASE_TTL_MS = 6_500L

    /** Minimum interval between consecutive Firestore writes while continuously typing. */
    const val TYPING_REFRESH_THROTTLE_MS = 3_500L

    /** Inactivity window before automatically clearing typing status. */
    const val TYPING_IDLE_STOP_MS = 3_000L

    /** Upper bound accepted from remote docs (matches Firestore rule cap). */
    const val MAX_ACCEPTED_TTL_MS = 30_000L

    fun shouldPublishTypingRefresh(
        isCurrentlyBroadcasting: Boolean,
        lastSentAtMillis: Long,
        nowMillis: Long,
        throttleMs: Long = TYPING_REFRESH_THROTTLE_MS
    ): Boolean {
        if (!isCurrentlyBroadcasting) return true
        return (nowMillis - lastSentAtMillis) >= throttleMs
    }

    fun isTypingActive(
        doc: FamilyMemberPresenceDoc?,
        nowMillis: Long
    ): Boolean {
        if (doc == null) return false
        if (!doc.isTyping) return false
        val visibility = PresenceEvaluator.parseVisibilityMode(doc.visibilityMode)
        if (visibility == PresenceVisibilityMode.HIDDEN) return false
        val expires = doc.typingExpiresAtMillis
        if (expires <= 0L || nowMillis >= expires) return false
        if (expires - nowMillis > MAX_ACCEPTED_TTL_MS) return false
        return true
    }

    fun shortFirstName(rawDisplayName: String): String {
        val clean = rawDisplayName.trim()
        if (clean.isBlank()) return "Alguien"
        val firstToken = clean.split(Regex("\\s+")).firstOrNull { it.isNotBlank() }.orEmpty()
        return firstToken.ifBlank { clean }
    }

    fun formatTypingBaseLabel(shortNames: List<String>): String {
        val clean = shortNames.map { it.trim() }.filter { it.isNotBlank() }
        return when (clean.size) {
            0 -> ""
            1 -> "${clean[0]} está escribiendo"
            2 -> "${clean[0]} y ${clean[1]} están escribiendo"
            else -> "${clean.size} personas están escribiendo"
        }
    }

    fun formatTypingFullLabel(shortNames: List<String>): String {
        val base = formatTypingBaseLabel(shortNames)
        return if (base.isBlank()) "" else "$base..."
    }

    fun buildTypingSummary(
        familyId: String,
        currentUid: String,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        presenceByUid: Map<String, FamilyMemberPresenceDoc>,
        nowMillis: Long = System.currentTimeMillis()
    ): FamilyTypingSummary {
        if (familyId.isBlank() || presenceByUid.isEmpty()) {
            return FamilyTypingSummary(familyId = familyId)
        }
        val activeMemberMap = members
            .filter { it.uid.isNotBlank() }
            .associateBy { it.uid }

        // Si ya tenemos lista de miembros, excluir estrictamente a quien salio/fue expulsado.
        val restrictToActiveMembers = activeMemberMap.isNotEmpty()

        val activeTypingEntries = presenceByUid.entries.mapNotNull { (uidKey, doc) ->
            val uid = uidKey.ifBlank { doc.uid }
            if (uid.isBlank() || uid == currentUid) return@mapNotNull null
            if (restrictToActiveMembers && uid !in activeMemberMap) return@mapNotNull null
            if (!isTypingActive(doc, nowMillis)) return@mapNotNull null

            val member = activeMemberMap[uid]
            val profile = memberProfiles[uid]
            val resolvedFull = UserDisplayNameResolver.resolveDisplayName(
                candidateName = profile?.nombre?.ifBlank { member?.name.orEmpty() } ?: member?.name.orEmpty(),
                knownUid = uid,
                resolvedProfiles = if (profile != null) mapOf(uid to profile.nombre) else emptyMap()
            )
            val display = if (UserDisplayNameResolver.isValidDisplayName(resolvedFull, uid)) {
                shortFirstName(resolvedFull)
            } else {
                "Alguien"
            }
            TypingMemberEntry(
                uid = uid,
                displayName = display,
                expiresAtMillis = doc.typingExpiresAtMillis
            )
        }
            .distinctBy { it.uid }
            .sortedWith(compareBy<TypingMemberEntry> { it.displayName.lowercase() }.thenBy { it.uid })

        if (activeTypingEntries.isEmpty()) {
            return FamilyTypingSummary(familyId = familyId)
        }

        val names = activeTypingEntries.map { it.displayName }
        val earliestExpiry = activeTypingEntries.minOf { it.expiresAtMillis }
        return FamilyTypingSummary(
            familyId = familyId,
            typingMembers = activeTypingEntries,
            baseLabel = formatTypingBaseLabel(names),
            fullLabel = formatTypingFullLabel(names),
            earliestExpiryMillis = earliestExpiry
        )
    }

    fun nextExpiryDelayMillis(
        summaries: Collection<FamilyTypingSummary>,
        nowMillis: Long
    ): Long? {
        val nextExpiry = summaries
            .filter { it.isAnyoneTyping && it.earliestExpiryMillis > 0L }
            .minOfOrNull { it.earliestExpiryMillis }
            ?: return null
        return (nextExpiry - nowMillis + 80L).coerceAtLeast(100L)
    }
}
