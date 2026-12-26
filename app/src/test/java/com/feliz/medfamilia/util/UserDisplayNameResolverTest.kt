package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.FamilyMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDisplayNameResolverTest {

    private val sampleUid = "k8Pq2mNz9XvR4tY1bC6dEfG3hJ"

    @Test
    fun rejectsRawUidTruncatedUidAndEmailAsDisplayNames() {
        assertFalse(UserDisplayNameResolver.isValidDisplayName(sampleUid, sampleUid))
        assertFalse(UserDisplayNameResolver.isValidDisplayName(sampleUid.take(8), sampleUid))
        assertFalse(UserDisplayNameResolver.isValidDisplayName("ronny.feliz@gmail.com", sampleUid))
        assertFalse(UserDisplayNameResolver.isValidDisplayName("", sampleUid))
        assertTrue(UserDisplayNameResolver.isValidDisplayName("Ronny Feliz", sampleUid))
        assertTrue(UserDisplayNameResolver.isValidDisplayName("Adalgisa Milagros Feliz", "otherUid1234567890123"))
    }

    @Test
    fun prefersLiveProfileNameAndNeverFallsBackToUid() {
        val map = mapOf(sampleUid to "Ronny Feliz")
        assertEquals(
            "Ronny Feliz",
            UserDisplayNameResolver.resolveDisplayName(sampleUid, sampleUid, map)
        )
        assertEquals(
            UserDisplayNameResolver.FALLBACK_LOADING,
            UserDisplayNameResolver.resolveDisplayName(sampleUid, sampleUid, emptyMap(), isLoading = true)
        )
        assertEquals(
            UserDisplayNameResolver.FALLBACK_UNNAMED,
            UserDisplayNameResolver.resolveDisplayName(sampleUid, sampleUid, emptyMap(), isLoading = false)
        )
        assertEquals(
            UserDisplayNameResolver.FALLBACK_UNNAMED,
            UserDisplayNameResolver.resolveDisplayName("user@example.com", sampleUid, emptyMap(), isLoading = false)
        )
        assertEquals(
            "Ronny Feliz",
            UserDisplayNameResolver.resolveDisplayName(
                candidateName = "Ronny Feliz",
                knownUid = sampleUid,
                resolvedProfiles = mapOf(sampleUid to UserDisplayNameResolver.FALLBACK_UNNAMED),
                isLoading = false
            )
        )
        assertFalse(UserDisplayNameResolver.isValidDisplayName(UserDisplayNameResolver.FALLBACK_LOADING, sampleUid))
        assertFalse(UserDisplayNameResolver.isValidDisplayName(UserDisplayNameResolver.FALLBACK_UNNAMED, sampleUid))
    }

    @Test
    fun formatMemberWithRoleKeepsRealNameAndRoleForSameNamesWithDistinctUids() {
        val m1 = FamilyMember(uid = "uidAlpha1234567890123456", role = "administrador", name = "Juan Pérez")
        val m2 = FamilyMember(uid = "uidBeta9876543210987654", role = "cuidador", name = "")
        val profiles = mapOf(m2.uid to "Juan Pérez")

        assertEquals("Juan Pérez (administrador)", UserDisplayNameResolver.formatMemberWithRole(m1, profiles))
        assertEquals("Juan Pérez (cuidador)", UserDisplayNameResolver.formatMemberWithRole(m2, profiles))
        assertTrue(m1.uid != m2.uid)
    }

    @Test
    fun mentionHandleNeverExposesUid() {
        assertEquals("ronnyf", UserDisplayNameResolver.mentionHandle("ronnyf", "Ronny Feliz", sampleUid))
        assertEquals("ronnyfeliz", UserDisplayNameResolver.mentionHandle("", "Ronny Feliz", sampleUid))
        assertEquals("integrante", UserDisplayNameResolver.mentionHandle("", sampleUid, sampleUid))
    }
}
