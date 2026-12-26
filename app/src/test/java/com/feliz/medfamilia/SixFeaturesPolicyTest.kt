package com.feliz.medfamilia

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ProfessionalSelectionInput
import com.feliz.medfamilia.util.TreatmentProfessionalHelper
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class SixFeaturesPolicyTest {

    private val family = Family(familyId = "fam1", name = "Familia Feliz", ownerId = "admin1", createdBy = "admin1")
    private val authorMember = FamilyMember(uid = "user1", role = "cuidador", name = "Ana")
    private val adminMember = FamilyMember(uid = "admin1", role = "admin", name = "Ronny")

    @Test
    fun editAndDeleteForEveryoneEnforceStrictTenMinuteWindowAndServerTime() {
        val sentAt = 1_700_000_000_000L
        val msg = ChatMessage(
            messageId = "m1",
            familyId = "fam1",
            senderId = "user1",
            type = ChatMessageType.TEXT.name,
            text = "Hola",
            createdAt = sentAt,
            createdAtServer = Timestamp(Date(sentAt))
        )

        // Dentro de 10 minutos (9m 59s y exactamente 10m 00s)
        assertTrue(ChatPolicies.canEditMessage(msg, "user1", sentAt + 599_000L))
        assertTrue(ChatPolicies.canDeleteForEveryone(family, authorMember, msg, "user1", sentAt + 600_000L))
        assertTrue(ChatPolicies.canDeleteForEveryone(family, adminMember, msg, "admin1", sentAt + 599_000L))

        // Después de 10 minutos (10m 01s): bloqueado tanto para autor como admin
        val expired = sentAt + 601_000L
        assertFalse(ChatPolicies.canEditMessage(msg, "user1", expired))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, authorMember, msg, "user1", expired))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, adminMember, msg, "admin1", expired))

        // Editar no reinicia el contador original
        val editedMsg = msg.copy(edited = true, editedAt = sentAt + 500_000L)
        assertFalse(ChatPolicies.canEditMessage(editedMsg, "user1", expired))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, authorMember, editedMsg, "user1", expired))

        // Manipular createdAt cliente NO evade createdAtServer
        val tamperedMsg = msg.copy(createdAt = expired + 100_000L)
        assertFalse(ChatPolicies.canEditMessage(tamperedMsg, "user1", expired))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, authorMember, tamperedMsg, "user1", expired))

        // Mensajes del sistema siempre bloqueados
        val sysMsg = msg.copy(type = ChatMessageType.SYSTEM.name)
        assertFalse(ChatPolicies.canEditMessage(sysMsg, "user1", sentAt + 1_000L))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, adminMember, sysMsg, "admin1", sentAt + 1_000L))

        // Eliminar para mí sigue disponible después de los 10 minutos
        assertTrue(ChatPolicies.canDeleteForMe(family, authorMember, "user1"))
    }

    @Test
    fun treatmentSupportsCombinedDirectoryAndManualProfessionalsAndUpdatesCleanly() {
        val initial = listOf(
            ProfessionalSelectionInput(
                doctorId = "doc_1",
                displayName = "Dr. Luis Pérez",
                specialty = "Cardiología",
                role = TreatmentProfessionalHelper.ROLE_RESPONSIBLE
            ),
            ProfessionalSelectionInput(
                doctorId = "",
                displayName = "Dra. Sofía Gómez",
                role = TreatmentProfessionalHelper.ROLE_COLLABORATOR
            )
        )
        val saved = TreatmentProfessionalHelper.applyAssignmentChanges(
            existingAssignments = emptyList(),
            nextSelections = initial,
            actorUid = "user1",
            actorName = "Ana",
            reason = "Alta inicial"
        )
        val projected = TreatmentProfessionalHelper.projectLegacyFields(saved)
        assertEquals(listOf("doc_1"), projected.activeDoctorIds)
        assertEquals("doc_1", projected.primaryDoctorId)
        assertTrue(projected.responsibleSummary.contains("Dr. Luis Pérez"))
        assertTrue(projected.responsibleSummary.contains("Dra. Sofía Gómez"))

        // Reemplazar profesional manual por otro y mantener el del directorio
        val replaced = listOf(
            initial[0],
            ProfessionalSelectionInput(
                doctorId = "",
                displayName = "Dr. Marcos Díaz",
                role = TreatmentProfessionalHelper.ROLE_COLLABORATOR
            )
        )
        val afterReplace = TreatmentProfessionalHelper.applyAssignmentChanges(
            existingAssignments = saved,
            nextSelections = replaced,
            actorUid = "user1",
            actorName = "Ana",
            reason = "Interconsulta"
        )
        val projectedAfter = TreatmentProfessionalHelper.projectLegacyFields(afterReplace)
        assertEquals(listOf("doc_1"), projectedAfter.activeDoctorIds)
        assertTrue(projectedAfter.responsibleSummary.contains("Dr. Luis Pérez"))
        assertTrue(projectedAfter.responsibleSummary.contains("Dr. Marcos Díaz"))
        assertFalse(projectedAfter.responsibleSummary.contains("Dra. Sofía Gómez"))
    }

    @Test
    fun primaryProfessionalFollowsOldestAssociationManualOverrideUnlinkFallbackAndLegacyData() {
        val t1 = 1_000L
        val t2 = 2_000L
        val t3 = 3_000L

        // 1. Default principal = oldest by associatedAt (even if placed second in input list)
        val added = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = emptyList(),
            nextSelections = listOf(
                ProfessionalSelectionInput(doctorId = "doc_new", displayName = "Dr. Nuevo", associatedAt = t2),
                ProfessionalSelectionInput(doctorId = "doc_old", displayName = "Dr. Antiguo", associatedAt = t1)
            ),
            actorUid = "u1",
            actorName = "Ronny",
            nowMillis = t2,
            manualPrimaryOverride = false
        )
        assertFalse(added.primaryProfessionalManuallySet)
        val active1 = TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(added.assignments)
        assertEquals("doc_old", active1.first().doctorId)
        assertEquals("Principal", TreatmentProfessionalHelper.roleDisplayLabel(active1.first().role))
        assertEquals(1, active1.count { it.role == TreatmentProfessionalHelper.ROLE_RESPONSIBLE })

        // 2. Manual choice overrides seniority and preserves original associatedAt
        val manual = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = added.assignments,
            nextSelections = listOf(
                ProfessionalSelectionInput(doctorId = "doc_old", displayName = "Dr. Antiguo", role = TreatmentProfessionalHelper.ROLE_COLLABORATOR),
                ProfessionalSelectionInput(doctorId = "doc_new", displayName = "Dr. Nuevo", role = TreatmentProfessionalHelper.ROLE_RESPONSIBLE)
            ),
            actorUid = "u1",
            actorName = "Ronny",
            reason = "Referido como cabecera",
            nowMillis = t3,
            manualPrimaryOverride = true
        )
        assertTrue(manual.primaryProfessionalManuallySet)
        val active2 = TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(manual.assignments)
        assertEquals("doc_new", active2.first().doctorId)
        assertEquals(t2, active2.first().associatedAt)
        assertEquals(t1, active2.last().associatedAt)
        assertEquals("Referido como cabecera", active2.first().reason)

        // 3. Adding a third collaborator preserves manual override
        val withThird = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = manual.assignments,
            nextSelections = listOf(
                ProfessionalSelectionInput(doctorId = "doc_old", displayName = "Dr. Antiguo"),
                ProfessionalSelectionInput(doctorId = "doc_new", displayName = "Dr. Nuevo"),
                ProfessionalSelectionInput(doctorId = "doc_mid", displayName = "Dra. Tercera", associatedAt = 2_500L)
            ),
            actorUid = "u1",
            actorName = "Ronny",
            nowMillis = 4_000L,
            manualPrimaryOverride = false,
            previousManualOverride = manual.primaryProfessionalManuallySet
        )
        assertTrue(withThird.primaryProfessionalManuallySet)
        assertEquals("doc_new", TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(withThird.assignments).first().doctorId)

        // 4. Unlinking the manual principal promotes the oldest remaining professional automatically
        val afterUnlink = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = withThird.assignments,
            nextSelections = listOf(
                ProfessionalSelectionInput(doctorId = "doc_mid", displayName = "Dra. Tercera"),
                ProfessionalSelectionInput(doctorId = "doc_old", displayName = "Dr. Antiguo")
            ),
            actorUid = "u1",
            actorName = "Ronny",
            reason = "Alta del especialista",
            nowMillis = 5_000L,
            manualPrimaryOverride = false,
            previousManualOverride = withThird.primaryProfessionalManuallySet
        )
        assertFalse(afterUnlink.primaryProfessionalManuallySet)
        val active4 = TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(afterUnlink.assignments)
        assertEquals("doc_old", active4.first().doctorId)
        assertEquals(1, active4.count { it.role == TreatmentProfessionalHelper.ROLE_RESPONSIBLE })

        // 5. Legacy treatment without associatedAt preserves current responsible professional
        val legacy = com.feliz.medfamilia.data.model.Treatment(
            treatmentId = "tr_legacy",
            professionalIds = listOf("doc_a", "doc_b"),
            primaryProfessionalId = "doc_b",
            responsibleProfessional = "Dr. A, Dr. B"
        )
        val hydrated = TreatmentProfessionalHelper.hydrateAssignments(legacy)
        val legacyResult = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = hydrated,
            nextSelections = hydrated.map {
                ProfessionalSelectionInput(doctorId = it.doctorId, displayName = it.displayName, role = it.role)
            },
            actorUid = "u1",
            actorName = "Ronny",
            nowMillis = 6_000L,
            manualPrimaryOverride = false
        )
        assertEquals("doc_b", TreatmentProfessionalHelper.sortActiveWithPrimaryFirst(legacyResult.assignments).first().doctorId)
    }
}
