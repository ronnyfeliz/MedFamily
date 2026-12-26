package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatPollOption
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MessageReadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ChatPoliciesTest {

    private fun testFamily() = Family(
        familyId = "fam-1",
        name = "Familia Feliz",
        createdBy = "admin-uid",
        ownerId = "admin-uid",
        chatOwnerId = "admin-uid",
        chatActive = true
    )

    private val adminMember = FamilyMember(uid = "admin-uid", role = "admin", name = "Ronny")
    private val normalMember = FamilyMember(uid = "member-uid", role = "cuidador", name = "Ana")

    @Test
    fun `solo administradores pueden enviar en modo adminOnly mientras miembros consultan y votan`() {
        val family = testFamily()
        val config = FamilyChatConfig(familyId = "fam-1", adminOnly = true, allowMemberPolls = true)
        val poll = ChatPoll(
            question = "¿Hora de la cita?",
            options = listOf(ChatPollOption("o1", "09:00"), ChatPollOption("o2", "15:00"))
        )
        val msg = ChatMessage(messageId = "m1", familyId = "fam-1", type = ChatMessageType.POLL.name, poll = poll)

        assertTrue(ChatPolicies.canSendMessage(family, adminMember, config, "admin-uid"))
        assertFalse(ChatPolicies.canSendMessage(family, normalMember, config, "member-uid"))
        assertTrue(ChatPolicies.canAccessChat(family, normalMember, "member-uid"))
        assertTrue(ChatPolicies.canVotePoll(family, normalMember, config, poll, msg, "member-uid"))
    }

    @Test
    fun `edicion solo permitida para el autor dentro de 10 minutos`() {
        val t0 = 1_700_000_000_000L
        val msg = ChatMessage(
            messageId = "m1",
            familyId = "fam-1",
            senderId = "member-uid",
            type = ChatMessageType.TEXT.name,
            text = "Hola",
            createdAt = t0
        )

        assertTrue(ChatPolicies.canEditMessage(msg, "member-uid", t0 + 5 * 60 * 1000L))
        assertTrue(ChatPolicies.canEditMessage(msg, "member-uid", t0 + 10 * 60 * 1000L))
        assertFalse(ChatPolicies.canEditMessage(msg, "member-uid", t0 + 10 * 60 * 1000L + 1L))
        assertFalse(ChatPolicies.canEditMessage(msg, "admin-uid", t0 + 60_000L))
    }

    @Test
    fun `eliminar para todos y destacar respetan jerarquia`() {
        val t0 = 1_700_000_000_000L
        val family = testFamily()
        val config = FamilyChatConfig(familyId = "fam-1", allowMemberPin = false)
        val msgOfMember = ChatMessage(messageId = "m1", familyId = "fam-1", senderId = "member-uid", createdAt = t0)
        val msgOfAdmin = ChatMessage(messageId = "m2", familyId = "fam-1", senderId = "admin-uid", createdAt = t0)

        assertTrue(ChatPolicies.canDeleteForEveryone(family, normalMember, msgOfMember, "member-uid", t0 + 60_000L))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, normalMember, msgOfAdmin, "member-uid", t0 + 60_000L))
        assertTrue(ChatPolicies.canDeleteForEveryone(family, adminMember, msgOfMember, "admin-uid", t0 + 60_000L))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, normalMember, msgOfMember, "member-uid", t0 + 10 * 60 * 1000L + 1L))
        assertFalse(ChatPolicies.canDeleteForEveryone(family, adminMember, msgOfMember, "admin-uid", t0 + 10 * 60 * 1000L + 1L))

        assertTrue(ChatPolicies.canPinMessage(family, adminMember, config, msgOfMember, "admin-uid"))
        assertFalse(ChatPolicies.canPinMessage(family, normalMember, config, msgOfMember, "member-uid"))
    }

    @Test
    fun `mensajes temporales calculan expiracion individual o por chat y expiran correctamente`() {
        val now = 1_700_000_000_000L
        val expIndividual = ChatPolicies.computeExpirationTimestamp(60L, ChatPolicies.TTL_7_DAYS, now)
        val expChatDefault = ChatPolicies.computeExpirationTimestamp(0L, ChatPolicies.TTL_24_HOURS, now)
        val expNone = ChatPolicies.computeExpirationTimestamp(0L, ChatPolicies.TTL_OFF, now)

        assertEquals(now + 60_000L, expIndividual)
        assertEquals(now + 86_400_000L, expChatDefault)
        assertNull(expNone)

        val tempMsg = ChatMessage(messageId = "t1", temporary = true, expiresAt = expIndividual)
        assertFalse(ChatPolicies.isMessageExpired(tempMsg, now + 30_000L))
        assertTrue(ChatPolicies.isMessageExpired(tempMsg, now + 60_000L))
    }

    @Test
    fun `menciones individuales y all y busqueda interna funcionan con exactitud`() {
        val members = listOf("u1" to "juanperez", "u2" to "mariag")
        val (ids, allFlag) = ChatPolicies.resolveMentions("Hola @JuanPerez y @all revisen", members, allowAll = true)

        assertEquals(listOf("u1"), ids)
        assertTrue(allFlag)

        val (_, restrictedAll) = ChatPolicies.resolveMentions("Hola @all", members, allowAll = false)
        assertFalse(restrictedAll)

        assertEquals("juan", ChatPolicies.extractActiveMentionQuery("Hola @juan"))
        assertNull(ChatPolicies.extractActiveMentionQuery("correo@gmail.com"))
    }

    @Test
    fun `separadores de fecha y estados de lectura respetan HOY AYER y fechas`() {
        val zone = ZoneId.of("America/Santo_Domingo")
        val today = LocalDate.of(2026, 12, 14)
        val tsToday = LocalDateTime.of(2026, 12, 14, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val tsYest = LocalDateTime.of(2026, 12, 13, 18, 0).atZone(zone).toInstant().toEpochMilli()
        val tsOlder = LocalDateTime.of(2026, 12, 10, 9, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals("HOY", ChatPolicies.formatDateSeparator(tsToday, zone, today))
        assertEquals("AYER", ChatPolicies.formatDateSeparator(tsYest, zone, today))
        assertEquals("10 DE DICIEMBRE DE 2026", ChatPolicies.formatDateSeparator(tsOlder, zone, today))

        val timeline = ChatPolicies.buildTimelineWithSeparators(
            listOf(
                ChatMessage(messageId = "1", createdAt = tsOlder),
                ChatMessage(messageId = "2", createdAt = tsToday),
                ChatMessage(messageId = "3", createdAt = tsToday + 1000L)
            ),
            zone,
            today
        )
        assertEquals(5, timeline.size) // 2 separators + 3 messages

        val sent = ChatMessage(senderId = "u1")
        val delivered = sent.copy(deliveredTo = mapOf("u2" to 1L))
        val read = delivered.copy(readBy = mapOf("u2" to 2L))
        assertEquals(MessageReadStatus.SENT, ChatPolicies.computeReadStatus(sent, "u1"))
        assertEquals(MessageReadStatus.DELIVERED, ChatPolicies.computeReadStatus(delivered, "u1"))
        assertEquals(MessageReadStatus.READ, ChatPolicies.computeReadStatus(read, "u1"))
    }

    @Test
    fun `validador de enlaces bloquea javascript http y hosts locales y permite https seguro`() {
        assertTrue(ChatUrlValidator.validateMediaUrl("https://upload.wikimedia.org/wikipedia/commons/a/a9/Example.jpg").isSuccess)
        assertTrue(ChatUrlValidator.validateMediaUrl("preset://ic_logo").isSuccess)
        assertTrue(ChatUrlValidator.validateMediaUrl("http://example.com/a.jpg").isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("javascript:alert(1)").isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://127.0.0.1/img.png").isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://192.168.1.5/img.png").isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://example.com/malicioso.exe").isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("https://example.com/anim.gif", allowGif = false).isFailure)
    }

    @Test
    fun `silencio de chat es individual por usuario y no afecta a otros`() {
        val now = Instant.now().toEpochMilli()
        val mutedIndef = ChatUserPrefs(uid = "u1", mutedIndefinite = true)
        val muted1h = ChatUserPrefs(uid = "u2", mutedUntilMillis = now + 3_600_000L)
        val activeUser = ChatUserPrefs(uid = "u3", mutedUntilMillis = 0L)

        assertTrue(ChatPolicies.isMuted(mutedIndef, now))
        assertTrue(ChatPolicies.isMuted(muted1h, now))
        assertFalse(ChatPolicies.isMuted(activeUser, now))
    }

    @Test
    fun `multiples familias mantienen conversaciones y permisos independientes`() {
        val famA = Family(familyId = "fam-a", name = "Familia Paterna", createdBy = "u1", ownerId = "u1", chatActive = true)
        val famB = Family(familyId = "fam-b", name = "Familia Materna", createdBy = "other", ownerId = "other", chatActive = true)

        val memberA = FamilyMember(uid = "u1", role = "admin", permissions = FamilyPermissions.primaryAdmin())
        val memberB = FamilyMember(
            uid = "u1",
            role = "readonly",
            permissionProfile = FamilyPermissionProfile.READ_ONLY.name,
            permissions = FamilyPermissions.readOnly()
        )
        val cfgA = FamilyChatConfig(familyId = "fam-a", familyName = famA.name)
        val cfgB = FamilyChatConfig(familyId = "fam-b", familyName = famB.name)

        // En famA puede acceder y enviar; en famB solo accede/lee pero no envia
        assertTrue(ChatPolicies.canAccessChat(famA, memberA, "u1"))
        assertTrue(ChatPolicies.canSendMessage(famA, memberA, cfgA, "u1"))
        assertTrue(ChatPolicies.canAccessChat(famB, memberB, "u1"))
        assertFalse(ChatPolicies.canSendMessage(famB, memberB, cfgB, "u1"))

        val sumA = FamilyChatThreadSummary(family = famA, config = cfgA, lastMessageAt = 1000L, unreadCount = 0)
        val sumB = FamilyChatThreadSummary(family = famB, config = cfgB, lastMessageAt = 5000L, unreadCount = 3)
        val sorted = listOf(sumA, sumB).sortedByDescending { it.lastMessageAt }
        assertEquals(listOf("fam-b", "fam-a"), sorted.map { it.family.familyId })
        assertEquals(3, sorted.first().unreadCount)
    }

    @Test
    fun `mensajes fijados fijos y temporales respetan expiracion permisos y busqueda`() {
        val family = testFamily()
        val now = 1_700_000_000_000L
        val permExp = ChatPolicies.computePinExpiration(ChatPinMode.PERMANENT, 0L, now)
        val tempExp = ChatPolicies.computePinExpiration(ChatPinMode.TEMPORARY, ChatPolicies.PIN_DURATION_24_HOURS, now)

        assertNull(permExp)
        assertEquals(now + 86_400_000L, tempExp)

        val fixedPin = ChatMessage(
            messageId = "p1",
            familyId = "fam-1",
            senderId = "admin-uid",
            senderName = "Ronny",
            text = "Horario importante de fisioterapia",
            pinned = true,
            pinnedByUid = "admin-uid",
            pinnedByName = "Ronny",
            pinnedAt = now,
            pinMode = ChatPinMode.PERMANENT.name
        )
        val tempPin = fixedPin.copy(
            messageId = "p2",
            text = "Confirmar cita de mañana",
            pinMode = ChatPinMode.TEMPORARY.name,
            pinDurationSeconds = ChatPolicies.PIN_DURATION_24_HOURS,
            pinExpiresAt = tempExp
        )

        // Antes de vencer, ambos estan activos
        assertFalse(ChatPolicies.isPinExpired(fixedPin, now + 999_999_999L))
        assertTrue(ChatPolicies.isActivelyPinned(fixedPin, now + 999_999_999L))
        assertFalse(ChatPolicies.isPinExpired(tempPin, now + 10_000L))
        assertTrue(ChatPolicies.isActivelyPinned(tempPin, now + 10_000L))

        // Al cumplirse el plazo exacto, el fijado temporal vence y deja de mostrarse
        assertTrue(ChatPolicies.isPinExpired(tempPin, tempExp!!))
        assertFalse(ChatPolicies.isActivelyPinned(tempPin, tempExp))
        val searchActivePins = ChatPolicies.searchMessages(
            messages = listOf(fixedPin, tempPin),
            onlyPinned = true,
            nowMillis = tempExp
        )
        assertEquals(listOf("p1"), searchActivePins.map { it.messageId })

        // Permisos: usuario suspendido no puede fijar aun si allowMemberPin=true
        val cfgOpen = FamilyChatConfig(familyId = "fam-1", allowMemberPin = true)
        assertTrue(ChatPolicies.canPinMessage(family, normalMember, cfgOpen, fixedPin, "member-uid"))
        val suspended = normalMember.copy(permissionsSuspended = true)
        assertFalse(ChatPolicies.canPinMessage(family, suspended, cfgOpen, fixedPin, "member-uid"))
    }

    @Test
    fun `solo integrantes autorizados y no suspendidos pueden participar y responder en el chat familiar`() {
        val family = testFamily()
        val cfg = FamilyChatConfig(familyId = "fam-1", adminOnly = false, chatPausedByAdmin = false)
        val readOnlyMember = FamilyMember(
            uid = "ro-uid",
            role = "readonly",
            permissionProfile = FamilyPermissionProfile.READ_ONLY.name,
            permissions = FamilyPermissions.readOnly()
        )
        val grantedChatMember = readOnlyMember.copy(
            uid = "custom-chat-uid",
            role = "cuidador",
            permissionProfile = FamilyPermissionProfile.CUSTOM.name,
            permissions = FamilyPermissions.readOnly().copy(chatParticipate = true)
        )
        val outsider = null

        assertFalse(ChatPolicies.canAccessChat(family, outsider, "stranger-uid"))
        assertFalse(ChatPolicies.canSendMessage(family, outsider, cfg, "stranger-uid"))

        assertTrue(ChatPolicies.canAccessChat(family, readOnlyMember, "ro-uid"))
        assertFalse(ChatPolicies.canSendMessage(family, readOnlyMember, cfg, "ro-uid"))

        assertTrue(ChatPolicies.canAccessChat(family, grantedChatMember, "custom-chat-uid"))
        assertTrue(ChatPolicies.canSendMessage(family, grantedChatMember, cfg, "custom-chat-uid"))
        assertFalse(
            ChatPolicies.canSendMessage(
                family,
                grantedChatMember.copy(permissionsSuspended = true),
                cfg,
                "custom-chat-uid"
            )
        )
    }

    @Test
    fun `cierre horario del chat respeta politicas NO_ONE, ADMINS_ONLY y HISTORY_ONLY`() {
        val family = testFamily()
        val closedMillis = ZonedDateTime.of(2026, 12, 15, 23, 0, 0, 0, ZoneId.of("America/Santo_Domingo"))
            .toInstant().toEpochMilli()
        val openMillis = ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, ZoneId.of("America/Santo_Domingo"))
            .toInstant().toEpochMilli()

        val baseCfg = FamilyChatConfig(
            familyId = "fam-1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(7 * 60, 22 * 60, enabled = true),
            closedWritePolicy = ChatClosedWritePolicy.NO_ONE.name
        )

        // En horario abierto ambos pueden enviar
        assertTrue(ChatPolicies.canSendMessage(family, adminMember, baseCfg, "admin-uid", openMillis))
        assertTrue(ChatPolicies.canSendMessage(family, normalMember, baseCfg, "member-uid", openMillis))

        // En cierre con NO_ONE nadie envia
        assertFalse(ChatPolicies.canSendMessage(family, adminMember, baseCfg, "admin-uid", closedMillis))
        assertFalse(ChatPolicies.canSendMessage(family, normalMember, baseCfg, "member-uid", closedMillis))
        assertFalse(ChatPolicies.canCreatePoll(family, adminMember, baseCfg, "admin-uid", closedMillis))

        // En cierre con HISTORY_ONLY nadie envia
        val historyCfg = baseCfg.copy(closedWritePolicy = ChatClosedWritePolicy.HISTORY_ONLY.name)
        assertFalse(ChatPolicies.canSendMessage(family, adminMember, historyCfg, "admin-uid", closedMillis))
        assertFalse(ChatPolicies.canSendMessage(family, normalMember, historyCfg, "member-uid", closedMillis))

        // En cierre con ADMINS_ONLY solo administradores envian
        val adminsCfg = baseCfg.copy(closedWritePolicy = ChatClosedWritePolicy.ADMINS_ONLY.name)
        assertTrue(ChatPolicies.canSendMessage(family, adminMember, adminsCfg, "admin-uid", closedMillis))
        assertFalse(ChatPolicies.canSendMessage(family, normalMember, adminsCfg, "member-uid", closedMillis))
    }

    @Test
    fun `validacion de archivos adjuntos permite enlaces HTTPS en linea y bloquea Base64, ejecutables o redes privadas`() {
        // Nuevos envios: solo enlaces HTTPS en linea (no Base64 data:*)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://medfamily.example.com/receta.pdf", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://cdn.example.org/examen.xlsx", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://drive.google.com/file/d/abc123/view", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://www.dropbox.com/s/xyz/analisis.pdf?dl=0", isFile = true).isSuccess)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://onedrive.live.com/redir?resid=123", isFile = true).isSuccess)

        // Bloqueado para nuevos envios si es data:* Base64
        assertTrue(ChatUrlValidator.validateAttachmentUrl("data:application/pdf;base64,JVBERi0xLjQ=", isFile = true).isFailure)
        assertTrue(ChatUrlValidator.validateMediaUrl("data:image/jpeg;base64,/9j/4AAQ", allowGif = true).isFailure)

        // Lectura heredada controlada solo al abrir historial existente
        assertTrue(ChatUrlValidator.validateAttachmentUrl("data:application/pdf;base64,JVBERi0xLjQ=", isFile = true, allowLegacyDataUri = true).isSuccess)
        val oversized = "data:application/pdf;base64," + "A".repeat(ChatPolicies.MAX_BASE64_FILE_LENGTH + 5)
        assertTrue(ChatUrlValidator.validateAttachmentUrl(oversized, isFile = true, allowLegacyDataUri = true).isFailure)

        assertTrue(ChatUrlValidator.validateAttachmentUrl("http://insecure.example.com/receta.pdf", isFile = true).isFailure)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://192.168.1.50/receta.pdf", isFile = true).isFailure)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("https://evil.example.com/app.apk", isFile = true).isFailure)
        assertTrue(ChatUrlValidator.validateAttachmentUrl("data:application/octet-stream;base64,AAAA", isFile = true, allowLegacyDataUri = true).isFailure)
    }

    @Test
    fun `contador global de chat suma no leidos excluyendo conversaciones silenciadas`() {
        val famA = FamilyChatThreadSummary(
            family = Family(familyId = "f1", name = "A"),
            userPrefs = ChatUserPrefs(uid = "u1", familyId = "f1", mutedIndefinite = false),
            unreadCount = 4
        )
        val famB = FamilyChatThreadSummary(
            family = Family(familyId = "f2", name = "B"),
            userPrefs = ChatUserPrefs(uid = "u1", familyId = "f2", mutedIndefinite = true),
            unreadCount = 7
        )
        val famC = FamilyChatThreadSummary(
            family = Family(familyId = "f3", name = "C"),
            userPrefs = ChatUserPrefs(uid = "u1", familyId = "f3", mutedUntilMillis = 0L),
            unreadCount = 2
        )

        ChatBadgeStore.updateFromSummaries(listOf(famA, famB, famC))
        assertEquals(6, ChatBadgeStore.unreadChatCount.value)
        ChatBadgeStore.clear()
        assertEquals(0, ChatBadgeStore.unreadChatCount.value)
    }

    @Test
    fun `isChatScrollAtBottom muestra boton al subir historial y oculta al estar abajo`() {
        assertTrue(ChatPolicies.isChatScrollAtBottom(0, null, null, 0, canScrollForward = false))
        assertTrue(ChatPolicies.isChatScrollAtBottom(25, 24, 980, 1000, canScrollForward = false))
        assertTrue(ChatPolicies.isChatScrollAtBottom(25, 24, 1090, 1000, canScrollForward = true))
        // Al subir por encima del margen inferior o mensajes anteriores debe retornar false
        assertFalse(ChatPolicies.isChatScrollAtBottom(25, 24, 1300, 1000, canScrollForward = true))
        assertFalse(ChatPolicies.isChatScrollAtBottom(25, 18, 950, 1000, canScrollForward = true))
    }

    @Test
    fun `countUnreadIncomingSince excludes own, paginated history, edits, reactions, system, deleted, and pending`() {
        val baseline = 1_000L
        val messages = listOf(
            // Historial paginado más antiguo -> NO cuenta
            ChatMessage(messageId = "old1", senderId = "other", createdAt = 500L),
            // Mensaje editado o con reacción cuyo createdAt <= baseline -> NO cuenta
            ChatMessage(messageId = "edited", senderId = "other", createdAt = 1_000L, edited = true, reactions = mapOf("👍" to listOf("u2"))),
            // Mensaje propio nuevo -> NO cuenta
            ChatMessage(messageId = "mine", senderId = "me", createdAt = 1_200L),
            // Evento del sistema nuevo -> NO cuenta
            ChatMessage(messageId = "sys", senderId = "other", type = ChatMessageType.SYSTEM.name, createdAt = 1_300L),
            // Borrado para todos -> NO cuenta
            ChatMessage(messageId = "del", senderId = "other", deletedForAll = true, createdAt = 1_400L),
            // Pendiente local -> NO cuenta
            ChatMessage(messageId = "pend", senderId = "other", isLocalPending = true, createdAt = 1_500L),
            // Mensajes entrantes reales nuevos -> SÍ cuentan (2)
            ChatMessage(messageId = "new1", senderId = "other", createdAt = 1_600L),
            ChatMessage(messageId = "new2", senderId = "other2", createdAt = 1_700L)
        )
        assertEquals(2, ChatPolicies.countUnreadIncomingSince(messages, baseline, "me"))
        assertEquals(0, ChatPolicies.countUnreadIncomingSince(messages, 0L, "me"))

        assertEquals("", ChatPolicies.formatUnreadBadgeCount(0))
        assertEquals("1", ChatPolicies.formatUnreadBadgeCount(1))
        assertEquals("99", ChatPolicies.formatUnreadBadgeCount(99))
        assertEquals("99+", ChatPolicies.formatUnreadBadgeCount(100))
        assertEquals("99+", ChatPolicies.formatUnreadBadgeCount(250))
    }
}
