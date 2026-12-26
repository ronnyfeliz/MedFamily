package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatPollOption
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.ZoneId
import java.util.zip.ZipInputStream

class ChatFeaturesUpgradeTest {

    private fun testFamily() = Family(
        familyId = "fam-upg-1",
        name = "Familia Rodríguez",
        description = "Grupo de cuidado médico",
        createdBy = "owner-1",
        ownerId = "owner-1",
        chatActive = true,
        activeMemberCount = 3
    )

    private val adminMember = FamilyMember(uid = "owner-1", role = "admin", name = "Carlos")
    private val memberAna = FamilyMember(
        uid = "member-ana",
        role = "cuidador",
        name = "Ana",
        permissions = FamilyPermissions(chatParticipate = true, familyViewMembers = true)
    )
    private val readOnlyMember = FamilyMember(
        uid = "member-ro",
        role = "readonly",
        name = "Luis",
        permissions = FamilyPermissions(chatParticipate = false, familyViewMembers = true)
    )
    private val suspendedMember = FamilyMember(
        uid = "member-susp",
        role = "cuidador",
        name = "Pedro",
        permissionsSuspended = true
    )

    // ==================== 1. LOGIN BRUTE-FORCE PROTECTION ====================

    @Test
    fun `login blocks for 3 minutes after 5 consecutive credential failures and unlocks after expiry`() {
        var state = LoginAttemptGuard.AttemptState()
        val t0 = 1_700_000_000_000L
        val e0 = 50_000L

        for (i in 1..4) {
            state = LoginAttemptGuard.recordCredentialFailure(state, t0 + i * 1_000L, e0 + i * 1_000L)
            assertEquals(i, state.failedCount)
            assertEquals(5 - i, state.remainingAttempts)
            assertFalse(state.isLocked(t0 + i * 1_000L, e0 + i * 1_000L))
        }

        // 5th wrong attempt triggers 180s lock
        val lockTime = t0 + 5_000L
        val lockElapsed = e0 + 5_000L
        state = LoginAttemptGuard.recordCredentialFailure(state, lockTime, lockElapsed)
        assertEquals(5, state.failedCount)
        assertEquals(0, state.remainingAttempts)
        assertTrue(state.isLocked(lockTime, lockElapsed))
        assertEquals(180, state.remainingSeconds(lockTime, lockElapsed))

        // Live countdown at 45s elapsed
        assertTrue(state.isLocked(lockTime + 45_000L, lockElapsed + 45_000L))
        assertEquals(135, state.remainingSeconds(lockTime + 45_000L, lockElapsed + 45_000L))

        // Clock rolled backwards on wall time cannot bypass monotonic elapsed guard
        assertTrue(state.isLocked(lockTime - 60_000L, lockElapsed + 10_000L))

        // After 3 minutes on both wall and monotonic clocks, state unlocks and refreshes cleanly
        val afterExpiryEpoch = lockTime + LoginAttemptGuard.LOCKOUT_DURATION_MS
        val afterExpiryElapsed = lockElapsed + LoginAttemptGuard.LOCKOUT_DURATION_MS
        assertFalse(state.isLocked(afterExpiryEpoch, afterExpiryElapsed))
        val refreshed = LoginAttemptGuard.refreshIfExpired(state, afterExpiryEpoch, afterExpiryElapsed)
        assertEquals(0, refreshed.failedCount)
        assertEquals(5, refreshed.remainingAttempts)
    }

    @Test
    fun `login resets counter immediately upon successful authentication`() {
        var state = LoginAttemptGuard.AttemptState()
        state = LoginAttemptGuard.recordCredentialFailure(state, 10_000L, 1_000L)
        state = LoginAttemptGuard.recordCredentialFailure(state, 11_000L, 2_000L)
        assertEquals(2, state.failedCount)

        state = LoginAttemptGuard.reset()
        assertEquals(0, state.failedCount)
        assertFalse(state.isLocked(12_000L, 3_000L))
    }

