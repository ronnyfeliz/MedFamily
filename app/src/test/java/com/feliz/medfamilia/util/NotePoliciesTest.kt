package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteFilterState
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteLinkAttachment
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteRevisionType
import com.feliz.medfamilia.data.model.NoteSortOption
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.model.Treatment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotePoliciesTest {

    private val familyA = Family(
        familyId = "famA",
        name = "Familia A",
        ownerId = "owner1",
        createdBy = "owner1",
        chatActive = true
    )

    private val adminMember = FamilyMember(uid = "admin2", role = "admin", name = "Admin2")
    private val cuidadorMember = FamilyMember(
        uid = "member3",
        role = "cuidador",
        name = "Cuidador3",
        permissions = FamilyPermissions(treatView = true, treatEdit = true, treatDelete = false, chatParticipate = true)
    )
    private val cuidadorPermCtx = EffectiveFamilyPermissionContext(
        familyId = "famA",
        uid = "member3",
        profile = FamilyPermissionProfile.OPERATIONAL,
        effectiveRole = "cuidador",
        permissions = cuidadorMember.permissions!!,
        isSuspended = false
    )
    private val adminPermCtx = EffectiveFamilyPermissionContext(
        familyId = "famA",
        uid = "owner1",
        profile = FamilyPermissionProfile.PRIMARY_ADMIN,
        effectiveRole = "admin",
        permissions = FamilyPermissions.primaryAdmin(),
        isSuspended = false
    )

    @Test
    fun `general notes are strictly private to owner regardless of requested mode`() {
        assertEquals(listOf(NotePrivacyMode.PRIVATE_OWNER), NotePolicies.resolveAllowedPrivacyModes(NoteContextType.GENERAL))
        val (mode, allowed) = NotePolicies.enforceContextualPrivacy(
            context = NoteContextType.GENERAL,
            requestedMode = NotePrivacyMode.FAMILY_PUBLIC,
            requestedAllowedUids = listOf("admin2"),
            creatorUid = "member3"
        )
        assertEquals(NotePrivacyMode.PRIVATE_OWNER, mode)
        assertTrue(allowed.isEmpty())

        val genNote = MedicalOrPersonalNote(
            noteId = "n1",
            title = "Diario personal",
            content = "Ideas de trabajo",
            contextType = NoteContextType.GENERAL.name,
            creatorUid = "member3",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name
        )
        assertTrue(NotePolicies.canViewNote(genNote, "member3"))
        assertFalse(NotePolicies.canViewNote(genNote, "owner1"))
        assertFalse(NotePolicies.canViewNote(genNote, "admin2"))
        assertFalse(NotePolicies.canChangePrivacy(genNote, "member3"))
    }

    @Test
    fun `private treatment forces private notes and finalized treatment becomes read only`() {
        val privateTreatment = Treatment(
            treatmentId = "t_priv",
            familyId = "",
            userId = "owner1",
            ownerId = "owner1",
            estado = "Activo"
        )
        assertEquals(listOf(NotePrivacyMode.PRIVATE_OWNER), NotePolicies.resolveAllowedPrivacyModes(NoteContextType.TREATMENT, privateTreatment))

        val finalizedFamilyTreatment = Treatment(
            treatmentId = "t_fin",
            familyId = "famA",
            userId = "owner1",
            ownerId = "owner1",
            estado = "Finalizado"
        )
        val famNote = MedicalOrPersonalNote(
            noteId = "nt1",
            title = "Evolución",
            contextType = NoteContextType.TREATMENT.name,
            treatmentId = "t_fin",
            familyId = "famA",
            creatorUid = "owner1",
            privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name
        )
        assertTrue(NotePolicies.canViewNote(famNote, "owner1", treatment = finalizedFamilyTreatment, treatmentPermCtx = adminPermCtx))
        assertFalse(NotePolicies.canEditNote(famNote, "owner1", treatment = finalizedFamilyTreatment, treatmentPermCtx = adminPermCtx))
        assertFalse(NotePolicies.canMoveToTrash(famNote, "owner1", treatment = finalizedFamilyTreatment, treatmentPermCtx = adminPermCtx))
        assertFalse(NotePolicies.canCreateNoteInContext("owner1", NoteContextType.TREATMENT, treatment = finalizedFamilyTreatment, treatmentPermCtx = adminPermCtx))
    }

    @Test
    fun `family chat and family treatment private notes do not leak to admins and privatizing cuts access`() {
        val chatPrivate = MedicalOrPersonalNote(
            noteId = "nc_priv",
            title = "Nota personal del cuidador",
            content = "Recordatorio privado",
            contextType = NoteContextType.FAMILY_CHAT.name,
            familyId = "famA",
            creatorUid = "member3",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name
        )
        assertTrue(NotePolicies.canViewNote(chatPrivate, "member3", family = familyA, familyMember = cuidadorMember))
        assertFalse(NotePolicies.canViewNote(chatPrivate, "admin2", family = familyA, familyMember = adminMember))

        val chatCustom = chatPrivate.copy(
            noteId = "nc_cust",
            privacyMode = NotePrivacyMode.FAMILY_CUSTOM.name,
            allowedUserIds = listOf("member4")
        )
        assertTrue(NotePolicies.canViewNote(chatCustom, "member3", family = familyA, familyMember = cuidadorMember))
        assertFalse(NotePolicies.canViewNote(chatCustom, "admin2", family = familyA, familyMember = adminMember))

        // Privatizing a treatment immediately locks notes away from other members
        val sharedTr = Treatment(treatmentId = "tr_shared", familyId = "famA", userId = "owner1", ownerId = "owner1", estado = "Activo")
        val sharedNote = MedicalOrPersonalNote(
            noteId = "nt_shared",
            contextType = NoteContextType.TREATMENT.name,
            treatmentId = "tr_shared",
            familyId = "famA",
            creatorUid = "member3",
            privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name
        )
        assertTrue(NotePolicies.canViewNote(sharedNote, "member3", treatment = sharedTr, treatmentPermCtx = cuidadorPermCtx))
        val privatizedTr = TreatmentPolicies.privatize(sharedTr)
        val privatizedNote = NotePolicies.privatizeForTreatment(sharedNote)
        assertFalse(NotePolicies.canViewNote(privatizedNote, "member3", treatment = privatizedTr))
    }

    @Test
    fun `draft validation rejects Base64 attachments and accepts safe HTTPS document links`() {
        val badBase64 = NoteLinkAttachment(
            id = "l1",
            url = "data:application/pdf;base64,JVBERi0=",
            title = "PDF Base64",
            storageKind = "HTTPS_LINK"
        )
        assertNotNull(NotePolicies.validateNoteDraft("Nota", "Texto", listOf(badBase64)))

        val goodHttps = NoteLinkAttachment(
            id = "l2",
            url = "https://drive.google.com/file/d/abc123/view",
            title = "Análisis clínico",
            storageKind = "HTTPS_LINK"
        )
        assertNull(NotePolicies.validateNoteDraft("Resultados", "Adjunto resultados", listOf(goodHttps)))
    }

    @Test
    fun `revision diff tracks field changes and 30 day trash calculation works cleanly`() {
        val before = MedicalOrPersonalNote(
            noteId = "n_diff",
            title = "Inicial",
            content = "Texto 1",
            colorKey = "DEFAULT",
            groupId = "",
            version = 1
        )
        val after = before.copy(
            title = "Inicial",
            content = "Texto 2",
            colorKey = "SKY",
            groupId = "grp_1",
            version = 2
        )
        val revs = NotePolicies.buildUpdateRevisions(before, after, "u1", "Juan", 1000L)
        assertEquals(3, revs.size)
        assertTrue(revs.any { it.revisionType == NoteRevisionType.CONTENT_EDITED.name })
        assertTrue(revs.any { it.revisionType == NoteRevisionType.COLOR_CHANGED.name })
        assertTrue(revs.any { it.revisionType == NoteRevisionType.GROUP_CHANGED.name })
        assertEquals(4, NotePolicies.buildUpdateRevisions(before.copy(title = "X"), after, "u1", "Juan", 1000L).size)

        val delAt = 1_000_000L
        val exp = NotePolicies.computeTrashExpiryMillis(delAt)
        assertEquals(30, NotePolicies.computeTrashDaysRemaining(exp, delAt, delAt))
        assertFalse(NotePolicies.isTrashExpired(delAt, exp, delAt + 1000L))
        assertTrue(NotePolicies.isTrashExpired(delAt, exp, exp + 1L))
    }

    @Test
    fun `filter and sort preserves status, archived group filtering, ungrouped filter, and search`() {
        val activeGrp = NoteGroup(groupId = "g1", name = "Control", archived = false)
        val archivedGrp = NoteGroup(groupId = "g_arch", name = "Viejo", archived = true)
        val groupsMap = mapOf("g1" to activeGrp, "g_arch" to archivedGrp)

        val n1 = MedicalOrPersonalNote(noteId = "1", title = "Alpha", content = "Dosis mañana", groupId = "g1", status = NoteStatus.ACTIVE.name, updatedAt = 300L)
        val n2 = MedicalOrPersonalNote(noteId = "2", title = "Beta", content = "Control médico", groupId = "", status = NoteStatus.ACTIVE.name, updatedAt = 500L)
        val n3 = MedicalOrPersonalNote(noteId = "3", title = "Gamma", content = "Oculta en grupo archivado", groupId = "g_arch", status = NoteStatus.ACTIVE.name, updatedAt = 600L)
        val n4 = MedicalOrPersonalNote(noteId = "4", title = "Borrada", content = "En papelera", groupId = "", status = NoteStatus.IN_TRASH.name, updatedAt = 700L)

        val defaultList = NotePolicies.filterAndSortNotes(listOf(n1, n2, n3, n4), NoteFilterState(), NoteSortOption.UPDATED_DESC, groupsMap)
        assertEquals(listOf("2", "1"), defaultList.map { it.noteId })

        val ungrouped = NotePolicies.filterAndSortNotes(listOf(n1, n2, n3), NoteFilterState(groupIdFilter = NotePolicies.UNGROUPED_FILTER_TOKEN), NoteSortOption.TITLE_ASC, groupsMap)
        assertEquals(listOf("2"), ungrouped.map { it.noteId })
    }

    @Test
    fun `unlinking family treatment revokes shared note access for members and admins`() {
        val owner = "owner_1"
        val member = "mem_1"
        val fam = Family(familyId = "fam_1", name = "Orquídea", createdBy = owner, ownerId = owner)
        val memCtx = EffectiveFamilyPermissionContext(
            familyId = "fam_1",
            familyName = "Orquídea",
            uid = member,
            profile = FamilyPermissionProfile.OPERATIONAL,
            effectiveRole = "cuidador",
            permissions = FamilyPermissions(treatView = true, treatEdit = true)
        )
        val sharedTreatment = Treatment(
            treatmentId = "t_share",
            familyId = "fam_1",
            userId = owner,
            ownerId = owner,
            createdBy = owner,
            estado = "En curso",
            notas = "Nota heredada intacta"
        )
        val sharedNote = MedicalOrPersonalNote(
            noteId = "n_tr_1",
            title = "Evolución",
            content = "Todo bien",
            contextType = NoteContextType.TREATMENT.name,
            treatmentId = "t_share",
            familyId = "fam_1",
            creatorUid = owner,
            privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name
        )
        assertTrue(NotePolicies.canViewNote(sharedNote, member, sharedTreatment, memCtx))
        assertTrue(NotePolicies.canEditNote(sharedNote, member, sharedTreatment, memCtx))

        val unlinkedTreatment = TreatmentPolicies.privatize(sharedTreatment)
        val privatizedNote = sharedNote.copy(
            familyId = "",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name,
            allowedUserIds = emptyList()
        )
        assertFalse(NotePolicies.canViewNote(privatizedNote, member, unlinkedTreatment, memCtx))
        assertFalse(NotePolicies.canCreateNoteInContext(member, NoteContextType.TREATMENT, unlinkedTreatment, memCtx))
        assertTrue(NotePolicies.canViewNote(privatizedNote, owner, unlinkedTreatment, null))
        assertEquals("Nota heredada intacta", unlinkedTreatment.notas)
    }

    @Test
    fun `family chat notes block admins on private notes and revoke removed members`() {
        val ownerAdminMember = FamilyMember(uid = "owner1", role = "admin", name = "Owner")
        val privNote = MedicalOrPersonalNote(
            noteId = "nc_priv",
            title = "Privada en chat",
            content = "Datos personales",
            contextType = NoteContextType.FAMILY_CHAT.name,
            familyId = "famA",
            creatorUid = "member3",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name
        )
        // Ni admin designado ni propietario primario ven nota PRIVATE_OWNER en chat
        assertFalse(NotePolicies.canViewNote(privNote, "admin2", family = familyA, familyMember = adminMember))
        assertFalse(NotePolicies.canViewNote(privNote, "owner1", family = familyA, familyMember = ownerAdminMember))
        assertTrue(NotePolicies.canViewNote(privNote, "member3", family = familyA, familyMember = cuidadorMember))

        val pubNote = privNote.copy(noteId = "nc_pub", privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name)
        assertTrue(NotePolicies.canViewNote(pubNote, "member3", family = familyA, familyMember = cuidadorMember))
        // Usuario expulsado (familyMember == null y no propietario primario) pierde acceso inmediato
        assertFalse(NotePolicies.canViewNote(pubNote, "member3", family = familyA, familyMember = null))
        assertFalse(NotePolicies.canCreateNoteInContext("member3", NoteContextType.FAMILY_CHAT, family = familyA, familyMember = null))
        // Propietario primario conserva acceso a notas públicas incluso sin subdocumento explícito
        assertTrue(NotePolicies.canViewNote(pubNote, "owner1", family = familyA, familyMember = null))
    }

    @Test
    fun `context filter isolates general, treatment, and family chat notes in My Notes view`() {
        val g = MedicalOrPersonalNote(noteId = "g1", title = "Personal", contextType = NoteContextType.GENERAL.name, creatorUid = "u1", updatedAt = 30L)
        val t = MedicalOrPersonalNote(noteId = "t1", title = "Tratamiento", contextType = NoteContextType.TREATMENT.name, treatmentId = "tr1", creatorUid = "u1", updatedAt = 20L)
        val c = MedicalOrPersonalNote(noteId = "c1", title = "Chat", contextType = NoteContextType.FAMILY_CHAT.name, familyId = "famA", creatorUid = "u1", updatedAt = 10L)

        val all = NotePolicies.filterAndSortNotes(listOf(g, t, c), NoteFilterState(), NoteSortOption.UPDATED_DESC, emptyMap())
        assertEquals(listOf("g1", "t1", "c1"), all.map { it.noteId })

        val onlyTr = NotePolicies.filterAndSortNotes(all, NoteFilterState(contextFilter = NoteContextType.TREATMENT), NoteSortOption.UPDATED_DESC, emptyMap())
        assertEquals(listOf("t1"), onlyTr.map { it.noteId })

        val onlyGen = NotePolicies.filterAndSortNotes(all, NoteFilterState(contextFilter = NoteContextType.GENERAL), NoteSortOption.UPDATED_DESC, emptyMap())
        assertEquals(listOf("g1"), onlyGen.map { it.noteId })

        assertFalse(NotePolicies.canChangePrivacy(g, "u1", null))
    }

    @Test
    fun `note reminders never expose sensitive title or body in notification payload and resolve safe routes`() {
        val secretTitle = "Diagnóstico confidencial VIH"
        val secretContent = "Resultados en https://secreto.org/doc.pdf"

        val generalPrivate = MedicalOrPersonalNote(
            noteId = "n_sec_1",
            title = secretTitle,
            content = secretContent,
            contextType = NoteContextType.GENERAL.name,
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name,
            creatorUid = "u1"
        )
        val pGen = NotificationHelper.buildSafeNoteReminderPayload(generalPrivate)
        assertTrue(pGen.isPrivateContent)
        assertFalse(pGen.title.contains(secretTitle))
        assertFalse(pGen.message.contains(secretTitle))
        assertFalse(pGen.message.contains(secretContent))
        assertEquals("notes_general", pGen.targetRoute)

        val sharedTr = generalPrivate.copy(
            noteId = "n_tr_pub",
            contextType = NoteContextType.TREATMENT.name,
            treatmentId = "tr_42",
            privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name
        )
        val pTr = NotificationHelper.buildSafeNoteReminderPayload(sharedTr)
        assertFalse(pTr.isPrivateContent)
        assertFalse(pTr.title.contains(secretTitle))
        assertFalse(pTr.message.contains(secretContent))
        assertEquals("treatment_notes/tr_42", pTr.targetRoute)

        val customChat = generalPrivate.copy(
            noteId = "n_ch_cust",
            contextType = NoteContextType.FAMILY_CHAT.name,
            familyId = "fam_9",
            privacyMode = NotePrivacyMode.FAMILY_CUSTOM.name,
            allowedUserIds = listOf("u2")
        )
        val pChat = NotificationHelper.buildSafeNoteReminderPayload(customChat)
        assertTrue(pChat.isPrivateContent)
        assertEquals("chat_notes/fam_9", pChat.targetRoute)
    }

    @Test
    fun `notes whose group was deleted or missing match ungrouped filter`() {
        val activeGrp = NoteGroup(groupId = "grp_alive", name = "Activa", colorKey = "SKY")
        val nInActive = MedicalOrPersonalNote(
            noteId = "n_a", title = "A", groupId = "grp_alive",
            contextType = NoteContextType.GENERAL.name, creatorUid = "u1",
            status = NoteStatus.ACTIVE.name
        )
        val nInDeleted = MedicalOrPersonalNote(
            noteId = "n_d", title = "D", groupId = "grp_deleted",
            contextType = NoteContextType.GENERAL.name, creatorUid = "u1",
            status = NoteStatus.ACTIVE.name
        )
        val nNoGroup = MedicalOrPersonalNote(
            noteId = "n_0", title = "Zero", groupId = "",
            contextType = NoteContextType.GENERAL.name, creatorUid = "u1",
            status = NoteStatus.ACTIVE.name
        )
        val ungrouped = NotePolicies.filterAndSortNotes(
            notes = listOf(nInActive, nInDeleted, nNoGroup),
            filter = NoteFilterState(groupIdFilter = NotePolicies.UNGROUPED_FILTER_TOKEN),
            sort = NoteSortOption.TITLE_ASC,
            groupsById = mapOf(activeGrp.groupId to activeGrp)
        )
        assertEquals(listOf("n_d", "n_0"), ungrouped.map { it.noteId })
    }
}
