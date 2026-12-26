package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MessageReadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatEnhancementsTest {

    private fun family6Members(): Pair<Family, List<FamilyMember>> {
        val fam = Family(
            familyId = "fam-6",
            name = "Familia Seis",
            createdBy = "u1",
            ownerId = "u1",
            chatActive = true,
            activeMemberCount = 6
        )
        val tJoin = 1_700_000_000_000L
        val members = listOf(
            FamilyMember(uid = "u1", role = "admin", name = "María", joinedAt = tJoin),
            FamilyMember(uid = "u2", role = "cuidador", name = "Carlos", joinedAt = tJoin),
            FamilyMember(uid = "u3", role = "cuidador", name = "Ana", joinedAt = tJoin),
            FamilyMember(uid = "u4", role = "cuidador", name = "Pedro", joinedAt = tJoin),
            FamilyMember(uid = "u5", role = "cuidador", name = "Laura", joinedAt = tJoin),
            FamilyMember(uid = "u6", role = "readonly", name = "Sofia", joinedAt = tJoin)
        )
        return fam to members
    }

    // ==================== 6. RECEIPT & DELIVERY BUGFIX (HIGH PRIORITY) ====================

    @Test
    fun `receipt summary in 6-member group reports 5 recipients, 5 delivered, 2 read, 3 pending`() {
        val (_, members) = family6Members()
        val tSend = 1_700_000_100_000L
        val msg = ChatMessage(
            messageId = "msg-1",
            familyId = "fam-6",
            senderId = "u1",
            type = ChatMessageType.TEXT.name,
            text = "Hora de medicina",
            createdAt = tSend,
            recipientIds = listOf("u2", "u3", "u4", "u5", "u6"),
            // Includes senderId from legacy behavior + missing deliveredTo for u3 who read directly
            deliveredTo = mapOf(
                "u1" to tSend,
                "u2" to tSend + 5_000L,
                "u4" to tSend + 6_000L,
                "u5" to tSend + 7_000L,
                "u6" to tSend + 8_000L
            ),
            readBy = mapOf(
                "u1" to tSend,
                "u2" to tSend + 20_000L,
                "u3" to tSend + 30_000L
            )
        )

        val summary = ChatPolicies.computeReceiptSummary(msg, members)
        assertEquals(MessageReadStatus.READ, summary.status)
        assertEquals(5, summary.totalRecipients)
        // Delivered MUST remain 5 even when u2 and u3 have read (never subtracted!)
        assertEquals(5, summary.deliveredCount)
        assertEquals(2, summary.readCount)
        assertEquals(3, summary.pendingReadCount)
        assertEquals(listOf("u4", "u5", "u6"), summary.pendingReadUids)
        assertTrue(summary.pendingDeliveryUids.isEmpty())
    }

    @Test
    fun `receipt calculation excludes post-send joiners, outsiders, and tracks SENDING-SENT-DELIVERED-READ`() {
        val (_, members) = family6Members()
        val tSend = 1_700_000_100_000L
        val membersWithNewcomer = members + FamilyMember(
            uid = "u7_late",
            role = "cuidador",
            name = "Tardío",
            joinedAt = tSend + 120_000L
        )

        val sending = ChatMessage(
            messageId = "m_tmp",
            senderId = "u1",
            createdAt = tSend,
            recipientIds = listOf("u2", "u3", "u4", "u5", "u6"),
            isLocalPending = true
        )
        assertEquals(MessageReadStatus.SENDING, ChatPolicies.computeReadStatus(sending, "u1", membersWithNewcomer))

        val sent = sending.copy(isLocalPending = false)
        val sentSum = ChatPolicies.computeReceiptSummary(sent, membersWithNewcomer)
        assertEquals(MessageReadStatus.SENT, sentSum.status)
        assertEquals(5, sentSum.totalRecipients)
        assertEquals(0, sentSum.deliveredCount)
        assertEquals(0, sentSum.readCount)
        assertEquals(5, sentSum.pendingReadCount)

        // Outsider & late newcomer entries cannot inflate counts
        val partialDelivered = sent.copy(
            deliveredTo = mapOf("u2" to tSend + 1_000L, "u3" to tSend + 2_000L, "outsider" to tSend, "u7_late" to tSend)
        )
        val delivSum = ChatPolicies.computeReceiptSummary(partialDelivered, membersWithNewcomer)
        assertEquals(MessageReadStatus.DELIVERED, delivSum.status)
        assertEquals(5, delivSum.totalRecipients)
        assertEquals(2, delivSum.deliveredCount)
        assertEquals(0, delivSum.readCount)
        assertEquals(5, delivSum.pendingReadCount)
    }

    // ==================== 1. SYSTEM EVENTS ====================

    @Test
    fun `system events are non-editable, non-replyable, non-pinnable, and non-starrable`() {
        val (fam, members) = family6Members()
        val cfg = FamilyChatConfig(
            familyId = fam.familyId,
            allowMemberPin = true,
            allowMemberUnpin = true,
            allowMemberManageStarred = true
        )
        val admin = members.first()
        val caregiver = members[1].copy(permissions = FamilyPermissions(chatParticipate = true))
        val sysMsg = ChatMessage(
            messageId = "sys_pin_1",
            familyId = fam.familyId,
            senderId = admin.uid,
            senderName = admin.name,
            type = ChatMessageType.SYSTEM.name,
            text = "María fijó un mensaje",
            systemAction = "PIN_MESSAGE",
            createdAt = 1_700_000_000_000L
        )

        assertTrue(ChatPolicies.isSystemEvent(sysMsg))
        assertFalse(ChatPolicies.canPinMessage(fam, admin, cfg, sysMsg, admin.uid))
        assertFalse(ChatPolicies.canManageStarredMessages(fam, admin, cfg, sysMsg, admin.uid))
        assertFalse(ChatPolicies.canEditMessage(sysMsg, admin.uid, 1_700_000_010_000L))
        assertFalse(ChatPolicies.canReplyToMessage(fam, caregiver, cfg, sysMsg, caregiver.uid))
        assertFalse(ChatPolicies.canDeleteForEveryone(fam, admin, sysMsg, admin.uid))
        // Personal view cleanup ("Eliminar para mí") stays permitted
        assertTrue(ChatPolicies.canDeleteForMe(fam, caregiver, caregiver.uid))
    }

    // ==================== 3. MULTIMEDIA & LINKS CATEGORIZATION ====================

    @Test
    fun `media catalog categorizes fotos, videos, documentos, audios and enlaces and skips deleted or hidden`() {
        val t0 = 1_700_000_000_000L
        val msgs = listOf(
            ChatMessage(
                messageId = "m_photo",
                type = ChatMessageType.IMAGE.name,
                mediaUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/receta.jpg?alt=media",
                mediaTitle = "Receta",
                senderName = "María",
                createdAt = t0 + 100
            ),
            ChatMessage(
                messageId = "m_vid",
                type = ChatMessageType.VIDEO.name,
                mediaUrl = "https://example.org/terapia.mp4",
                mediaTitle = "Ejercicios",
                senderName = "Carlos",
                createdAt = t0 + 200
            ),
            ChatMessage(
                messageId = "m_doc",
                type = ChatMessageType.FILE.name,
                mediaUrl = "data:application/pdf;base64,JVBERi0=",
                mediaTitle = "informe.pdf",
                senderName = "Ana",
                createdAt = t0 + 300
            ),
            ChatMessage(
                messageId = "m_aud",
                type = ChatMessageType.AUDIO.name,
                mediaUrl = "https://example.org/indicacion.mp3",
                mediaTitle = "Audio clínica",
                senderName = "Pedro",
                createdAt = t0 + 400
            ),
            ChatMessage(
                messageId = "m_link",
                type = ChatMessageType.TEXT.name,
                text = "Revisa la guía oficial en https://medfamily-app.netlify.app/guia y la farmacia https://farmacia.example.org/sede",
                senderName = "Laura",
                createdAt = t0 + 500
            ),
            ChatMessage(
                messageId = "m_deleted",
                type = ChatMessageType.IMAGE.name,
                mediaUrl = "https://example.org/gone.png",
                deletedForAll = true,
                createdAt = t0 + 600
            ),
            ChatMessage(
                messageId = "m_hidden",
                type = ChatMessageType.FILE.name,
                mediaUrl = "data:text/plain;base64,SG9sYQ==",
                mediaTitle = "oculto.txt",
                createdAt = t0 + 700
            )
        )

        val categorized = ChatMediaService.categorizeConversationContent(msgs, hiddenMessageIds = setOf("m_hidden"))
        assertEquals(1, categorized.photos.size)
        assertEquals(1, categorized.videos.size)
        assertEquals(1, categorized.documents.size)
        assertEquals(1, categorized.audios.size)
        // 2 URLs in m_link + 3 external https URLs from m_photo/m_vid/m_aud = 5
        assertEquals(5, categorized.links.size)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://firebasestorage.googleapis.com/v0/b/x/o/file?alt=media", isFile = true).isSuccess)
    }

    // ==================== 5. ARCHIVED CHATS & BADGE ====================

    @Test
    fun `archived chats are tracked per user and excluded from main unread badge count`() {
        val activeUnread = FamilyChatThreadSummary(
            family = Family(familyId = "f1", name = "Activa"),
            userPrefs = ChatUserPrefs(uid = "u1", familyId = "f1", archived = false),
            unreadCount = 4
        )
        val archivedUnread = FamilyChatThreadSummary(
            family = Family(familyId = "f2", name = "Archivada"),
            userPrefs = ChatUserPrefs(uid = "u1", familyId = "f2", archived = true),
            unreadCount = 9
        )

        assertFalse(ChatPolicies.isArchived(activeUnread.userPrefs))
        assertTrue(ChatPolicies.isArchived(archivedUnread.userPrefs))

        ChatBadgeStore.updateFromSummaries(listOf(activeUnread, archivedUnread))
        assertEquals(4, ChatBadgeStore.unreadChatCount.value)
        ChatBadgeStore.clear()
    }
}