    @Test
    fun `network outages and non-credential exceptions never count as wrong password attempts`() {
        assertFalse(LoginAttemptGuard.isCredentialFailure(IOException("Unable to resolve host")))
        assertFalse(LoginAttemptGuard.isCredentialFailure(SocketTimeoutException("connect timed out")))
        assertFalse(
            LoginAttemptGuard.isCredentialFailure(
                RuntimeException("Firebase unreachable", IOException("ECONNREFUSED"))
            )
        )
        assertFalse(
            LoginAttemptGuard.isCredentialErrorCode(
                errorCode = "ERROR_TOO_MANY_REQUESTS",
                message = "Too many requests from device",
                isInvalidCredentialsType = false,
                isInvalidUserType = false,
                isNetworkErrorType = false
            )
        )
        assertFalse(
            LoginAttemptGuard.isCredentialErrorCode(
                errorCode = "ERROR_NETWORK_REQUEST_FAILED",
                message = "timeout",
                isInvalidCredentialsType = false,
                isInvalidUserType = false,
                isNetworkErrorType = true
            )
        )
        assertTrue(
            LoginAttemptGuard.isCredentialErrorCode(
                errorCode = "ERROR_INVALID_CREDENTIAL",
                message = "The supplied auth credential is incorrect",
                isInvalidCredentialsType = true,
                isInvalidUserType = false,
                isNetworkErrorType = false
            )
        )
        assertTrue(
            LoginAttemptGuard.isCredentialErrorCode(
                errorCode = "ERROR_USER_NOT_FOUND",
                message = "There is no user record",
                isInvalidCredentialsType = false,
                isInvalidUserType = true,
                isNetworkErrorType = false
            )
        )
    }

    // ==================== 2. GROUP PERMISSIONS ====================

