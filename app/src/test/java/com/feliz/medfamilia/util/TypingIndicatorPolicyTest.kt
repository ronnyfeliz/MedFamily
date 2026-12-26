package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingIndicatorPolicyTest {

    private val now = 1_700_000_000_000L

    private val members = listOf(
        FamilyMember(uid = "u_me", name = "Ronny Feliz", role = "admin"),
        FamilyMember(uid = "u_maria", name = "María García", role = "cuidador"),
        FamilyMember(uid = "u_carlos", name = "Carlos Pérez", role = "cuidador"),
        FamilyMember(uid = "u_ana", name = "Ana López", role = "cuidador")
    )

    private val profiles = mapOf(
        "u_maria" to User(userId = "u_maria", nombre = "María García"),
        "u_carlos" to User(userId = "u_carlos", nombre = "Carlos Pérez"),
        "u_ana" to User(userId = "u_ana", nombre = "Ana López")
    )

    private fun typingDoc(
        uid: String,
        isTyping: Boolean = true,
        expiresAt: Long = now + TypingIndicatorPolicy.TYPING_LEASE_TTL_MS,
        visibility: PresenceVisibilityMode = PresenceVisibilityMode.ALL_FAMILIES
    ) = FamilyMemberPresenceDoc(
        uid = uid,
        familyId = "fam_1",
        visibilityMode = visibility.name,
        isTyping = isTyping,
        typingUpdatedAtMillis = now,
        typingExpiresAtMillis = expiresAt
    )

    @Test
    fun singleMemberTypingFormatsFirstNameAndExcludesSelf() {
        val summary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = "fam_1",
            currentUid = "u_me",
            members = members,
            memberProfiles = profiles,
            presenceByUid = mapOf(
                "u_me" to typingDoc("u_me"),
                "u_maria" to typingDoc("u_maria")
            ),
            nowMillis = now
        )
        assertTrue(summary.isAnyoneTyping)
        assertEquals(1, summary.typingMembers.size)
        assertEquals("María está escribiendo", summary.baseLabel)
        assertEquals("María está escribiendo...", summary.fullLabel)
    }

    @Test
    fun twoMembersTypingFormatsDeterministically() {
        val summary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = "fam_1",
            currentUid = "u_me",
            members = members,
            memberProfiles = profiles,
            presenceByUid = mapOf(
                "u_maria" to typingDoc("u_maria"),
                "u_carlos" to typingDoc("u_carlos")
            ),
            nowMillis = now
        )
        assertEquals(2, summary.typingMembers.size)
        assertEquals("Carlos y María están escribiendo...", summary.fullLabel)
    }

    @Test
    fun threeOrMoreMembersTypingShowsCount() {
        val summary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = "fam_1",
            currentUid = "u_me",
            members = members,
            memberProfiles = profiles,
            presenceByUid = mapOf(
                "u_maria" to typingDoc("u_maria"),
                "u_carlos" to typingDoc("u_carlos"),
                "u_ana" to typingDoc("u_ana")
            ),
            nowMillis = now
        )
        assertEquals(3, summary.typingMembers.size)
        assertEquals("3 personas están escribiendo...", summary.fullLabel)
    }

    @Test
    fun excludesExpiredHiddenStoppedAndRemovedMembers() {
        val summary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = "fam_1",
            currentUid = "u_me",
            members = members,
            memberProfiles = profiles,
            presenceByUid = mapOf(
                "u_maria" to typingDoc("u_maria", expiresAt = now - 1L),
                "u_carlos" to typingDoc("u_carlos", visibility = PresenceVisibilityMode.HIDDEN),
                "u_ana" to typingDoc("u_ana", isTyping = false),
                "u_removed" to typingDoc("u_removed"),
                "u_bad_future" to typingDoc("u_bad_future", expiresAt = now + 120_000L)
            ),
            nowMillis = now
        )
        assertFalse(summary.isAnyoneTyping)
        assertEquals("", summary.fullLabel)
        assertNull(TypingIndicatorPolicy.nextExpiryDelayMillis(listOf(summary), now))
    }

    @Test
    fun throttlePreventsExcessiveWritesWhileTyping() {
        assertTrue(
            TypingIndicatorPolicy.shouldPublishTypingRefresh(
                isCurrentlyBroadcasting = false,
                lastSentAtMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            TypingIndicatorPolicy.shouldPublishTypingRefresh(
                isCurrentlyBroadcasting = true,
                lastSentAtMillis = now,
                nowMillis = now + 1_200L
            )
        )
        assertTrue(
            TypingIndicatorPolicy.shouldPublishTypingRefresh(
                isCurrentlyBroadcasting = true,
                lastSentAtMillis = now,
                nowMillis = now + TypingIndicatorPolicy.TYPING_REFRESH_THROTTLE_MS
            )
        )
    }

    @Test
    fun nextExpiryDelayReturnsEarliestActiveLease() {
        val summary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = "fam_1",
            currentUid = "u_me",
            members = members,
            memberProfiles = profiles,
            presenceByUid = mapOf(
                "u_maria" to typingDoc("u_maria", expiresAt = now + 4_000L),
                "u_carlos" to typingDoc("u_carlos", expiresAt = now + 2_000L)
            ),
            nowMillis = now
        )
        val delayMs = TypingIndicatorPolicy.nextExpiryDelayMillis(listOf(summary), now)
        assertEquals(2_080L, delayMs)
    }
}
