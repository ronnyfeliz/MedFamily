package com.feliz.medfamilia.data.repository

import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteDeleteScope
import com.feliz.medfamilia.util.NotePolicies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashRepositoryPolicyTest {

    @Test
    fun `delete scope distinguishes personal vs context shared accurately`() {
        assertEquals(
            NoteDeleteScope.PERSONAL,
            TrashRepository.parseDeleteScope("", NoteContextType.GENERAL, "PRIVATE_OWNER")
        )
        assertEquals(
            NoteDeleteScope.PERSONAL,
            TrashRepository.parseDeleteScope("", NoteContextType.FAMILY_CHAT, "PRIVATE_OWNER")
        )
        assertEquals(
            NoteDeleteScope.CONTEXT_SHARED,
            TrashRepository.parseDeleteScope("", NoteContextType.TREATMENT, "FAMILY_PUBLIC")
        )
        assertEquals(
            NoteDeleteScope.PERSONAL,
            TrashRepository.parseDeleteScope(NoteDeleteScope.PERSONAL.name, NoteContextType.FAMILY_CHAT, "FAMILY_PUBLIC")
        )
    }

    @Test
    fun `filterItems handles type, delete scope, and search queries cleanly`() {
        val now = 1_700_000_000_000L
        val exp = NotePolicies.computeTrashExpiryMillis(now)
        val noteItem = TrashItem(
            id = "n1",
            type = TrashItemType.NOTE,
            title = "Nota de terapia",
            subtitle = "Apunte",
            originLabel = "Notas generales",
            deleteScope = NoteDeleteScope.PERSONAL,
            deletedAtMillis = now,
            expiresAtMillis = exp,
            daysRemaining = 30,
            isExpired = false,
            deletedByUid = "u1",
            deletedByName = "Juan",
            canRestore = true,
            canPermanentlyDelete = true,
            permanentDeleteSupported = true
        )
        val treatmentItem = noteItem.copy(
            id = "t1",
            type = TrashItemType.TREATMENT,
            title = "Tratamiento Diabetes",
            originLabel = "Tratamiento familiar",
            deleteScope = NoteDeleteScope.CONTEXT_SHARED,
            permanentDeleteSupported = false,
            canPermanentlyDelete = false
        )
        val therapyItem = noteItem.copy(
            id = "th1",
            type = TrashItemType.THERAPY,
            title = "Fisioterapia",
            originLabel = "Terapia familiar",
            deleteScope = NoteDeleteScope.CONTEXT_SHARED,
            permanentDeleteSupported = false,
            canPermanentlyDelete = false
        )
        val items = listOf(noteItem, treatmentItem, therapyItem)

        assertEquals(1, TrashRepository.filterItems(items, TrashItemType.NOTE, null, "").size)
        assertEquals(2, TrashRepository.filterItems(items, null, NoteDeleteScope.CONTEXT_SHARED, "").size)
        assertEquals(listOf("t1"), TrashRepository.filterItems(items, null, null, "diabetes").map { it.id })
        assertFalse(treatmentItem.permanentDeleteSupported)
        assertTrue(noteItem.permanentDeleteSupported)
    }
}
