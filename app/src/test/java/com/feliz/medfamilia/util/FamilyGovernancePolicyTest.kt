package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyInvitation
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.InviteValidationStatus
import com.feliz.medfamilia.data.model.ParsedInviteInput
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class FamilyGovernancePolicyTest {

    @Test
    fun `creacion valida nombre obligatorio y descripcion con o sin contenido`() {
        assertNotNull(FamilyGovernancePolicy.validateFamilyName(""))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("  "))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("AB"))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("---"))
        assertNotNull(FamilyGovernancePolicy.validateFamilyName("A".repeat(61)))

        assertNull(FamilyGovernancePolicy.validateFamilyName("Familia Pérez Rodríguez"))

        // Con y sin descripción
        assertNull(FamilyGovernancePolicy.validateFamilyDescription(""))
        assertNull(
            FamilyGovernancePolicy.validateFamilyDescription(
                "Grupo familiar para gestionar y dar seguimiento a la salud de nuestros integrantes."
            )
        )
        assertNotNull(FamilyGovernancePolicy.validateFamilyDescription("X".repeat(251)))
    }

    @Test
    fun `genera ID publico codigo y enlace unicos distintos al ID interno`() {
        val publicIds = (1..40).map { FamilyGovernancePolicy.generatePublicFamilyId() }
        val codes = (1..40).map { FamilyGovernancePolicy.generateInviteCode() }
        val tokens = (1..40).map { FamilyGovernancePolicy.generateInviteToken() }

        assertEquals(40, publicIds.distinct().size)
        assertEquals(40, codes.distinct().size)
        assertEquals(40, tokens.distinct().size)

        assertTrue(publicIds.all { it.startsWith("MF-") && it.length == 12 })
        assertTrue(codes.all { it.length == 10 && !it.contains('0') && !it.contains('O') && !it.contains('1') && !it.contains('I') })

        val sampleToken = tokens.first()
        val link = FamilyGovernancePolicy.buildInviteLink(sampleToken)
        assertTrue(link.startsWith("${FamilyGovernancePolicy.WEB_BASE_URL}${FamilyGovernancePolicy.WEB_JOIN_PATH}?invite="))
        assertNotEquals("internalDocId123", sampleToken)
        assertNotEquals("internalDocId123", codes.first())
    }

    @Test
    fun `parseo de enlaces web app y texto compartido recupera codigo o token`() {
        val code = FamilyGovernancePolicy.generateInviteCode()
        val formatted = FamilyGovernancePolicy.formatInviteCode(code)
        assertEquals(ParsedInviteInput.ByCode(code), FamilyGovernancePolicy.parseInviteInput(formatted))
        assertEquals(ParsedInviteInput.ByCode(code), FamilyGovernancePolicy.parseInviteInput(code.lowercase()))

        val token = FamilyGovernancePolicy.generateInviteToken()
        val webLink = FamilyGovernancePolicy.buildInviteLink(token)
        val appLink = FamilyGovernancePolicy.buildAppDeepLink(token)
        assertEquals(ParsedInviteInput.ByToken(token), FamilyGovernancePolicy.parseInviteInput(webLink))
        assertEquals(ParsedInviteInput.ByToken(token), FamilyGovernancePolicy.parseInviteInput(appLink))

        val shareMsg = FamilyGovernancePolicy.buildShareInviteText(
            familyName = "Familia Pérez Rodríguez",
            publicId = "MF-AB23-CD45",
            inviteCode = code,
            inviteLink = webLink,
            expiresAt = null
        )
        assertEquals(ParsedInviteInput.ByToken(token), FamilyGovernancePolicy.parseInviteInput(shareMsg))
    }

    @Test
    fun `rechaza invitaciones revocadas vencidas reutilizadas o de otra familia`() {
        val fam = Family(
            familyId = "fam-1",
            publicId = "MF-9999-8888",
            name = "Familia Pérez",
            createdBy = "admin-1",
            ownerId = "admin-1",
            maxMembers = 10,
            activeMemberCount = 4
        )
        val now = 1_700_000_000_000L

        val validInv = FamilyInvitation(
            inviteId = "tok-1",
            familyId = "fam-1",
            code = "ABCD2345EF",
            token = "tok-1",
            expiresAt = now + 60_000L,
            revoked = false,
            maxUses = 1,
            usedCount = 0
        )
        assertEquals(
            InviteValidationStatus.VALID,
            FamilyGovernancePolicy.validateInvitationEligibility(fam, validInv, 4, "u2", false, now).status
        )

        // Revocada
        val revokedRes = FamilyGovernancePolicy.validateInvitationEligibility(
            fam, validInv.copy(revoked = true), 4, "u2", false, now
        )
        assertEquals(InviteValidationStatus.REVOKED, revokedRes.status)

        // Vencida
        val expiredRes = FamilyGovernancePolicy.validateInvitationEligibility(
            fam, validInv.copy(expiresAt = now - 1_000L), 4, "u2", false, now
        )
        assertEquals(InviteValidationStatus.EXPIRED, expiredRes.status)

        // Ya utilizada (maxUses = 1, usedCount = 1)
        val reusedRes = FamilyGovernancePolicy.validateInvitationEligibility(
            fam, validInv.copy(usedCount = 1), 4, "u2", false, now
        )
        assertEquals(InviteValidationStatus.EXHAUSTED, reusedRes.status)

        // Familia distinta
        val mismatchRes = FamilyGovernancePolicy.validateInvitationEligibility(
            fam, validInv.copy(familyId = "fam-other"), 4, "u2", false, now
        )
        assertEquals(InviteValidationStatus.FAMILY_MISMATCH, mismatchRes.status)

        // Ya es integrante
        val alreadyRes = FamilyGovernancePolicy.validateInvitationEligibility(
            fam, validInv, 4, "u2", true, now
        )
        assertEquals(InviteValidationStatus.ALREADY_MEMBER, alreadyRes.status)
    }

    @Test
    fun `cumplimiento estricto del limite maximo y rechazo de familia completa`() {
        val famFull = Family(
            familyId = "fam-full",
            name = "Familia Llena",
            maxMembers = 10,
            activeMemberCount = 10
        )
        val cap = FamilyGovernancePolicy.computeCapacity(famFull)
        assertEquals(10, cap.maxMembers)
        assertEquals(10, cap.activeMembers)
        assertEquals(0, cap.availableSpaces)
        assertTrue(cap.isFull)

        val res = FamilyGovernancePolicy.validateInvitationEligibility(
            family = famFull,
            invitation = null,
            actualMemberCount = 10,
            userId = "u-new",
            alreadyMember = false
        )
        assertEquals(InviteValidationStatus.FAMILY_FULL, res.status)
        assertEquals(FamilyGovernancePolicy.FULL_FAMILY_TITLE, res.title)
        assertEquals(FamilyGovernancePolicy.FULL_FAMILY_MESSAGE, res.message)

        // Modificación de límite: no permite bajar del total activo
        assertNotNull(FamilyGovernancePolicy.validateMaxMembers(5, 6))
        assertNull(FamilyGovernancePolicy.validateMaxMembers(6, 6))
        assertNotNull(FamilyGovernancePolicy.validateMaxMembers(1, 1))
        assertNotNull(FamilyGovernancePolicy.validateMaxMembers(51, 2))
    }

    @Test
    fun `control concurrente impide que solicitudes simultaneas excedan el limite`() {
        val maxMembers = 10
        val activeMembers = AtomicInteger(9)
        val lock = Any()
        val pool = Executors.newFixedThreadPool(4)

        val results = (1..8).map { idx ->
            pool.submit(Callable {
                synchronized(lock) {
                    val current = activeMembers.get()
                    val famSnapshot = Family(
                        familyId = "fam-race",
                        name = "Familia Carrera",
                        maxMembers = maxMembers,
                        activeMemberCount = current
                    )
                    val check = FamilyGovernancePolicy.validateInvitationEligibility(
                        family = famSnapshot,
                        invitation = null,
                        actualMemberCount = current,
                        userId = "user-$idx",
                        alreadyMember = false
                    )
                    if (check.status == InviteValidationStatus.VALID) {
                        activeMembers.incrementAndGet()
                        true
                    } else {
                        false
                    }
                }
            })
        }.map { it.get() }
        pool.shutdown()

        assertEquals(1, results.count { it })
        assertEquals(maxMembers, activeMembers.get())
    }

    @Test
    fun `roles y permisos separan administradores de integrantes`() {
        val fam = Family(
            familyId = "fam-roles",
            name = "Familia Segura",
            createdBy = "creator",
            ownerId = "owner"
        )
        val creator = FamilyMember(uid = "creator", role = "admin", joinedAt = 1L)
        val owner = FamilyMember(uid = "owner", role = "admin", joinedAt = 2L)
        val otherAdmin = FamilyMember(uid = "admin2", role = "admin", joinedAt = 3L)
        val member = FamilyMember(uid = "member1", role = "cuidador", joinedAt = 4L)

        assertTrue(FamilyGovernancePolicy.canManageFamilySettings("admin"))
        assertTrue(FamilyGovernancePolicy.canManageInvitations("admin"))
        assertFalse(FamilyGovernancePolicy.canManageFamilySettings("cuidador"))
        assertFalse(FamilyGovernancePolicy.canManageInvitations("cuidador"))
        assertFalse(FamilyGovernancePolicy.canManageFamilySettings("readonly"))

        // Admin puede promover integrante, pero no degradar creador ni propietario
        assertTrue(FamilyGovernancePolicy.canChangeMemberRole(fam, "admin2", "admin", member, "admin"))
        assertFalse(FamilyGovernancePolicy.canChangeMemberRole(fam, "admin2", "admin", creator, "cuidador"))
        assertFalse(FamilyGovernancePolicy.canChangeMemberRole(fam, "admin2", "admin", owner, "cuidador"))

        // Solo el propietario puede degradar a otro administrador
        assertFalse(FamilyGovernancePolicy.canChangeMemberRole(fam, "admin2", "admin", otherAdmin, "cuidador"))
        assertTrue(FamilyGovernancePolicy.canChangeMemberRole(fam, "owner", "admin", otherAdmin, "cuidador"))

        // Integrante nunca puede cambiar roles
        assertFalse(FamilyGovernancePolicy.canChangeMemberRole(fam, "member1", "cuidador", otherAdmin, "readonly"))
    }

    @Test
    fun `migracion compatible detecta familias antiguas y preserva sus datos`() {
        val legacy = Family(
            familyId = "legacy-doc-id",
            name = "Familia Antigua",
            createdBy = "u1",
            ownerId = "u1",
            inviteCode = "ABC123"
        )
        assertTrue(FamilyGovernancePolicy.needsLegacyMigration(legacy, actualMemberCount = 3))

        val migrated = legacy.copy(
            publicId = "MF-7K3P-2M9N",
            inviteToken = "tok_1234567890abcdef1234",
            inviteLink = "https://medfamily-app.netlify.app/join?invite=tok_1234567890abcdef1234",
            maxMembers = 10,
            activeMemberCount = 3
        )
        assertFalse(FamilyGovernancePolicy.needsLegacyMigration(migrated, actualMemberCount = 3))
        assertTrue(FamilyGovernancePolicy.needsLegacyMigration(migrated, actualMemberCount = 4))
    }
}
