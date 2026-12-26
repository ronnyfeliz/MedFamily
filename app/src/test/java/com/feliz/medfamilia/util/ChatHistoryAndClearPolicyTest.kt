package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatClearMarker
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas unitarias preparadas para revisión posterior (NO ejecutadas durante esta tarea
 * porque el usuario solicitó explícitamente NO ejecutar build ni deploy).
 */
class ChatHistoryAndClearPolicyTest {

    private val family = Family(familyId = "fam_1", name = "Familia Prueba", chatActive = true)
    private val memberA = FamilyMember(uid = "uid_A", name = "Ana", role = "admin", joinedAt = 100L)
    private val memberB = FamilyMember(uid = "uid_B", name = "Beto", role = "cuidador", joinedAt = 120L)
    private val memberC = FamilyMember(uid = "uid_C", name = "Carlos", role = "cuidador", joinedAt = 500L)

    private val sharedHistory = listOf(
        ChatMessage(messageId = "m1", familyId = "fam_1", senderId = "uid_A", text = "Bienvenidos", createdAt = 200L),
        ChatMessage(messageId = "m2", familyId = "fam_1", senderId = "uid_B", text = "Hola Ana @uid_A", mentionedUserIds = listOf("uid_A"), mentionAll = true, createdAt = 300L),
        ChatMessage(messageId = "m3", familyId = "fam_1", senderId = "uid_A", text = "Recordatorio", createdAt = 400L, pinned = true, starred = true),
        ChatMessage(messageId = "m4", familyId = "fam_1", senderId = "uid_B", text = "Eliminado", createdAt = 450L, deletedForAll = true),
        ChatMessage(messageId = "m5", familyId = "fam_1", senderId = "uid_C", text = "Mensaje nuevo después de vaciar", createdAt = 700L, type = ChatMessageType.TEXT.name)
    )

    @Test
    fun scenario1_newMemberCSeesHistoricalMessagesBeforeJoinedAt() {
        assertTrue(ChatPolicies.canAccessChat(family, memberC, "uid_C"))
        val visibleForC = sharedHistory.filter { !it.deletedForAll }
        assertEquals(listOf("m1", "m2", "m3", "m5"), visibleForC.map { it.messageId })
        assertTrue(visibleForC.any { it.createdAt < memberC.joinedAt })
    }

    @Test
    fun scenario2_individualClearHidesHistoryOnlyForAWhileBAndCKeepEverything() {
        val markerA = ChatClearMarker(
            userId = "uid_A",
            familyId = "fam_1",
            clearedAt = 500L,
            lastClearedMessageId = "m3",
            createdAtServerMillis = 500L
        )

        val visibleForA = sharedHistory.filter { !it.deletedForAll && !ChatPolicies.isClearedForUser(it, markerA) }
        val visibleForB = sharedHistory.filter { !it.deletedForAll && !ChatPolicies.isClearedForUser(it, null) }
        val visibleForC = sharedHistory.filter { !it.deletedForAll && !ChatPolicies.isClearedForUser(it, null) }

        assertEquals(listOf("m5"), visibleForA.map { it.messageId })
        assertEquals(listOf("m1", "m2", "m3", "m5"), visibleForB.map { it.messageId })
        assertEquals(listOf("m1", "m2", "m3", "m5"), visibleForC.map { it.messageId })

        val (directForA, allForA) = ChatPolicies.computeUnreadMentionsBreakdown(
            messages = sharedHistory,
            uid = "uid_A",
            clearedAt = markerA.clearedAt,
            lastClearedMessageId = markerA.lastClearedMessageId
        )
        assertEquals(0, directForA)
        assertEquals(0, allForA)
    }

    @Test
    fun scenario3And4_monotonicClearMarkerPersistsAndNeverMovesBackwards() {
        val persisted = ChatPolicies.computeMonotonicClearedAt(
            existingClearedAt = 500L,
            latestMessageTimestamp = 450L,
            nowMillis = 480L
        )
        assertEquals(500L, persisted)

        val advanced = ChatPolicies.computeMonotonicClearedAt(
            existingClearedAt = 500L,
            latestMessageTimestamp = 700L,
            nowMillis = 690L
        )
        assertEquals(700L, advanced)
    }

    @Test
    fun scenario5_nonMemberCannotAccessChatAndBoundaryMessageIdIsCleared() {
        assertFalse(ChatPolicies.canAccessChat(family, null, "uid_intruder"))
        val boundaryMsg = ChatMessage(messageId = "m_edge", createdAt = 501L)
        val marker = ChatClearMarker(userId = "uid_A", familyId = "fam_1", clearedAt = 500L, lastClearedMessageId = "m_edge")
        assertTrue(ChatPolicies.isClearedForUser(boundaryMsg, marker))
        assertFalse(ChatPolicies.isClearedForUser(ChatMessage(messageId = "m_after", createdAt = 501L), marker))
    }
}
