package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.FamilyChatConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSystemEventPolicyTest {

    private val baseNow = 1_766_430_000_000L

    @Test
    fun adminOnlyChangesEmitExactEventsAndIgnoreNoOps() {
        val base = FamilyChatConfig(adminOnly = false)
        val enable = ChatSystemEventPolicy.buildConfigChangeEvents(base, mapOf("adminOnly" to true), "Ronny Feliz", baseNow)
        assertEquals(1, enable.size)
        assertEquals("Ronny Feliz activó el envío exclusivo para administradores", enable[0].text)

        val noOp = ChatSystemEventPolicy.buildConfigChangeEvents(base.copy(adminOnly = true), mapOf("adminOnly" to true), "Ronny Feliz", baseNow)
        assertTrue(noOp.isEmpty())

        val disable = ChatSystemEventPolicy.buildConfigChangeEvents(base.copy(adminOnly = true), mapOf("adminOnly" to false), "Ronny Feliz", baseNow)
        assertEquals(1, disable.size)
        assertEquals("Ronny Feliz permitió que todos los integrantes envíen mensajes", disable[0].text)
    }

    @Test
    fun temporaryMessagesAndPermissionsIgnoreNoOps() {
        val base = FamilyChatConfig(disappearingDurationSeconds = 0L, allowMemberPin = true)
        val on = ChatSystemEventPolicy.buildConfigChangeEvents(base, mapOf("disappearingDurationSeconds" to 86_400L), "Ronny Feliz", baseNow)
        assertEquals(1, on.size)
        assertTrue(on[0].text.contains("activó los mensajes temporales"))

        val changeDur = ChatSystemEventPolicy.buildConfigChangeEvents(
            base.copy(disappearingDurationSeconds = 86_400L),
            mapOf("disappearingDurationSeconds" to 604_800L),
            "Ronny Feliz",
            baseNow
        )
        assertEquals(1, changeDur.size)
        assertTrue(changeDur[0].text.contains("modificó la duración"))

        val off = ChatSystemEventPolicy.buildConfigChangeEvents(
            base.copy(disappearingDurationSeconds = 604_800L),
            mapOf("disappearingDurationSeconds" to 0L),
            "Ronny Feliz",
            baseNow
        )
        assertEquals(1, off.size)
        assertEquals("Ronny Feliz desactivó los mensajes temporales", off[0].text)

        val permNoOp = ChatSystemEventPolicy.buildConfigChangeEvents(base, mapOf("allowMemberPin" to true), "Ronny Feliz", baseNow)
        assertTrue(permNoOp.isEmpty())
    }

    @Test
    fun scheduleConfigEventsDistinguishEnableDisableHoursAndNoOp() {
        val baseDays = ChatScheduleEvaluator.applyScheduleToAllDays(openMinute = 420, closeMinute = 1320, enabled = true)
        val changedDays = baseDays.toMutableMap().apply {
            this["1"] = ChatDayScheduleConfig(enabled = true, openMinute = 480, closeMinute = 1260)
        }
        val base = FamilyChatConfig(autoScheduleEnabled = false, daySchedules = baseDays)

        val noOp = ChatSystemEventPolicy.buildScheduleConfigEvents(base, base, "Ronny Feliz", baseNow)
        assertTrue(noOp.isEmpty())

        val enabled = ChatSystemEventPolicy.buildScheduleConfigEvents(base, base.copy(autoScheduleEnabled = true), "Ronny Feliz", baseNow)
        assertEquals(listOf("Ronny Feliz activó la programación automática del chat"), enabled.map { it.text })

        val hours = ChatSystemEventPolicy.buildScheduleConfigEvents(
            base.copy(autoScheduleEnabled = true),
            base.copy(autoScheduleEnabled = true, daySchedules = changedDays),
            "Ronny Feliz",
            baseNow
        )
        assertEquals(listOf("Ronny Feliz modificó los horarios de apertura y cierre"), hours.map { it.text })

        val enabledAndHours = ChatSystemEventPolicy.buildScheduleConfigEvents(
            base,
            base.copy(autoScheduleEnabled = true, daySchedules = changedDays),
            "Ronny Feliz",
            baseNow
        )
        assertEquals(2, enabledAndHours.size)
        assertEquals(ChatSystemEventPolicy.ACTION_SCHEDULE_ENABLED, enabledAndHours[0].actionType)
        assertEquals(ChatSystemEventPolicy.ACTION_SCHEDULE_HOURS_CHANGED, enabledAndHours[1].actionType)
        assertEquals(0L, enabledAndHours[0].timestampOffsetMillis)
        assertEquals(1L, enabledAndHours[1].timestampOffsetMillis)

        val disabled = ChatSystemEventPolicy.buildScheduleConfigEvents(base.copy(autoScheduleEnabled = true), base, "Ronny Feliz", baseNow)
        assertEquals(listOf("Ronny Feliz desactivó la programación automática del chat"), disabled.map { it.text })
    }

    @Test
    fun autoTransitionEventsUseDeterministicCrossDeviceKeys() {
        val openEvt = ChatSystemEventPolicy.buildAutoTransitionEvent(true, "AUTO_OPEN_2026-12-22_420")
        assertNotNull(openEvt)
        assertEquals("El chat se abrió automáticamente", openEvt!!.text)
        assertEquals("AUTO_OPEN_2026-12-22_420", openEvt.eventKey)
        assertTrue(ChatSystemEventPolicy.isAutomatedSystemAction(openEvt.actionType))

        val closeEvt = ChatSystemEventPolicy.buildAutoTransitionEvent(false, "AUTO_CLOSE_2026-12-22_1320")
        assertNotNull(closeEvt)
        assertEquals("El chat se cerró automáticamente", closeEvt!!.text)
        assertEquals("AUTO_CLOSE_2026-12-22_1320", closeEvt.eventKey)
        assertTrue(ChatSystemEventPolicy.isAutomatedSystemAction(closeEvt.actionType))

        assertNull(ChatSystemEventPolicy.buildAutoTransitionEvent(true, ""))
        assertFalse(ChatSystemEventPolicy.isAutomatedSystemAction(ChatSystemEventPolicy.ACTION_SCHEDULE_ENABLED))
    }

    @Test
    fun starAndPinNoOpGuardsPreventDuplicateEvents() {
        assertTrue(ChatSystemEventPolicy.isStarNoOp(true, true))
        assertTrue(ChatSystemEventPolicy.isStarNoOp(false, false))
        assertFalse(ChatSystemEventPolicy.isStarNoOp(false, true))

        assertTrue(ChatSystemEventPolicy.isPinNoOp(false, false, "PERMANENT", "PERMANENT", 0L, 0L))
        assertTrue(ChatSystemEventPolicy.isPinNoOp(true, true, "TEMPORARY", "TEMPORARY", 3600L, 3600L))
        assertFalse(ChatSystemEventPolicy.isPinNoOp(true, true, "TEMPORARY", "TEMPORARY", 3600L, 7200L))
        assertFalse(ChatSystemEventPolicy.isPinNoOp(false, true, "PERMANENT", "PERMANENT", 0L, 0L))
    }

    @Test
    fun filtersExcludedSystemEventsAndDeduplicatesRepeatedPins() {
        val normal = ChatMessage(messageId = "m1", type = ChatMessageType.TEXT.name, text = "Hola", createdAt = 100L)
        val joined = ChatMessage(messageId = "sys_j", type = ChatMessageType.SYSTEM.name, systemAction = "MEMBER_JOINED", text = "Ana se unió", createdAt = 110L)
        val left = ChatMessage(messageId = "sys_l", type = ChatMessageType.SYSTEM.name, systemAction = "MEMBER_LEFT", text = "Luis salió", createdAt = 120L)
        val temp = ChatMessage(messageId = "sys_t", type = ChatMessageType.SYSTEM.name, systemAction = "TEMP_CONFIG_CHANGED", text = "Activó temporales", createdAt = 130L)
        val pin1 = ChatMessage(messageId = "sys_pin_abc_1766430000", type = ChatMessageType.SYSTEM.name, systemAction = "PIN_MESSAGE", systemEventKey = "pin_abc_1766430000", text = "Fijó un mensaje", createdAt = 140L)
        val pin2 = ChatMessage(messageId = "sys_pin_abc_1766430500", type = ChatMessageType.SYSTEM.name, systemAction = "PIN_MESSAGE", systemEventKey = "pin_abc_1766430500", text = "Fijó un mensaje", createdAt = 150L)
        val pinMsgA = ChatMessage(messageId = "sys_pin_msg_12345", type = ChatMessageType.SYSTEM.name, systemAction = "PIN_MESSAGE", systemEventKey = "pin_msg_12345", text = "Fijó A", createdAt = 152L)
        val pinMsgB = ChatMessage(messageId = "sys_pin_msg_67890", type = ChatMessageType.SYSTEM.name, systemAction = "PIN_MESSAGE", systemEventKey = "pin_msg_67890", text = "Fijó B", createdAt = 154L)
        val unpin = ChatMessage(messageId = "sys_unpin", type = ChatMessageType.SYSTEM.name, systemAction = "UNPIN_MESSAGE", text = "Desfijó un mensaje", createdAt = 160L)
        val star = ChatMessage(messageId = "sys_star", type = ChatMessageType.SYSTEM.name, systemAction = "STAR_MESSAGE", text = "Destacó un mensaje", createdAt = 170L)
        val unstar = ChatMessage(messageId = "sys_unstar", type = ChatMessageType.SYSTEM.name, systemAction = "UNSTAR_MESSAGE", text = "Quitó de destacados", createdAt = 180L)
        val internal = ChatMessage(messageId = "sys_sync", type = ChatMessageType.SYSTEM.name, systemAction = "INTERNAL_SYNC", text = "Sync", createdAt = 190L)
        val legacyUnstar = ChatMessage(messageId = "sys_leg", type = ChatMessageType.SYSTEM.name, systemAction = "", text = "Ronny Feliz quitó un mensaje de destacados", createdAt = 200L)
        val deletedForAll = ChatMessage(messageId = "sys_delall", type = ChatMessageType.SYSTEM.name, systemAction = "MESSAGE_DELETED_FOR_ALL", text = "Ronny Feliz eliminó un mensaje para todos", createdAt = 210L)

        val visible = ChatSystemEventPolicy.filterVisibleConversationMessages(
            listOf(deletedForAll, legacyUnstar, internal, unstar, star, unpin, pinMsgB, pinMsgA, pin2, pin1, temp, left, joined, normal)
        )
        assertEquals(
            listOf("m1", "sys_j", "sys_l", "sys_t", "sys_pin_abc_1766430000", "sys_pin_msg_12345", "sys_pin_msg_67890"),
            visible.map { it.messageId }
        )
        assertEquals("pin_abc", ChatSystemEventPolicy.pinEventKey("abc"))
    }
}
