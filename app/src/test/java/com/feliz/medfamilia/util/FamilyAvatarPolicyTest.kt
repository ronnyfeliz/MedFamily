package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyAvatarPolicyTest {

    private val baseFamily = Family(
        familyId = "fam_01",
        name = "Familia Feliz",
        description = "Cuidado diario",
        createdBy = "creator_uid",
        ownerId = "creator_uid"
    )

    @Test
    fun strictPermissionMatrix_onlyCreatorOwnerOrActiveDesignatedAdmin() {
        val creator = FamilyMember(uid = "creator_uid", role = "admin")
        val designatedAdmin = FamilyMember(
            uid = "admin_uid",
            role = "admin",
            permissionProfile = FamilyPermissionProfile.DESIGNATED_ADMIN.name,
            permissions = FamilyPermissions.designatedAdmin()
        )
        val suspendedAdmin = designatedAdmin.copy(
            uid = "susp_admin_uid",
            permissionsSuspended = true,
            suspendedUntil = null
        )
        val caregiverWithSettingsFlag = FamilyMember(
            uid = "cg_settings_uid",
            role = "cuidador",
            permissionProfile = FamilyPermissionProfile.CUSTOM.name,
            permissions = FamilyPermissions.operational().copy(
                familyManageSettings = true,
                familyManageInvites = true
            )
        )
        val readOnly = FamilyMember(
            uid = "ro_uid",
            role = "readonly",
            permissionProfile = FamilyPermissionProfile.READ_ONLY.name,
            permissions = FamilyPermissions.readOnly()
        )

        assertTrue(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, creator, "creator_uid"))
        assertTrue(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, designatedAdmin, "admin_uid"))
        assertFalse(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, suspendedAdmin, "susp_admin_uid"))
        assertFalse(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, caregiverWithSettingsFlag, "cg_settings_uid"))
        assertFalse(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, readOnly, "ro_uid"))
        assertFalse(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily, null, "outsider_uid"))
        assertFalse(FamilyAvatarPolicy.canEditFamilyIdentity(baseFamily.copy(deleted = true), creator, "creator_uid"))
    }

    @Test
    fun buildDiceBearUrl_producesValidHttpsPngUrl() {
        val url = FamilyAvatarPolicy.buildDiceBearUrl("shapes", "Familia Feliz-1", size = 256)
        assertTrue(url.startsWith("https://api.dicebear.com/9.x/shapes/png?seed="))
        assertTrue(FamilyAvatarPolicy.isValidDiceBearAvatarUrl(url))
        assertTrue(ChatUrlValidator.validateMediaUrl(url, allowGif = false).isSuccess)
    }

    @Test
    fun validateSelection_acceptsValidImageAndInitials_rejectsUnsafe() {
        val validUrl = FamilyAvatarPolicy.buildDiceBearUrl("glass", "Test-1")
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "IMAGE",
                avatarUrl = validUrl,
                avatarStyle = "glass",
                avatarSeed = "Test-1",
                avatarColorHex = "#1565C0"
            ).isSuccess
        )
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "INITIALS",
                avatarUrl = "",
                avatarStyle = "",
                avatarSeed = "",
                avatarColorHex = "#00897B"
            ).isSuccess
        )
        // Reject HTTP
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "IMAGE",
                avatarUrl = "http://api.dicebear.com/9.x/shapes/png?seed=x",
                avatarStyle = "shapes",
                avatarSeed = "x",
                avatarColorHex = ""
            ).isFailure
        )
        // Reject javascript URI
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "IMAGE",
                avatarUrl = "javascript:alert(1)",
                avatarStyle = "shapes",
                avatarSeed = "x",
                avatarColorHex = ""
            ).isFailure
        )
        // Reject URL left in INITIALS mode
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "INITIALS",
                avatarUrl = validUrl,
                avatarStyle = "",
                avatarSeed = "",
                avatarColorHex = "#1565C0"
            ).isFailure
        )
        // Reject invalid hex color
        assertTrue(
            FamilyAvatarPolicy.validateSelection(
                avatarMode = "INITIALS",
                avatarUrl = "",
                avatarStyle = "",
                avatarSeed = "",
                avatarColorHex = "blue"
            ).isFailure
        )
    }

    @Test
    fun initialsAndDeterministicColor_areStable() {
        assertEquals("FF", FamilyAvatarPolicy.resolveInitials("Familia Feliz"))
        assertEquals("RO", FamilyAvatarPolicy.resolveInitials("Ronny"))
        assertEquals("FM", FamilyAvatarPolicy.resolveInitials("   "))
        val c1 = FamilyAvatarPolicy.resolveInitialsColorHex("Familia Feliz", "fam_01", "")
        val c2 = FamilyAvatarPolicy.resolveInitialsColorHex("Familia Feliz", "fam_01", "")
        assertEquals(c1, c2)
        assertTrue(c1.matches(Regex("^#[0-9A-F]{6}$")))
        assertEquals("#2E7D32", FamilyAvatarPolicy.resolveInitialsColorHex("Familia Feliz", "fam_01", "#2e7d32"))
    }

    @Test
    fun effectivePhotoUrl_neverMixesChatPhotoOrFallsBack() {
        val initialsFamily = baseFamily.copy(avatarMode = "INITIALS", avatarUrl = "", avatarColorHex = "#00695C")
        assertEquals("", FamilyAvatarPolicy.effectivePhotoUrl(initialsFamily))

        val imageFamily = baseFamily.copy(
            avatarMode = "IMAGE",
            avatarUrl = FamilyAvatarPolicy.buildDiceBearUrl("shapes", "Fam-1")
        )
        assertEquals(imageFamily.avatarUrl, FamilyAvatarPolicy.effectivePhotoUrl(imageFamily))
        assertEquals("", FamilyAvatarPolicy.effectivePhotoUrl(null))
    }

    @Test
    fun filterDirectoryFamilies_usesChatDescriptionNotFamilyDescription() {
        val fam = baseFamily.copy(name = "Familia Norte", description = "SOLO_FAMILIA_DESC")
        val cfg = com.feliz.medfamilia.data.model.FamilyChatConfig(
            familyId = fam.familyId,
            familyName = fam.name,
            groupDescription = "SOLO_CHAT_DESC"
        )
        val summary = com.feliz.medfamilia.data.model.FamilyChatThreadSummary(family = fam, config = cfg)
        assertEquals(1, ChatPolicies.filterDirectoryFamilies(listOf(summary), "SOLO_CHAT_DESC").size)
        assertEquals(0, ChatPolicies.filterDirectoryFamilies(listOf(summary), "SOLO_FAMILIA_DESC").size)
        assertEquals(1, ChatPolicies.filterDirectoryFamilies(listOf(summary), "Familia Norte").size)
    }
}
