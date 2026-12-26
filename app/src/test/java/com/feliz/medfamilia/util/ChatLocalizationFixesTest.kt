package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class ChatLocalizationFixesTest {

    private val zone = ZoneId.of("America/Santo_Domingo")

    @Test
    fun parseSystemEvent_handlesAutoAndPermissionAndMembershipEvents() {
        val autoOpen = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = ChatSystemEventPolicy.ACTION_AUTO_OPENED,
            text = "El chat se abrió automáticamente"
        )
        val autoCloseLegacy = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "",
            text = "El chat se cerró automáticamente"
        )
        val memberPerms = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_PERMS_CHANGED",
            text = "Ronny Feliz modificó los permisos de Ronny Feliz"
        )
        val suspendedPerms = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_PERMS_CHANGED",
            text = "Ronny Feliz suspendió los permisos de Ana"
        )
        val restoredPerms = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_PERMS_CHANGED",
            text = "Ronny Feliz restableció los permisos de Ana"
        )
        val tempEnabled = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = ChatSystemEventPolicy.ACTION_TEMP_CONFIG_CHANGED,
            text = "El administrador activó los mensajes temporales (24 horas)"
        )
        val pinMsg = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = ChatSystemEventPolicy.ACTION_PIN_MESSAGE,
            text = "Ana fijó un mensaje"
        )
        val roleMsg = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_ROLE_CHANGED",
            text = "Ronny Feliz cambió el rol de Luis a Solo lectura"
        )
        val adminDesignate = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_ROLE_CHANGED",
            text = "Ronny Feliz designó a Luis como Administrador"
        )
        val joinedLegacy = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "MEMBER_JOINED",
            text = "María se unió al grupo"
        )
        val unknown = ChatMessage(
            type = ChatMessageType.SYSTEM.name,
            systemAction = "CUSTOM_UNKNOWN",
            text = "Texto libre de prueba"
        )

        assertEquals(ParsedSystemEvent.AutoOpened, ChatSystemEventPolicy.parseSystemEvent(autoOpen))
        assertEquals(ParsedSystemEvent.AutoClosed, ChatSystemEventPolicy.parseSystemEvent(autoCloseLegacy))
        assertEquals(
            ParsedSystemEvent.MemberPermsUpdated("Ronny Feliz", "Ronny Feliz"),
            ChatSystemEventPolicy.parseSystemEvent(memberPerms)
        )
        assertEquals(
            ParsedSystemEvent.MemberPermsSuspended("Ronny Feliz", "Ana"),
            ChatSystemEventPolicy.parseSystemEvent(suspendedPerms)
        )
        assertEquals(
            ParsedSystemEvent.MemberPermsRestored("Ronny Feliz", "Ana"),
            ChatSystemEventPolicy.parseSystemEvent(restoredPerms)
        )
        assertEquals(
            ParsedSystemEvent.TempEnabled("El administrador", "24 horas"),
            ChatSystemEventPolicy.parseSystemEvent(tempEnabled)
        )
        assertEquals(
            ParsedSystemEvent.PinnedMessage("Ana"),
            ChatSystemEventPolicy.parseSystemEvent(pinMsg)
        )
        assertEquals(
            ParsedSystemEvent.MemberRoleChanged("Ronny Feliz", "Luis", "Solo lectura"),
            ChatSystemEventPolicy.parseSystemEvent(roleMsg)
        )
        assertEquals(
            ParsedSystemEvent.MemberDesignatedAdmin("Ronny Feliz", "Luis"),
            ChatSystemEventPolicy.parseSystemEvent(adminDesignate)
        )
        assertEquals(
            ParsedSystemEvent.MemberJoined("María"),
            ChatSystemEventPolicy.parseSystemEvent(joinedLegacy)
        )
        assertNull(ChatSystemEventPolicy.parseSystemEvent(unknown))
    }

    @Test
    fun parseLegacyPreview_mapsKnownSpanishPreviewsAndLeavesUserTextAlone() {
        assertEquals(ChatPolicies.ParsedChatPreview.SharedImage, ChatPolicies.parseLegacyPreview("Compartió una imagen"))
        assertEquals(ChatPolicies.ParsedChatPreview.SharedVideo, ChatPolicies.parseLegacyPreview("Compartió un video"))
        assertEquals(ChatPolicies.ParsedChatPreview.SentGif, ChatPolicies.parseLegacyPreview("Envió un GIF"))
        assertEquals(ChatPolicies.ParsedChatPreview.SentSticker, ChatPolicies.parseLegacyPreview("Envió un sticker"))
        assertEquals(ChatPolicies.ParsedChatPreview.SentAudio, ChatPolicies.parseLegacyPreview("Envió un audio"))
        assertEquals(
            ChatPolicies.ParsedChatPreview.AttachedFile("Receta.pdf"),
            ChatPolicies.parseLegacyPreview("Adjuntó archivo: Receta.pdf")
        )
        assertEquals(
            ChatPolicies.ParsedChatPreview.AttachedFile("Archivo"),
            ChatPolicies.parseLegacyPreview("Adjuntó: Archivo")
        )
        assertEquals(
            ChatPolicies.ParsedChatPreview.Poll("¿Nos vemos hoy?"),
            ChatPolicies.parseLegacyPreview("Encuesta: ¿Nos vemos hoy?")
        )
        assertNull(ChatPolicies.parseLegacyPreview("Hola familia, ¿cómo están?"))
    }

    @Test
    fun formatMessageTimeAndPinDateTime_respectActiveLocaleAndClockMode() {
        val ts243pm = ZonedDateTime.of(2026, 12, 24, 14, 43, 0, 0, zone).toInstant().toEpochMilli()
        val ts1258am = ZonedDateTime.of(2026, 12, 24, 0, 58, 0, 0, zone).toInstant().toEpochMilli()

        val enPm = ChatPolicies.formatMessageTime(ts243pm, zone, Locale.ENGLISH, use24Hour = false)
        val enAm = ChatPolicies.formatMessageTime(ts1258am, zone, Locale.ENGLISH, use24Hour = false)
        val en24 = ChatPolicies.formatMessageTime(ts243pm, zone, Locale.ENGLISH, use24Hour = true)
        val esPm = ChatPolicies.formatMessageTime(ts243pm, zone, Locale.forLanguageTag("es"), use24Hour = false)

        assertEquals("2:43 PM", enPm)
        assertEquals("12:58 AM", enAm)
        assertEquals("14:43", en24)
        assertFalse(enPm.contains("p. m.", ignoreCase = true))
        assertFalse(enAm.contains("a. m.", ignoreCase = true))
        assertTrue(esPm.contains("p.", ignoreCase = true))

        val pinEn = ChatPolicies.formatPinDateTime(ts243pm, zone, Locale.ENGLISH, use24Hour = false)
        val pin24 = ChatPolicies.formatPinDateTime(ts243pm, zone, Locale.ENGLISH, use24Hour = true)
        assertEquals("24/12/2026 2:43 PM", pinEn)
        assertEquals("24/12/2026 14:43", pin24)
    }

    @Test
    fun scheduleBoundaryAndMinuteFormatting_respectLocaleWithoutSpanishLeak() {
        val today = LocalDate.of(2026, 12, 25)
        val openToday = ZonedDateTime.of(2026, 12, 25, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val closeToday = ZonedDateTime.of(2026, 12, 25, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val openTomorrow = ZonedDateTime.of(2026, 12, 26, 7, 0, 0, 0, zone).toInstant().toEpochMilli()

        val enOpen = ChatScheduleEvaluator.formatBoundaryForLocale(
            epochMillis = openToday,
            today = today,
            zoneId = zone,
            locale = Locale.ENGLISH,
            use24Hour = false,
            todayPattern = "Today, %1\$s",
            tomorrowPattern = "Tomorrow, %1\$s",
            shortDayProvider = { it }
        )
        val enClose = ChatScheduleEvaluator.formatBoundaryForLocale(
            epochMillis = closeToday,
            today = today,
            zoneId = zone,
            locale = Locale.ENGLISH,
            use24Hour = false,
            todayPattern = "Today, %1\$s",
            tomorrowPattern = "Tomorrow, %1\$s",
            shortDayProvider = { it }
        )
        val enTomorrow = ChatScheduleEvaluator.formatBoundaryForLocale(
            epochMillis = openTomorrow,
            today = today,
            zoneId = zone,
            locale = Locale.ENGLISH,
            use24Hour = true,
            todayPattern = "Today, %1\$s",
            tomorrowPattern = "Tomorrow, %1\$s",
            shortDayProvider = { it }
        )

        assertEquals("Today, 07:00 AM", enOpen)
        assertEquals("Today, 10:00 PM", enClose)
        assertEquals("Tomorrow, 07:00", enTomorrow)
        assertFalse(enOpen.contains("Hoy", ignoreCase = true))
        assertFalse(enOpen.contains("a. m.", ignoreCase = true))
        assertEquals("07:00 AM", ChatScheduleEvaluator.formatMinuteOfDayForLocale(7 * 60, Locale.ENGLISH, use24Hour = false))
        assertEquals("22:00", ChatScheduleEvaluator.formatMinuteOfDayForLocale(22 * 60, Locale.ENGLISH, use24Hour = true))
    }
}
