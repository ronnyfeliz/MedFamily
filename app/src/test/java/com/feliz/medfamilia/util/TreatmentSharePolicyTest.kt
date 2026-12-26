package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreatmentSharePolicyTest {

    private fun baseTreatment(familyId: String = "") = Treatment(
        treatmentId = "t-1",
        familyId = familyId,
        userId = "owner-1",
        ownerId = "owner-1",
        createdBy = "owner-1",
        nombre = "Control Neurológico"
    )

    private fun baseFamily(
        id: String = "fam-1",
        ownerUid: String = "admin-uid",
        requireApproval: Boolean = false,
        allowSelfApproval: Boolean = false
    ) = Family(
        familyId = id,
        name = "Familia Orquídea Feliz",
        ownerId = ownerUid,
        createdBy = ownerUid,
        requireTreatmentShareApproval = requireApproval,
        allowSelfTreatmentShareApproval = allowSelfApproval
    )

    @Test
    fun `politica de incorporacion de tratamientos es independiente por familia`() {
        val famAuto = baseFamily(id = "fam-auto", requireApproval = false)
        val famApproval = baseFamily(id = "fam-approval", requireApproval = true)
        val perms = FamilyPermissionsPolicy.presetFor(FamilyPermissionProfile.OPERATIONAL)
            .copy(treatLinkToFamily = true)
        val memberAuto = FamilyPermissionsPolicy.resolveEffectivePermissions(
            famAuto, FamilyMember(uid = "owner-1", role = "cuidador", permissions = perms)
        )
        val memberApproval = FamilyPermissionsPolicy.resolveEffectivePermissions(
            famApproval, FamilyMember(uid = "owner-1", role = "cuidador", permissions = perms)
        )

        assertEquals(
            TreatmentShareDecision.AUTO_SHARE,
            TreatmentSharePolicy.evaluateShareEligibility(baseTreatment(), famAuto, memberAuto, "owner-1")
        )
        assertEquals(
            TreatmentShareDecision.REQUIRES_APPROVAL,
            TreatmentSharePolicy.evaluateShareEligibility(baseTreatment(), famApproval, memberApproval, "owner-1")
        )
    }

    @Test
    fun `administrador principal vincula directamente incluso si familia exige aprobacion`() {
        val fam = baseFamily(ownerUid = "owner-1", requireApproval = true)
        val primaryMember = FamilyMember(uid = "owner-1", role = "admin")
        val adminCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, primaryMember)

        val decision = TreatmentSharePolicy.evaluateShareEligibility(
            treatment = baseTreatment(),
            targetFamily = fam,
            permCtx = adminCtx,
            uid = "owner-1"
        )

        assertEquals(TreatmentShareDecision.AUTO_SHARE, decision)
    }

    @Test
    fun `impide compartir si ya pertenece a esa familia o el usuario no es propietario o esta suspendido`() {
        val fam = baseFamily(id = "fam-1")
        val activeMember = FamilyMember(
            uid = "owner-1",
            role = "cuidador",
            permissions = FamilyPermissionsPolicy.presetFor(FamilyPermissionProfile.OPERATIONAL)
                .copy(treatLinkToFamily = true)
        )
        val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, activeMember)
        val suspendedCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam,
            activeMember.copy(permissionsSuspended = true)
        )

        assertEquals(
            TreatmentShareDecision.ALREADY_SHARED,
            TreatmentSharePolicy.evaluateShareEligibility(baseTreatment(familyId = "fam-1"), fam, ctx, "owner-1")
        )
        assertEquals(
            TreatmentShareDecision.FORBIDDEN,
            TreatmentSharePolicy.evaluateShareEligibility(baseTreatment(), fam, ctx, "otro-uid")
        )
        assertEquals(
            TreatmentShareDecision.FORBIDDEN,
            TreatmentSharePolicy.evaluateShareEligibility(baseTreatment(), fam, suspendedCtx, "owner-1")
        )
    }

    @Test
    fun `solo administradores autorizados aprueban o rechazan segun facultades separadas`() {
        val fam = baseFamily(ownerUid = "a1", requireApproval = true)
        val adminCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam, FamilyMember(uid = "a1", role = "admin")
        )
        val approveOnlyCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam,
            FamilyMember(
                uid = "d-approve",
                role = "admin",
                permissions = FamilyPermissions.readOnly().copy(treatApproveRequests = true, treatRejectRequests = false)
            )
        )
        val rejectOnlyCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam,
            FamilyMember(
                uid = "d-reject",
                role = "admin",
                permissions = FamilyPermissions.readOnly().copy(treatApproveRequests = false, treatRejectRequests = true)
            )
        )
        val readOnlyCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            fam, FamilyMember(uid = "r1", role = "readonly", permissions = FamilyPermissions.readOnly())
        )

        assertTrue(TreatmentSharePolicy.canApproveShareRequest(adminCtx))
        assertTrue(TreatmentSharePolicy.canRejectShareRequest(adminCtx))
        assertTrue(TreatmentSharePolicy.canApproveShareRequest(approveOnlyCtx))
        assertFalse(TreatmentSharePolicy.canRejectShareRequest(approveOnlyCtx))
        assertFalse(TreatmentSharePolicy.canApproveShareRequest(rejectOnlyCtx))
        assertTrue(TreatmentSharePolicy.canRejectShareRequest(rejectOnlyCtx))
        assertFalse(TreatmentSharePolicy.canApproveShareRequest(readOnlyCtx))
        assertFalse(TreatmentSharePolicy.canRejectShareRequest(readOnlyCtx))
        assertEquals("FO", TreatmentSharePolicy.familyInitials("Familia Orquídea"))
    }

    @Test
    fun `impide auto aprobacion salvo politica expresa y bloquea doble procesamiento`() {
        val req = TreatmentShareRequest(
            requestId = "req-1",
            treatmentId = "t-1",
            targetFamilyId = "fam-1",
            requestedByUid = "req-uid",
            status = "PENDING"
        )
        val strictFam = baseFamily(ownerUid = "req-uid", requireApproval = true, allowSelfApproval = false)
        val reqAsAdminCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            strictFam,
            FamilyMember(uid = "req-uid", role = "admin")
        )

        // Incluso siendo administrador, no puede aprobar su propia solicitud sin política expresa
        assertTrue(
            TreatmentSharePolicy.evaluateRequestResponsePermission(strictFam, req, reqAsAdminCtx, "req-uid", approve = true).isFailure
        )

        // Con politica expresa del administrador principal si se permite auto-aprobar
        val permissiveFam = strictFam.copy(allowSelfTreatmentShareApproval = true)
        assertTrue(
            TreatmentSharePolicy.evaluateRequestResponsePermission(permissiveFam, req, reqAsAdminCtx, "req-uid", approve = true).isSuccess
        )

        // Una solicitud ya resuelta no puede aprobarse ni cancelarse nuevamente
        val otherAdminCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(
            strictFam.copy(ownerId = "admin-2", createdBy = "admin-2"),
            FamilyMember(uid = "admin-2", role = "admin")
        )
        val resolvedReq = req.copy(status = "APPROVED")
        assertTrue(
            TreatmentSharePolicy.evaluateRequestResponsePermission(strictFam, resolvedReq, otherAdminCtx, "admin-2", approve = true).isFailure
        )
        assertFalse(TreatmentSharePolicy.canCancelShareRequest(resolvedReq, reqAsAdminCtx, "req-uid"))
        assertTrue(TreatmentSharePolicy.canCancelShareRequest(req, reqAsAdminCtx, "req-uid"))
    }
}
