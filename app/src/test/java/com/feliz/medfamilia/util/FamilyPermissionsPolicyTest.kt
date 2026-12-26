package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Treatment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyPermissionsPolicyTest {

    private fun makeFamily(
        familyId: String = "fam-1",
        ownerUid: String = "creator-uid"
    ) = Family(
        familyId = familyId,
        name = "Familia Prueba",
        createdBy = ownerUid,
        ownerId = ownerUid
    )

    @Test
    fun `primary admin and legacy role fallback compatibility`() {
        val family = makeFamily()
        val creatorMember = FamilyMember(uid = "creator-uid", role = "readonly", permissions = null)
        val legacyAdmin = FamilyMember(uid = "admin-uid", role = "admin", permissions = null)
        val legacyCuidador = FamilyMember(uid = "care-uid", role = "cuidador", permissions = null)
        val legacyReader = FamilyMember(uid = "read-uid", role = "readonly", permissions = null)
        val unknownRole = FamilyMember(uid = "unknown-uid", role = "visitor", permissions = null)

        val creatorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, creatorMember)
        assertTrue(creatorCtx.isPrimaryAdmin)
        assertEquals(FamilyPermissionProfile.PRIMARY_ADMIN, creatorCtx.profile)
        assertTrue(creatorCtx.permissions.familyManagePermissions)
        assertTrue(creatorCtx.permissions.familyManageSettings)
        assertTrue(creatorCtx.permissions.medMarkTaken)

        val adminCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, legacyAdmin)
        assertFalse(adminCtx.isPrimaryAdmin)
        assertFalse(adminCtx.permissions.familyManagePermissions)
        assertTrue(adminCtx.permissions.familyManageInvites)
        assertTrue(adminCtx.permissions.familyManageSettings)
        assertTrue(adminCtx.permissions.treatDelete)

        val careCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, legacyCuidador)
        assertEquals(FamilyPermissionProfile.OPERATIONAL, careCtx.profile)
        assertTrue(careCtx.permissions.medMarkTaken)
        assertTrue(careCtx.permissions.shopAddItem)
        assertFalse(careCtx.permissions.familyManagePermissions)

        val readCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, legacyReader)
        assertEquals(FamilyPermissionProfile.READ_ONLY, readCtx.profile)
        assertTrue(readCtx.permissions.medView)
        assertFalse(readCtx.permissions.medMarkTaken)
        assertFalse(readCtx.permissions.medMarkNotTaken)

        val unknownCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, unknownRole)
        assertEquals(FamilyPermissionProfile.READ_ONLY, unknownCtx.profile)
        assertFalse(unknownCtx.permissions.medMarkTaken)
    }

    @Test
    fun `special rule allows viewing meds without permission to mark taken or not taken`() {
        val family = makeFamily()
        val viewOnlyDoseMember = FamilyMember(
            uid = "reader-med",
            role = "cuidador",
            permissionProfile = FamilyPermissionProfile.CUSTOM.name,
            permissions = FamilyPermissions.readOnly().copy(
                medView = true,
                medViewHistory = true,
                medMarkTaken = false,
                medMarkNotTaken = false,
                medRevertAdministration = false
            )
        )

        val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, viewOnlyDoseMember)
        assertFalse(ctx.isSuspended)
        assertEquals(FamilyPermissionProfile.CUSTOM, ctx.profile)
        assertTrue(ctx.permissions.medView)
        assertTrue(ctx.permissions.medViewHistory)
        assertFalse(ctx.permissions.medMarkTaken)
        assertFalse(ctx.permissions.medMarkNotTaken)
        assertFalse(ctx.permissions.medRevertAdministration)

        val takeOnlyMember = viewOnlyDoseMember.copy(
            permissions = viewOnlyDoseMember.permissions!!.copy(medMarkTaken = true)
        )
        val takeOnlyCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, takeOnlyMember)
        assertTrue(takeOnlyCtx.permissions.medMarkTaken)
        assertFalse(takeOnlyCtx.permissions.medMarkNotTaken)
    }

    @Test
    fun `same user has independent permissions across two different families`() {
        val famA = makeFamily(familyId = "fam-a", ownerUid = "user-1")
        val famB = makeFamily(familyId = "fam-b", ownerUid = "other-owner")

        val memberInA = FamilyMember(uid = "user-1", role = "admin")
        val memberInB = FamilyMember(
            uid = "user-1",
            role = "readonly",
            permissionProfile = FamilyPermissionProfile.READ_ONLY.name,
            permissions = FamilyPermissions.readOnly()
        )

        val ctxA = FamilyPermissionsPolicy.resolveEffectivePermissions(famA, memberInA)
        val ctxB = FamilyPermissionsPolicy.resolveEffectivePermissions(famB, memberInB)

        assertTrue(ctxA.isPrimaryAdmin)
        assertTrue(ctxA.permissions.treatCreate)
        assertTrue(ctxA.permissions.stockDeleteProduct)
        assertTrue(ctxA.permissions.shopDeleteList)

        assertFalse(ctxB.isPrimaryAdmin)
        assertEquals(FamilyPermissionProfile.READ_ONLY, ctxB.profile)
        assertFalse(ctxB.permissions.treatCreate)
        assertFalse(ctxB.permissions.medMarkTaken)
        assertFalse(ctxB.permissions.stockRegisterIn)
        assertFalse(ctxB.permissions.shopAddItem)
        assertTrue(ctxB.permissions.treatView)
        assertTrue(ctxB.permissions.shopView)
    }

    @Test
    fun `treatment inventory and shopping permissions align cleanly per profile`() {
        val op = FamilyPermissions.operational()
        assertTrue(op.treatCreate)
        assertTrue(op.treatLinkToFamily)
        assertTrue(op.treatAssignMembers)
        assertTrue(op.stockRegisterIn)
        assertTrue(op.stockRegisterOut)
        assertTrue(op.shopAddItem)
        assertTrue(op.shopMarkPurchased)
        assertFalse(op.treatDelete)
        assertFalse(op.stockDeleteProduct)
        assertFalse(op.shopDeleteList)

        val ro = FamilyPermissions.readOnly()
        assertTrue(ro.treatView)
        assertTrue(ro.stockView)
        assertTrue(ro.stockViewMovements)
        assertTrue(ro.shopView)
        assertTrue(ro.shopViewHistory)
        assertFalse(ro.treatCreate)
        assertFalse(ro.stockRegisterIn)
        assertFalse(ro.shopAddItem)
        assertFalse(ro.shopMarkPurchased)
    }

    @Test
    fun `temporary suspension blocks all actions and lifts cleanly when expired`() {
        val family = makeFamily()
        val now = 1_700_000_000_000L
        val suspendedIndefinitely = FamilyMember(
            uid = "care-1",
            role = "cuidador",
            permissionProfile = FamilyPermissionProfile.OPERATIONAL.name,
            permissions = FamilyPermissions.operational(),
            permissionsSuspended = true,
            suspendedUntil = 0L
        )
        val ctxSuspended = FamilyPermissionsPolicy.resolveEffectivePermissions(family, suspendedIndefinitely, now)
        assertTrue(ctxSuspended.isSuspended)
        assertTrue(ctxSuspended.permissions.medView)
        assertTrue(ctxSuspended.permissions.shopView)
        assertFalse(ctxSuspended.permissions.medMarkTaken)
        assertFalse(ctxSuspended.permissions.medMarkNotTaken)
        assertFalse(ctxSuspended.permissions.treatCreate)
        assertFalse(ctxSuspended.permissions.shopAddItem)
        assertFalse(ctxSuspended.permissions.chatParticipate)

        val suspendedWithExpiredDate = suspendedIndefinitely.copy(suspendedUntil = now - 60_000L)
        val ctxExpired = FamilyPermissionsPolicy.resolveEffectivePermissions(family, suspendedWithExpiredDate, now)
        assertFalse(ctxExpired.isSuspended)
        assertTrue(ctxExpired.permissions.medView)
        assertTrue(ctxExpired.permissions.medMarkTaken)

        // Creator / primary admin cannot be suspended even if stale flags exist
        val primaryWithFlag = FamilyMember(
            uid = "creator-uid",
            role = "admin",
            permissionsSuspended = true
        )
        val ctxCreator = FamilyPermissionsPolicy.resolveEffectivePermissions(family, primaryWithFlag, now)
        assertFalse(ctxCreator.isSuspended)
        assertTrue(ctxCreator.isPrimaryAdmin)
        assertTrue(ctxCreator.permissions.familyManagePermissions)
    }

    @Test
    fun `privilege escalation guard prevents non-primary members from elevating themselves or admins`() {
        val family = makeFamily()
        val delegatedAdmin = FamilyMember(
            uid = "delegate-uid",
            role = "admin",
            permissionProfile = FamilyPermissionProfile.CUSTOM.name,
            permissions = FamilyPermissions.operational().copy(familyManagePermissions = true)
        )
        val creatorMember = FamilyMember(uid = "creator-uid", role = "admin")
        val targetMember = FamilyMember(uid = "target-uid", role = "readonly")

        assertFalse(FamilyPermissionsPolicy.canManageMemberPermissions(family, delegatedAdmin, creatorMember, delegatedAdmin.uid))
        assertFalse(FamilyPermissionsPolicy.canManageMemberPermissions(family, delegatedAdmin, delegatedAdmin, delegatedAdmin.uid))
        assertTrue(FamilyPermissionsPolicy.canManageMemberPermissions(family, delegatedAdmin, targetMember, delegatedAdmin.uid))
        assertTrue(FamilyPermissionsPolicy.canManageMemberPermissions(family, creatorMember, targetMember, creatorMember.uid))

        assertTrue(FamilyPermissionsPolicy.canGrantAdministrativePermission(family, creatorMember.uid))
        assertFalse(FamilyPermissionsPolicy.canGrantAdministrativePermission(family, delegatedAdmin.uid))

        val attemptedPermissions = FamilyPermissions.primaryAdmin()
        val (safeProfile, sanitized) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
            family = family,
            actorUid = delegatedAdmin.uid,
            requestedProfile = FamilyPermissionProfile.PRIMARY_ADMIN,
            requestedPerms = attemptedPermissions
        )
        assertFalse(sanitized.familyManagePermissions)
        assertFalse(sanitized.familyManageAdmins)
        assertEquals(FamilyPermissionProfile.DESIGNATED_ADMIN, safeProfile)
        assertTrue(sanitized.treatCreate)
        assertTrue(sanitized.medMarkTaken)

        val (creatorProfile, byCreator) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
            family = family,
            actorUid = creatorMember.uid,
            requestedProfile = FamilyPermissionProfile.PRIMARY_ADMIN,
            requestedPerms = attemptedPermissions
        )
        assertEquals(FamilyPermissionProfile.PRIMARY_ADMIN, creatorProfile)
        assertTrue(byCreator.familyManagePermissions)
        assertTrue(byCreator.familyManageSettings)
    }

    @Test
    fun `diff summary detects added and revoked permission labels accurately`() {
        val before = FamilyPermissions.readOnly()
        val after = before.copy(
            medMarkTaken = true,
            treatCreate = true,
            medView = false
        )
        val (beforeSummary, afterSummary) = FamilyPermissionsPolicy.summarizePermissionDiff(before, after)
        assertTrue(beforeSummary.contains("activos"))
        assertTrue(afterSummary.contains("Marcar medicamentos como TOMADOS"))
        assertTrue(afterSummary.contains("Crear tratamientos"))
        assertTrue(afterSummary.contains("-Ver medicamentos"))

        val (noChangeBefore, noChangeAfter) = FamilyPermissionsPolicy.summarizePermissionDiff(before, before)
        assertEquals("sin cambios", noChangeBefore)
        assertEquals("sin cambios", noChangeAfter)
    }

    @Test
    fun `chat sending respects granular chatParticipate and suspension flags`() {
        val config = FamilyChatConfig(familyId = "fam-1")
        val allowed = FamilyMember(
            uid = "u1",
            role = "cuidador",
            permissions = FamilyPermissions.operational().copy(chatParticipate = true)
        )
        val mutedByPerm = allowed.copy(
            permissions = FamilyPermissions.operational().copy(chatParticipate = false)
        )
        val suspended = allowed.copy(permissionsSuspended = true)

        assertTrue(ChatPolicies.canSendMessage(makeFamily(), allowed, config, allowed.uid))
        assertFalse(ChatPolicies.canSendMessage(makeFamily(), mutedByPerm, config, mutedByPerm.uid))
        assertFalse(ChatPolicies.canSendMessage(makeFamily(), suspended, config, suspended.uid))
    }

    @Test
    fun `shared family treatment reminders and notifications reach eligible participants independently of creator uid`() {
        val family = makeFamily(familyId = "fam-shared", ownerUid = "creator-uid")
        val creatorMember = FamilyMember(uid = "creator-uid", role = "admin", permissions = FamilyPermissions.primaryAdmin())
        val caregiverAssigned = FamilyMember(
            uid = "care-1",
            role = "cuidador",
            permissions = FamilyPermissions.operational()
        )
        val nonAssignedMember = FamilyMember(
            uid = "other-care",
            role = "cuidador",
            permissions = FamilyPermissions.operational()
        )
        val suspendedMember = FamilyMember(
            uid = "susp-1",
            role = "cuidador",
            permissions = FamilyPermissions.operational(),
            permissionsSuspended = true
        )
        val noViewMember = FamilyMember(
            uid = "blocked-view",
            role = "readonly",
            permissions = FamilyPermissions.readOnly().copy(medView = false, treatView = false, medScheduleReminders = false)
        )

        val sharedAllTreatment = Treatment(
            treatmentId = "t-all",
            familyId = "fam-shared",
            userId = "creator-uid",
            ownerId = "creator-uid",
            createdBy = "creator-uid",
            estado = "Activo"
        )
        // Tratamiento compartido abierto a toda la familia: incluso miembros distintos del creador reciben recordatorios
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, caregiverAssigned, sharedAllTreatment, "care-1"))
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, nonAssignedMember, sharedAllTreatment, "other-care"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, suspendedMember, sharedAllTreatment, "susp-1"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, noViewMember, sharedAllTreatment, "blocked-view"))

        val recipientsAll = FamilyPermissionsPolicy.filterAuthorizedNotificationRecipients(
            family = family,
            members = listOf(creatorMember, caregiverAssigned, nonAssignedMember, suspendedMember, noViewMember),
            treatment = sharedAllTreatment,
            actorUid = "creator-uid"
        )
        assertEquals(setOf("care-1", "other-care"), recipientsAll.map { it.uid }.toSet())

        // Tratamiento compartido con asignacion especifica: respeta asignados + propietario
        val assignedTreatment = sharedAllTreatment.copy(
            treatmentId = "t-assigned",
            assignedMemberUids = listOf("care-1")
        )
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, caregiverAssigned, assignedTreatment, "care-1"))
        assertTrue(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, creatorMember, assignedTreatment, "creator-uid"))
        assertFalse(FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(family, nonAssignedMember, assignedTreatment, "other-care"))

        val recipientsAssigned = FamilyPermissionsPolicy.filterAuthorizedNotificationRecipients(
            family = family,
            members = listOf(creatorMember, caregiverAssigned, nonAssignedMember, suspendedMember),
            treatment = assignedTreatment,
            actorUid = "creator-uid"
        )
        assertEquals(listOf("care-1"), recipientsAssigned.map { it.uid })
    }

    @Test
    fun `protege facultad de designar administradores y limita administradores designados`() {
        val fam = makeFamily(familyId = "fam-admin-test", ownerUid = "primary-uid")
        val primaryMember = FamilyMember(uid = "primary-uid", role = "admin")
        val designatedOrdinary = FamilyMember(
            uid = "desig-1",
            role = "admin",
            permissionProfile = FamilyPermissionProfile.DESIGNATED_ADMIN.name,
            permissions = FamilyPermissions.designatedAdmin()
        )
        val designatedWithAdminGrant = FamilyMember(
            uid = "desig-2",
            role = "admin",
            permissionProfile = FamilyPermissionProfile.CUSTOM.name,
            permissions = FamilyPermissions.designatedAdmin().copy(familyManageAdmins = true)
        )
        val normalMember = FamilyMember(
            uid = "mem-1",
            role = "cuidador",
            permissions = FamilyPermissions.operational()
        )

        // Preset DESIGNATED_ADMIN incluye gestion operativa/tratamientos pero NO nombrar admins ni cambiar permisos
        assertTrue(FamilyPermissionsPolicy.isDesignatedAdmin(fam, designatedOrdinary))
        assertTrue(designatedOrdinary.permissions!!.treatApproveRequests)
        assertTrue(designatedOrdinary.permissions!!.treatRejectRequests)
        assertTrue(designatedOrdinary.permissions!!.familyManageMembers)
        assertFalse(designatedOrdinary.permissions!!.familyManageAdmins)
        assertFalse(designatedOrdinary.permissions!!.familyManagePermissions)

        // Un admin designado sin familyManageAdmins NO puede nombrar ni retirar otros admins
        assertFalse(FamilyPermissionsPolicy.canDesignateAdmin(fam, designatedOrdinary, normalMember, "desig-1"))
        assertFalse(FamilyPermissionsPolicy.canRevokeAdmin(fam, designatedOrdinary, designatedWithAdminGrant, "desig-1"))
        assertFalse(
            FamilyGovernancePolicy.canChangeMemberRole(
                fam, designatedOrdinary, "desig-1", normalMember, FamilyGovernancePolicy.ROLE_ADMIN
            )
        )

        // Con autorizacion expresa familyManageAdmins si puede designar otro admin, pero nunca modificar al Principal ni escalar permisos protegidos
        assertTrue(FamilyPermissionsPolicy.canDesignateAdmin(fam, designatedWithAdminGrant, normalMember, "desig-2"))
        assertFalse(FamilyPermissionsPolicy.canDesignateAdmin(fam, designatedWithAdminGrant, primaryMember, "desig-2"))
        val (safeProf, safePerms) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
            fam,
            "desig-2",
            FamilyPermissionProfile.PRIMARY_ADMIN,
            FamilyPermissions.primaryAdmin()
        )
        assertFalse(safePerms.familyManageAdmins)
        assertFalse(safePerms.familyManagePermissions)
        assertFalse(safeProf == FamilyPermissionProfile.PRIMARY_ADMIN)

        // Solo el Administrador Principal puede retirar administración y protegerse de cambios propios
        assertTrue(FamilyPermissionsPolicy.canDesignateAdmin(fam, primaryMember, normalMember, "primary-uid"))
        assertTrue(FamilyPermissionsPolicy.canRevokeAdmin(fam, primaryMember, designatedOrdinary, "primary-uid"))
        assertFalse(FamilyPermissionsPolicy.canRevokeAdmin(fam, primaryMember, primaryMember, "primary-uid"))

        // Si se retira familyManageMembers a un administrador designado, no puede expulsar integrantes
        val limitedAdmin = designatedOrdinary.copy(
            permissions = designatedOrdinary.permissions!!.copy(familyManageMembers = false)
        )
        assertFalse(FamilySuccessionPolicy.canRemoveMember(fam, "desig-1", limitedAdmin, normalMember))
    }
}
