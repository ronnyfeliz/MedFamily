package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatNotificationPolicyTest {

    private val now = 1_766_500_000_000L

    private fun incomingMsg(
        id: String = "m1",
        senderId: String = "u_other",
        type: String = ChatMessageType.TEXT.name,
        text: String = "Hola familia",
        deleted: Boolean = false,
        pending: Boolean = false
    ) = ChatMessage(
        messageId = id,
        familyId = "fam_1",
        senderId = senderId,
        senderName = "Ana",
        type = type,
        text = text,
        createdAt = now - 1_000L,
        deletedForAll = deleted,
        isLocalPending = pending
    )

    @Test
    fun `skips initial history, own messages, duplicates, system, deleted, and pending messages`() {
        val prefs = ChatUserPrefs(uid = "me", familyId = "fam_1")

        // Historia inicial: nunca sonar ni notificar
        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(
                message = incomingMsg(),
                familyId = "fam_1",
                currentUid = "me",
                isInitialHistoryLoad = true,
                alreadyNotifiedIds = emptySet(),
                userPrefs = prefs,
                notificationsEnabled = true,
                familyNotificationsEnabled = true,
                isAppForeground = false,
                activeOpenFamilyId = null,
                nowMillis = now
            )
        )

        // Mensaje propio
        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(
                message = incomingMsg(senderId = "me"),
                familyId = "fam_1",
                currentUid = "me",
                isInitialHistoryLoad = false,
                alreadyNotifiedIds = emptySet(),
                userPrefs = prefs,
                notificationsEnabled = true,
                familyNotificationsEnabled = true,
                isAppForeground = false,
                activeOpenFamilyId = null,
                nowMillis = now
            )
        )

        // Duplicado
        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(
                message = incomingMsg(id = "m_dup"),
                familyId = "fam_1",
                currentUid = "me",
                isInitialHistoryLoad = false,
                alreadyNotifiedIds = setOf("m_dup"),
                userPrefs = prefs,
                notificationsEnabled = true,
                familyNotificationsEnabled = true,
                isAppForeground = false,
                activeOpenFamilyId = null,
                nowMillis = now
            )
        )

        // Evento del sistema, eliminado o pendiente local
        for (bad in listOf(
            incomingMsg(id = "sys", type = ChatMessageType.SYSTEM.name),
            incomingMsg(id = "del", deleted = true),
            incomingMsg(id = "pend", pending = true)
        )) {
            assertEquals(
                ChatAlertMode.NONE,
                ChatNotificationPolicy.resolveAlertMode(
                    message = bad,
                    familyId = "fam_1",
                    currentUid = "me",
                    isInitialHistoryLoad = false,
                    alreadyNotifiedIds = emptySet(),
                    userPrefs = prefs,
                    notificationsEnabled = true,
                    familyNotificationsEnabled = true,
                    isAppForeground = false,
                    activeOpenFamilyId = null,
                    nowMillis = now
                )
            )
        }
    }

    @Test
    fun `plays sound only when chat is open in foreground and shows popup outside chat`() {
        val prefs = ChatUserPrefs(uid = "me", familyId = "fam_1")
        val msg = incomingMsg(id = "m_live")

        // Dentro del mismo chat en primer plano: solo sonido, sin pop-up
        assertEquals(
            ChatAlertMode.IN_CHAT_SOUND_ONLY,
            ChatNotificationPolicy.resolveAlertMode(
                message = msg,
                familyId = "fam_1",
                currentUid = "me",
                isInitialHistoryLoad = false,
                alreadyNotifiedIds = emptySet(),
                userPrefs = prefs,
                notificationsEnabled = true,
                familyNotificationsEnabled = true,
                isAppForeground = true,
                activeOpenFamilyId = "fam_1",
                nowMillis = now
            )
        )

        // En otra pantalla (otro chat o home) o en segundo plano: notificación emergente
        for ((fg, openId) in listOf(true to "fam_2", true to null, false to "fam_1")) {
            assertEquals(
                ChatAlertMode.OUTSIDE_CHAT_NOTIFICATION,
                ChatNotificationPolicy.resolveAlertMode(
                    message = msg,
                    familyId = "fam_1",
                    currentUid = "me",
                    isInitialHistoryLoad = false,
                    alreadyNotifiedIds = emptySet(),
                    userPrefs = prefs,
                    notificationsEnabled = true,
                    familyNotificationsEnabled = true,
                    isAppForeground = fg,
                    activeOpenFamilyId = openId,
                    nowMillis = now
                )
            )
        }
    }

    @Test
    fun `respects muted chat, notification toggles, silent mode, and DND`() {
        val msg = incomingMsg(id = "m_muted")
        val mutedForever = ChatUserPrefs(uid = "me", familyId = "fam_1", mutedIndefinite = true)
        val mutedUntilFuture = ChatUserPrefs(uid = "me", familyId = "fam_1", mutedUntilMillis = now + 60_000L)
        val mutedExpired = ChatUserPrefs(uid = "me", familyId = "fam_1", mutedUntilMillis = now - 60_000L)

        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(msg, "fam_1", "me", false, emptySet(), mutedForever, true, true, false, null, now)
        )
        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(msg, "fam_1", "me", false, emptySet(), mutedUntilFuture, true, true, true, "fam_1", now)
        )
        assertEquals(
            ChatAlertMode.OUTSIDE_CHAT_NOTIFICATION,
            ChatNotificationPolicy.resolveAlertMode(msg, "fam_1", "me", false, emptySet(), mutedExpired, true, true, false, null, now)
        )
        assertEquals(
            ChatAlertMode.NONE,
            ChatNotificationPolicy.resolveAlertMode(msg, "fam_1", "me", false, emptySet(), mutedExpired, false, true, false, null, now)
        )

        assertTrue(ChatNotificationPolicy.canPlayManualSound(soundSettingAllowed = true, isRingerNormal = true, isDndAllAllowed = true))
        assertFalse(ChatNotificationPolicy.canPlayManualSound(soundSettingAllowed = false, isRingerNormal = true, isDndAllAllowed = true))
        assertFalse(ChatNotificationPolicy.canPlayManualSound(soundSettingAllowed = true, isRingerNormal = false, isDndAllAllowed = true))
        assertFalse(ChatNotificationPolicy.canPlayManualSound(soundSettingAllowed = true, isRingerNormal = true, isDndAllAllowed = false))
    }

    @Test
    fun `lock screen content stays private and media previews are human readable`() {
        assertEquals("MedFamily", ChatNotificationPolicy.buildSafeLockScreenTitle())
        assertEquals("Nuevo mensaje familiar", ChatNotificationPolicy.buildSafeLockScreenBody(1))
        assertEquals("3 mensajes familiares nuevos", ChatNotificationPolicy.buildSafeLockScreenBody(3))
        assertFalse(ChatNotificationPolicy.buildSafeLockScreenBody(2).contains("Ana"))
        assertEquals("📷 Imagen", ChatNotificationPolicy.formatMessagePreview(incomingMsg(type = ChatMessageType.IMAGE.name, text = "")))
        assertEquals("🌟 Sticker", ChatNotificationPolicy.formatMessagePreview(incomingMsg(type = ChatMessageType.STICKER.name, text = "")))
    }
}
