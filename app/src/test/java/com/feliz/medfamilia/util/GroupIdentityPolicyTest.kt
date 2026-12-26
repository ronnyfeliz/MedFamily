package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupIdentityPolicyTest {

    private val family = Family(
        familyId = "fam_id_1",
        name = "Familia Pérez",
        description = "Cuidados compartidos",
        createdBy = "owner_1",
        ownerId = "owner_1",
        chatActive = true
    )
    private val ownerMember = FamilyMember(uid = "owner_1", role = "admin", name = "Propietario")
    private val adminMember = FamilyMember(uid = "admin_1", role = "admin", name = "Administrador")
    private val regularMember = FamilyMember(
        uid = "mem_1",
        role = "cuidador",
        name = "Cuidador",
        permissions = FamilyPermissions(chatParticipate = true)
    )
    private val suspendedMember = FamilyMember(
        uid = "susp_1",
        role = "cuidador",
        name = "Suspendido",
        permissionsSuspended = true,
        permissions = FamilyPermissions(chatParticipate = true)
    )
    private val readonlyMember = FamilyMember(
        uid = "ro_1",
        role = "readonly",
        name = "Solo lectura",
        permissions = FamilyPermissions(chatParticipate = false)
    )

    @Test
    fun `group photo and info edit permissions enforce owner, admin, delegated flags, and blocks`() {
        val strictCfg = FamilyChatConfig(
            familyId = "fam_id_1",
            allowMemberChangeGroupPhoto = false,
            allowMemberEditGroupInfo = false
        )
        assertTrue(ChatPolicies.canChangeGroupPhoto(family, ownerMember, strictCfg, "owner_1"))
        assertTrue(ChatPolicies.canEditGroupInfo(family, ownerMember, strictCfg, "owner_1"))
        assertTrue(ChatPolicies.canChangeGroupPhoto(family, adminMember, strictCfg, "admin_1"))
        assertTrue(ChatPolicies.canEditGroupInfo(family, adminMember, strictCfg, "admin_1"))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, regularMember, strictCfg, "mem_1"))
        assertFalse(ChatPolicies.canEditGroupInfo(family, regularMember, strictCfg, "mem_1"))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, readonlyMember, strictCfg, "ro_1"))
        assertFalse(ChatPolicies.canEditGroupInfo(family, suspendedMember, strictCfg, "susp_1"))

        val delegatedCfg = strictCfg.copy(
            allowMemberChangeGroupPhoto = true,
            allowMemberEditGroupInfo = true
        )
        // Con flags de chat activados pero reglas del Paquete 3 todavía deshabilitadas en producción,
        // los no administradores quedan bloqueados para evitar PERMISSION_DENIED.
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, regularMember, delegatedCfg, "mem_1"))
        assertFalse(ChatPolicies.canEditGroupInfo(family, regularMember, delegatedCfg, "mem_1"))
        // Con reglas del Paquete 3 habilitadas, el participante activo puede editar descripción/foto DEL CHAT,
        // pero NO puede editar el nombre compartido de la familia (`families.name`).
        assertTrue(ChatPolicies.canChangeGroupPhoto(family, regularMember, delegatedCfg, "mem_1", nonAdminRulesEnabled = true))
        assertTrue(ChatPolicies.canEditGroupInfo(family, regularMember, delegatedCfg, "mem_1", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canEditFamilyName(family, regularMember, "mem_1"))
        assertTrue(ChatPolicies.canEditFamilyName(family, ownerMember, "owner_1"))
        assertTrue(ChatPolicies.canEditFamilyName(family, adminMember, "admin_1"))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, readonlyMember, delegatedCfg, "ro_1", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, suspendedMember, delegatedCfg, "susp_1", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canEditGroupInfo(family, readonlyMember, delegatedCfg, "ro_1", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canEditGroupInfo(family, suspendedMember, delegatedCfg, "susp_1", nonAdminRulesEnabled = true))
    }

    @Test
    fun `group photo URL validator allows presets and HTTPS images while rejecting insecure or local URIs`() {
        assertTrue(ChatUrlValidator.validateMediaUrl("preset://ic_logo", allowGif = false).isSuccess)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://images.unsplash.com/photo-123.jpg", allowGif = false).isSuccess)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://example.org/group/avatar.webp", allowGif = false).isSuccess)

        assertTrue(ChatUrlValidator.validateMediaUrl("http://example.org/avatar.png", allowGif = false).isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("content://media/external/images/1", allowGif = false).isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("data:image/png;base64,AAAA", allowGif = false).isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://192.168.1.10/a.png", allowGif = false).isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://example.org/anim.gif", allowGif = false).isFailure)
    }

    @Test
    fun `group name and description respect FamilyGovernancePolicy limits`() {
        assertNotNull(FamilyGovernancePolicy.validateFamilyName(""))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("ab"))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("a".repeat(FamilyGovernancePolicy.FAMILY_NAME_MAX + 1)))
        assertNull(FamilyGovernancePolicy.validateFamilyName("Familia Pérez"))

        assertNull(FamilyGovernancePolicy.validateFamilyDescription(""))
        assertNull(FamilyGovernancePolicy.validateFamilyDescription("d".repeat(FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX)))
        assertNotNull(FamilyGovernancePolicy.validateFamilyDescription("d".repeat(FamilyGovernancePolicy.FAMILY_DESCRIPTION_MAX + 1)))
    }
}
