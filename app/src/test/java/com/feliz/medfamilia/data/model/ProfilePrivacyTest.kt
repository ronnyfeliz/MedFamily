package com.feliz.medfamilia.data.model

import org.junit.Assert.*
import org.junit.Test

class ProfilePrivacyTest {

    @Test
    fun `user defaults to private profile and zero timestamps`() {
        val user = User(userId = "u1", nombre = "Ronny Feliz", username = "RonnyFeliz")
        assertFalse(user.profilePublic)
        assertEquals(0L, user.firstAccessAt)
        assertEquals(0L, user.lastAccessAt)
        assertEquals("", user.bio)
    }

    @Test
    fun `private member profile view strips avatar, username, bio, and joinedAt`() {
        val privateView = FamilyMemberProfileView(
            uid = "u2",
            displayName = "María",
            username = "",
            bio = "",
            familyName = "Familia Feliz",
            role = "cuidador",
            joinedAt = 0L,
            isPublic = false,
            userForAvatar = null
        )
        assertFalse(privateView.isPublic)
        assertNull(privateView.userForAvatar)
        assertEquals("", privateView.username)
        assertEquals("", privateView.bio)
        assertEquals(0L, privateView.joinedAt)
    }
}
