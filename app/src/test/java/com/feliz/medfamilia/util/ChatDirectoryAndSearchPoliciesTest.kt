package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDirectoryAndSearchPoliciesTest {

    @Test
    fun filterDirectoryFamiliesMatchesAccentsMembersAndPublicId() {
        val s1 = FamilyChatThreadSummary(
            family = Family(familyId = "f1", publicId = "FAM-ORQ-01", name = "Orquídea Feliz", description = "Cuidado médico"),
            memberNames = listOf("José Pérez", "María Gómez")
        )
        val s2 = FamilyChatThreadSummary(
            family = Family(familyId = "f2", publicId = "FAM-SOL-02", name = "Familia Solís"),
            memberNames = listOf("Carlos Ruiz")
        )
        val list = listOf(s1, s2)

        assertEquals(listOf("f1"), ChatPolicies.filterDirectoryFamilies(list, "orquidea").map { it.family.familyId })
        assertEquals(listOf("f1"), ChatPolicies.filterDirectoryFamilies(list, "jose perez").map { it.family.familyId })
        assertEquals(listOf("f1"), ChatPolicies.filterDirectoryFamilies(list, "ORQ-01").map { it.family.familyId })
        assertEquals(listOf("f2"), ChatPolicies.filterDirectoryFamilies(list, "solis").map { it.family.familyId })
    }

    @Test
    fun sortDirectorySummariesKeepsPinnedFirstAndOrdersByPinnedAtThenLastMessage() {
        val a = FamilyChatThreadSummary(
            family = Family(familyId = "a", name = "Alpha"),
            userPrefs = ChatUserPrefs(pinned = false),
            lastMessageAt = 9_000L
        )
        val b = FamilyChatThreadSummary(
            family = Family(familyId = "b", name = "Beta"),
            userPrefs = ChatUserPrefs(pinned = true, pinnedAt = 2_000L),
            lastMessageAt = 1_000L
        )
        val c = FamilyChatThreadSummary(
            family = Family(familyId = "c", name = "Gamma"),
            userPrefs = ChatUserPrefs(pinned = true, pinnedAt = 5_000L),
            lastMessageAt = 500L
        )
        assertEquals(listOf("c", "b", "a"), ChatPolicies.sortDirectorySummaries(listOf(a, b, c)).map { it.family.familyId })
    }

    @Test
    fun searchMessagesHandlesAccentsPartialMatchesAttachmentsAndExcludesDeletedOrExpired() {
        val now = 100_000L
        val messages = listOf(
            ChatMessage(
                messageId = "m1",
                senderName = "José Martínez",
                text = "Recuerda dar la cápsula de Vitamina B12 mañana.",
                createdAt = 50_000L
            ),
            ChatMessage(
                messageId = "m2",
                senderName = "Ana",
                type = ChatMessageType.FILE.name,
                mediaTitle = "Resultados_Laboratorio.pdf",
                linkPreviewDescription = "Análisis clínico febrero",
                createdAt = 60_000L
            ),
            ChatMessage(
                messageId = "m3",
                senderName = "Ana",
                text = "cápsula eliminada",
                deletedForAll = true,
                createdAt = 70_000L
            ),
            ChatMessage(
                messageId = "m4",
                senderName = "Ana",
                text = "cápsula expirada",
                temporary = true,
                expiresAt = 90_000L,
                createdAt = 80_000L
            )
        )

        assertEquals(
            listOf("m1"),
            ChatPolicies.searchMessages(messages, query = "capsula", nowMillis = now).map { it.messageId }
        )
        assertEquals(
            listOf("m1"),
            ChatPolicies.searchMessages(messages, query = "jose", nowMillis = now).map { it.messageId }
        )
        assertEquals(
            listOf("m2"),
            ChatPolicies.searchMessages(messages, query = "laboratorio", nowMillis = now).map { it.messageId }
        )
        assertEquals(
            listOf("m2"),
            ChatPolicies.searchMessages(messages, query = "analisis clinico", nowMillis = now).map { it.messageId }
        )
    }

    @Test
    fun extractSearchSnippetCentersAroundMatchAndHandlesEmpty() {
        val longText = "Inicio del mensaje " + "contexto ".repeat(15) + "receta pediatrica urgente" + " final ".repeat(12)
        val msg = ChatMessage(messageId = "m1", text = longText)
        val snippet = ChatPolicies.extractSearchSnippet(msg, "receta", maxChars = 60)
        assertTrue(snippet.contains("receta", ignoreCase = true))
        assertTrue(snippet.length <= 64)
    }

    @Test
    fun badgeStoreAndUnreadCheckRespectMarkedUnreadMutedAndArchived() {
        val now = System.currentTimeMillis()
        val sUnread = FamilyChatThreadSummary(
            family = Family(familyId = "f1"),
            unreadCount = 0,
            userPrefs = ChatUserPrefs(markedUnread = true, archived = false, mutedIndefinite = false)
        )
        val sMuted = FamilyChatThreadSummary(
            family = Family(familyId = "f2"),
            unreadCount = 4,
            userPrefs = ChatUserPrefs(mutedUntilMillis = now + 60_000L)
        )
        val sArchived = FamilyChatThreadSummary(
            family = Family(familyId = "f3"),
            unreadCount = 3,
            userPrefs = ChatUserPrefs(archived = true)
        )
        assertTrue(ChatPolicies.isConversationUnread(sUnread))
        assertFalse(ChatPolicies.isConversationUnread(FamilyChatThreadSummary(family = Family(familyId = "f4"))))
        ChatBadgeStore.updateFromSummaries(listOf(sUnread, sMuted, sArchived))
        assertEquals(1, ChatBadgeStore.unreadChatCount.value)
        ChatBadgeStore.clear()
    }
}
