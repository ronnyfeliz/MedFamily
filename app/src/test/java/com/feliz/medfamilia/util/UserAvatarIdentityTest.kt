package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class UserAvatarIdentityTest {

    private val ronnyUid = "uidRonny123456789012345"
    private val adalgisaUid = "uidAdalgisa987654321098"
    private val thirdUid = "uidThird555555555555555"

    @Test
    fun extractsInitialsConsistentlyForSimpleAndCompoundNames() {
        assertEquals("RF", UserAvatarIdentity.extractInitials("Ronny Feliz"))
        assertEquals("AF", UserAvatarIdentity.extractInitials("Adalgisa Milagros Feliz"))
        assertEquals("JP", UserAvatarIdentity.extractInitials("Juan Pérez"))
        assertEquals("MR", UserAvatarIdentity.extractInitials("María Rodríguez"))
        assertEquals("JP", UserAvatarIdentity.extractInitials("Juan Carlos Pérez Rodríguez"))
        assertEquals("MC", UserAvatarIdentity.extractInitials("María de la Cruz"))
        assertEquals("RO", UserAvatarIdentity.extractInitials("Ronny"))
        assertEquals("RO", UserAvatarIdentity.extractInitials("", username = "ronnyf"))
        assertEquals("?", UserAvatarIdentity.extractInitials("", username = "", knownUid = adalgisaUid))
        assertEquals("?", UserAvatarIdentity.extractInitials(adalgisaUid, username = "", knownUid = adalgisaUid))
        assertEquals("?", UserAvatarIdentity.extractInitials(UserDisplayNameResolver.FALLBACK_UNNAMED))
    }

    @Test
    fun neverLeaksLoggedInAuthPhotoOrDisplayNameToOtherMembers() {
        val adalgisaWithoutProfilePhoto = User(
            userId = adalgisaUid,
            nombre = "Adalgisa Milagros Feliz",
            avatarType = "GOOGLE",
            useDefaultAvatar = true,
            profileImageUrl = ""
        )

        val resolvedOther = UserAvatarIdentity.resolveAvatarIdentity(
            user = adalgisaWithoutProfilePhoto,
            authUid = ronnyUid,
            authDisplayName = "Ronny Feliz",
            authPhotoUrl = "https://lh3.googleusercontent.com/ronny-photo"
        )
        assertEquals(UserAvatarMode.INITIALS, resolvedOther.mode)
        assertEquals("AF", resolvedOther.initials)
        assertEquals("", resolvedOther.photoUrl)

        val resolvedNullOther = UserAvatarIdentity.resolveAvatarIdentity(
            user = null,
            fallbackUid = adalgisaUid,
            fallbackName = "",
            authUid = ronnyUid,
            authDisplayName = "Ronny Feliz",
            authPhotoUrl = "https://lh3.googleusercontent.com/ronny-photo"
        )
        assertEquals(UserAvatarMode.INITIALS, resolvedNullOther.mode)
        assertEquals("?", resolvedNullOther.initials)
        assertEquals("", resolvedNullOther.photoUrl)

        val ronnyUser = User(
            userId = ronnyUid,
            nombre = "Ronny Feliz",
            avatarType = "DEFAULT",
            useDefaultAvatar = true,
            profileImageUrl = ""
        )
        val resolvedSelf = UserAvatarIdentity.resolveAvatarIdentity(
            user = ronnyUser,
            authUid = ronnyUid,
            authDisplayName = "Ronny Feliz",
            authPhotoUrl = "https://lh3.googleusercontent.com/ronny-photo"
        )
        assertEquals(UserAvatarMode.PHOTO, resolvedSelf.mode)
        assertEquals("https://lh3.googleusercontent.com/ronny-photo", resolvedSelf.photoUrl)
        assertEquals("RF", resolvedSelf.initials)
    }

    @Test
    fun isolatesIdenticalNamesAndSameInitialsByUidAndCacheKey() {
        val userA = User(
            userId = ronnyUid,
            nombre = "Juan Pérez",
            profileImageUrl = "https://example.com/a.jpg",
            avatarType = "GOOGLE",
            useDefaultAvatar = false
        )
        val userB = User(
            userId = adalgisaUid,
            nombre = "Juan Pérez",
            profileImageUrl = "https://example.com/b.jpg",
            avatarType = "GOOGLE",
            useDefaultAvatar = false
        )
        val userC = User(
            userId = thirdUid,
            nombre = "Julia Peña",
            avatarType = "PRESET",
            avatarId = "avatar_02",
            useDefaultAvatar = false
        )

        val resA = UserAvatarIdentity.resolveAvatarIdentity(userA, authUid = ronnyUid)
        val resB = UserAvatarIdentity.resolveAvatarIdentity(userB, authUid = ronnyUid)
        val resC = UserAvatarIdentity.resolveAvatarIdentity(userC, authUid = ronnyUid)

        assertEquals("JP", resA.initials)
        assertEquals("JP", resB.initials)
        assertEquals("JP", resC.initials)
        assertEquals(UserAvatarMode.PHOTO, resA.mode)
        assertEquals(UserAvatarMode.PHOTO, resB.mode)
        assertEquals(UserAvatarMode.PRESET, resC.mode)
        assertEquals("avatar_02", resC.presetAvatarId)
        assertNotEquals(resA.photoUrl, resB.photoUrl)
        assertNotEquals(resA.cacheKey, resB.cacheKey)
    }

    @Test
    fun respectsPriorityAndUpdatesCacheKeyWhenPhotoChanges() {
        val v1 = User(
            userId = adalgisaUid,
            nombre = "Adalgisa Milagros Feliz",
            profileImageUrl = "https://example.com/adalgisa_v1.jpg",
            avatarType = "DEFAULT",
            useDefaultAvatar = true
        )
        val v2 = v1.copy(profileImageUrl = "https://example.com/adalgisa_v2.jpg")
        val explicitPreset = v1.copy(avatarType = "PRESET", avatarId = "avatar_05", useDefaultAvatar = false)
        val explicitInitials = v1.copy(avatarType = "INITIALS", useDefaultAvatar = false)

        val resV1 = UserAvatarIdentity.resolveAvatarIdentity(v1, authUid = ronnyUid)
        val resV2 = UserAvatarIdentity.resolveAvatarIdentity(v2, authUid = ronnyUid)
        val resPreset = UserAvatarIdentity.resolveAvatarIdentity(explicitPreset, authUid = ronnyUid)
        val resInitials = UserAvatarIdentity.resolveAvatarIdentity(explicitInitials, authUid = ronnyUid)

        assertEquals(UserAvatarMode.PHOTO, resV1.mode)
        assertEquals(UserAvatarMode.PHOTO, resV2.mode)
        assertNotEquals(resV1.cacheKey, resV2.cacheKey)
        assertEquals(UserAvatarMode.PRESET, resPreset.mode)
        assertEquals("avatar_05", resPreset.presetAvatarId)
        assertEquals(UserAvatarMode.INITIALS, resInitials.mode)
        assertEquals("AF", resInitials.initials)
    }
}