    @Test
    fun `granular group permissions enforce every flag independently between all members and admins only`() {
        val family = testFamily()
        val msg = ChatMessage(messageId = "m1", familyId = family.familyId, senderId = "owner-1", text = "Aviso")

        val restrictedCfg = FamilyChatConfig(familyId = family.familyId)
        assertTrue(ChatPolicies.canConfigureGroupPermissions(family, adminMember, "owner-1"))
        assertFalse(ChatPolicies.canConfigureGroupPermissions(family, memberAna, "member-ana"))

        // When restricted: admin can do all 6; normal member cannot do any
        assertTrue(ChatPolicies.canPinMessage(family, adminMember, restrictedCfg, msg, "owner-1"))
        assertTrue(ChatPolicies.canUnpinMessage(family, adminMember, restrictedCfg, msg, "owner-1"))
        assertTrue(ChatPolicies.canEditGroupInfo(family, adminMember, restrictedCfg, "owner-1"))
        assertTrue(ChatPolicies.canManageParticipants(family, adminMember, restrictedCfg, "owner-1"))
        assertTrue(ChatPolicies.canChangeGroupPhoto(family, adminMember, restrictedCfg, "owner-1"))
        assertTrue(ChatPolicies.canManageStarredMessages(family, adminMember, restrictedCfg, msg, "owner-1"))

        assertFalse(ChatPolicies.canPinMessage(family, memberAna, restrictedCfg, msg, "member-ana"))
        assertFalse(ChatPolicies.canUnpinMessage(family, memberAna, restrictedCfg, msg, "member-ana"))
        assertFalse(ChatPolicies.canEditGroupInfo(family, memberAna, restrictedCfg, "member-ana"))
        assertFalse(ChatPolicies.canManageParticipants(family, memberAna, restrictedCfg, "member-ana"))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, memberAna, restrictedCfg, "member-ana"))
        assertFalse(ChatPolicies.canManageStarredMessages(family, memberAna, restrictedCfg, msg, "member-ana"))

        // Independent pin vs unpin
        val pinOnlyCfg = restrictedCfg.copy(allowMemberPin = true, allowMemberUnpin = false)
        assertTrue(ChatPolicies.canPinMessage(family, memberAna, pinOnlyCfg, msg, "member-ana"))
        assertFalse(ChatPolicies.canUnpinMessage(family, memberAna, pinOnlyCfg, msg, "member-ana"))

        // Individual feature delegation works for active participant, stays denied for readonly/suspended
        val fullOpenCfg = FamilyChatConfig(
            familyId = family.familyId,
            allowMemberPin = true,
            allowMemberUnpin = true,
            allowMemberEditGroupInfo = true,
            allowMemberManageParticipants = true,
            allowMemberChangeGroupPhoto = true,
            allowMemberManageStarred = true
        )
        assertTrue(ChatPolicies.canUnpinMessage(family, memberAna, fullOpenCfg, msg, "member-ana"))
        // Con reglas de Paquete 3 todavía sin desplegar (default false), no se expone edición delegada no-admin.
        assertFalse(ChatPolicies.canEditGroupInfo(family, memberAna, fullOpenCfg, "member-ana"))
        assertFalse(ChatPolicies.canChangeGroupPhoto(family, memberAna, fullOpenCfg, "member-ana"))
        // Los flags de chat delegan descripción/foto DEL CHAT al activar Paquete 3, pero el nombre sigue admin-only.
        assertTrue(ChatPolicies.canEditGroupInfo(family, memberAna, fullOpenCfg, "member-ana", nonAdminRulesEnabled = true))
        assertTrue(ChatPolicies.canManageParticipants(family, memberAna, fullOpenCfg, "member-ana"))
        assertTrue(ChatPolicies.canChangeGroupPhoto(family, memberAna, fullOpenCfg, "member-ana", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canEditFamilyName(family, memberAna, "member-ana"))
        assertTrue(ChatPolicies.canManageStarredMessages(family, memberAna, fullOpenCfg, msg, "member-ana"))

        assertFalse(ChatPolicies.canEditGroupInfo(family, readOnlyMember, fullOpenCfg, "member-ro", nonAdminRulesEnabled = true))
        assertFalse(ChatPolicies.canManageStarredMessages(family, suspendedMember, fullOpenCfg, msg, "member-susp"))
    }

    // ==================== 3. SWIPE TO REPLY & 4. DELETE FOR ME ====================

    @Test
    fun `reply policy supports text and all multimedia types while excluding system and deleted messages`() {
        val family = testFamily()
        val cfg = FamilyChatConfig(familyId = family.familyId)

        listOf(
            ChatMessageType.TEXT,
            ChatMessageType.IMAGE,
            ChatMessageType.VIDEO,
            ChatMessageType.AUDIO,
            ChatMessageType.FILE,
            ChatMessageType.GIF,
            ChatMessageType.STICKER,
            ChatMessageType.POLL
        ).forEach { kind ->
            val m = ChatMessage(messageId = "msg_${kind.name}", familyId = family.familyId, type = kind.name)
            assertTrue("Expected reply allowed for $kind", ChatPolicies.canReplyToMessage(family, memberAna, cfg, m, "member-ana"))
        }

        val deletedMsg = ChatMessage(messageId = "m_del", familyId = family.familyId, deletedForAll = true)
        val systemMsg = ChatMessage(messageId = "m_sys", familyId = family.familyId, type = ChatMessageType.SYSTEM.name)
        assertFalse(ChatPolicies.canReplyToMessage(family, memberAna, cfg, deletedMsg, "member-ana"))
        assertFalse(ChatPolicies.canReplyToMessage(family, memberAna, cfg, systemMsg, "member-ana"))
    }

    @Test
    fun `delete for me isolates hidden messages only to the acting user`() {
        val family = testFamily()
        assertTrue(ChatPolicies.canDeleteForMe(family, memberAna, "member-ana"))
        assertTrue(ChatPolicies.canDeleteForMe(family, readOnlyMember, "member-ro"))
        assertFalse(ChatPolicies.canDeleteForMe(family, null, "outsider"))

        val m1 = ChatMessage(messageId = "m1", familyId = family.familyId, text = "Hola")
        val m2 = ChatMessage(messageId = "m2", familyId = family.familyId, text = "Recordatorio")
        val hiddenForAna = setOf("m1")

        assertTrue(ChatPolicies.isHiddenForUser(m1, hiddenForAna))
        assertFalse(ChatPolicies.isHiddenForUser(m2, hiddenForAna))
    }

    // ==================== 5. CHAT EXPORT (TXT / JSON / ZIP) ====================

    @Test
    fun `chat export TXT and JSON include sender, timestamps, replies, polls and metadata`() {
        val family = testFamily()
        val cfg = FamilyChatConfig(familyId = family.familyId, familyName = "Familia Rodríguez")
        val profiles = mapOf(
            "owner-1" to User(userId = "owner-1", nombre = "Carlos", username = "carlos_r"),
            "member-ana" to User(userId = "member-ana", nombre = "Ana", username = "ana_r")
        )
        val members = listOf(adminMember, memberAna)
        val messages = listOf(
            ChatMessage(
                messageId = "msg-1",
                familyId = family.familyId,
                senderId = "owner-1",
                senderName = "Carlos",
                senderUsername = "carlos_r",
                senderRole = "admin",
                type = ChatMessageType.TEXT.name,
                text = "¿Tomó la dosis de la mañana?",
                createdAt = 1_765_800_000_000L,
                pinned = true,
                pinnedByName = "Carlos"
            ),
            ChatMessage(
                messageId = "msg-2",
                familyId = family.familyId,
                senderId = "member-ana",
                senderName = "Ana",
                senderUsername = "ana_r",
                type = ChatMessageType.TEXT.name,
                text = "Sí, a las 8:15 a. m.",
                replyToMessageId = "msg-1",
                replyToSenderName = "Carlos",
                replyToPreview = "¿Tomó la dosis de la mañana?",
                createdAt = 1_765_800_060_000L,
                starred = true,
                starredByName = "Carlos"
            ),
            ChatMessage(
                messageId = "msg-3",
                familyId = family.familyId,
                senderId = "owner-1",
                senderName = "Carlos",
                type = ChatMessageType.POLL.name,
                poll = ChatPoll(
                    question = "¿Confirmar consulta?",
                    options = listOf(ChatPollOption("o1", "Sí", listOf("owner-1", "member-ana")))
                ),
                createdAt = 1_765_800_120_000L
            )
        )

        val txt = ChatExportEngine.buildTxtContent(
            family = family,
            config = cfg,
            messages = messages,
            members = members,
            memberProfiles = profiles,
            exportedByName = "Carlos",
            exportedAtMillis = 1_765_800_200_000L,
            zoneId = ZoneId.of("UTC")
        )
        assertTrue(txt.contains("Familia Rodríguez"))
        assertTrue(txt.contains("¿Tomó la dosis de la mañana?"))
        assertTrue(txt.contains("En respuesta a Carlos [msg-1]"))
        assertTrue(txt.contains("[Encuesta] ¿Confirmar consulta?"))
        assertTrue(txt.contains("Sí (2 votos)"))

        val jsonStr = ChatExportEngine.buildJsonContent(
            family = family,
            config = cfg,
            messages = messages,
            members = members,
            memberProfiles = profiles,
            exportedByName = "Carlos",
            exportedByUid = "owner-1",
            exportedAtMillis = 1_765_800_200_000L,
            zoneId = ZoneId.of("UTC")
        )
        assertTrue(jsonStr.contains(""""schema": "medfamily.chat.export.v1""""))
        assertTrue(jsonStr.contains(""""totalMessages": 3"""))
        assertTrue(jsonStr.contains(""""replyTo": {"messageId": "msg-1""""))
        assertTrue(jsonStr.contains(""""starred": true"""))
    }

    @Test
    fun `chat export ZIP organizes media folders, maps indice_multimedia and tolerates missing media cleanly`() {
        val family = testFamily()
        val cfg = FamilyChatConfig(familyId = family.familyId, familyName = "Familia ZIP")
        val members = listOf(adminMember, memberAna)
        val messages = mutableListOf(
            ChatMessage(
                messageId = "m_img",
                familyId = family.familyId,
                senderId = "owner-1",
                senderName = "Carlos",
                type = ChatMessageType.IMAGE.name,
                mediaUrl = "https://mock/foto_receta.jpg",
                mediaTitle = "Receta médica",
                createdAt = 1_765_800_001_000L
            ),
            ChatMessage(
                messageId = "m_vid",
                familyId = family.familyId,
                senderId = "member-ana",
                senderName = "Ana",
                type = ChatMessageType.VIDEO.name,
                mediaUrl = "https://mock/ejercicios.mp4",
                mediaTitle = "Terapia física",
                createdAt = 1_765_800_002_000L
            ),
            ChatMessage(
                messageId = "m_aud",
                familyId = family.familyId,
                senderId = "member-ana",
                senderName = "Ana",
                type = ChatMessageType.AUDIO.name,
                mediaUrl = "https://mock/nota.mp3",
                mediaTitle = "Instrucciones doctor",
                createdAt = 1_765_800_003_000L
            ),
            ChatMessage(
                messageId = "m_doc",
                familyId = family.familyId,
                senderId = "owner-1",
                senderName = "Carlos",
                type = ChatMessageType.FILE.name,
                mediaUrl = "https://mock/analisis.pdf",
                mediaTitle = "Laboratorio.pdf",
                createdAt = 1_765_800_004_000L
            ),
            ChatMessage(
                messageId = "m_missing",
                familyId = family.familyId,
                senderId = "member-ana",
                senderName = "Ana",
                type = ChatMessageType.IMAGE.name,
                mediaUrl = "https://mock/404.png",
                mediaTitle = "Foto caída",
                createdAt = 1_765_800_005_000L
            ),
            ChatMessage(
                messageId = "m_gif",
                familyId = family.familyId,
                senderId = "owner-1",
                senderName = "Carlos",
                type = ChatMessageType.GIF.name,
                mediaUrl = "https://mock/animo.gif",
                mediaTitle = "Ánimo",
                createdAt = 1_765_800_006_000L
            )
        )
        // High-volume chat history stress: +250 text messages to confirm memory-safe streaming
        for (i in 1..250) {
            messages += ChatMessage(
                messageId = "m_bulk_$i",
                familyId = family.familyId,
                senderId = if (i % 2 == 0) "owner-1" else "member-ana",
                senderName = if (i % 2 == 0) "Carlos" else "Ana",
                type = ChatMessageType.TEXT.name,
                text = "Mensaje histórico número $i de seguimiento médico familiar.",
                createdAt = 1_765_800_100_000L + i * 1000L
            )
        }

        val fakeOpener = ChatMediaStreamOpener { url, _, _ ->
            when {
                url.endsWith("404.png") -> ResolvedMediaStream(sourceKind = "remote", errorReason = "HTTP 404 Not Found")
                url.endsWith(".jpg") -> ResolvedMediaStream(ByteArrayInputStream("JPEG_DATA".toByteArray()), "jpg", "remote")
                url.endsWith(".mp4") -> ResolvedMediaStream(ByteArrayInputStream("MP4_DATA".toByteArray()), "mp4", "remote")
                url.endsWith(".mp3") -> ResolvedMediaStream(ByteArrayInputStream("MP3_DATA".toByteArray()), "mp3", "remote")
                url.endsWith(".pdf") -> ResolvedMediaStream(ByteArrayInputStream("%PDF-1.4".toByteArray()), "pdf", "remote")
                url.endsWith(".gif") -> ResolvedMediaStream(ByteArrayInputStream("GIF89a".toByteArray()), "gif", "remote")
                else -> ResolvedMediaStream(errorReason = "Desconocido")
            }
        }

        val zipBytesOut = ByteArrayOutputStream()
        val (okCount, failCount) = ChatExportEngine.exportZipToStream(
            outputStream = zipBytesOut,
            family = family,
            config = cfg,
            messages = messages,
            members = members,
            memberProfiles = emptyMap(),
            exportedByName = "Carlos",
            exportedByUid = "owner-1",
            mediaOpener = fakeOpener,
            zoneId = ZoneId.of("UTC")
        )

        assertEquals(5, okCount)
        assertEquals(1, failCount)

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytesOut.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("mensajes/historial_chat.txt"))
        assertTrue(entries.containsKey("mensajes/historial_chat.json"))
        assertTrue(entries.containsKey("indice_multimedia.json"))
        assertTrue(entries.containsKey("INDICE_MULTIMEDIA.txt"))
        assertTrue(entries.keys.any { it.startsWith("multimedia/imagenes/") && it.endsWith(".jpg") })
        assertTrue(entries.keys.any { it.startsWith("multimedia/videos/") && it.endsWith(".mp4") })
        assertTrue(entries.keys.any { it.startsWith("multimedia/audios/") && it.endsWith(".mp3") })
        assertTrue(entries.keys.any { it.startsWith("multimedia/documentos/") && it.endsWith(".pdf") })
        assertTrue(entries.keys.any { it.startsWith("multimedia/stickers_gif/") && it.endsWith(".gif") })

        val indexJson = entries.getValue("indice_multimedia.json").toString(Charsets.UTF_8)
        assertTrue(indexJson.contains(""""exportedCount": 5"""))
        assertTrue(indexJson.contains(""""unavailableCount": 1"""))
        assertTrue(indexJson.contains(""""messageId": "m_missing""""))
        assertTrue(indexJson.contains(""""status": "NO_DISPONIBLE""""))
        assertTrue(indexJson.contains("HTTP 404 Not Found"))

        val historyJson = entries.getValue("mensajes/historial_chat.json").toString(Charsets.UTF_8)
        assertTrue(historyJson.contains(""""totalMessages": 256"""))
    }
}
