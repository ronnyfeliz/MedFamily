package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatManualOverrideMode
import com.feliz.medfamilia.data.model.FamilyChatConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ChatScheduleEvaluatorTest {

    private val rdZone = ZoneId.of("America/Santo_Domingo")

    private fun atLocal(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        zone: ZoneId = rdZone
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `daily schedule opens and closes at exact boundaries in configured timezone`() {
        val cfg = FamilyChatConfig(
            familyId = "f1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(
                openMinute = 7 * 60,
                closeMinute = 22 * 60,
                enabled = true
            )
        )

        // 2026-12-15 is Tuesday
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 6, 59)).isOpen)
        assertTrue(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 7, 0)).isOpen)
        assertTrue(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 21, 59)).isOpen)
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 22, 0)).isOpen)
    }

    @Test
    fun `per-day customization, disabled days and copy helpers work independently`() {
        var week = ChatScheduleEvaluator.applyScheduleToAllDays(7 * 60, 22 * 60, enabled = true)
        week = week.toMutableMap().apply {
            put("3", ChatDayScheduleConfig(enabled = true, openMinute = 7 * 60, closeMinute = 21 * 60)) // Wednesday
            put("7", ChatDayScheduleConfig(enabled = false, openMinute = 9 * 60, closeMinute = 20 * 60)) // Sunday closed
        }
        week = ChatScheduleEvaluator.copyDayScheduleToDays(week, "3", setOf("4")) // Copy Wed -> Thu

        val cfg = FamilyChatConfig(
            familyId = "f1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            daySchedules = week
        )

        // Wednesday 2026-12-16 at 21:05 -> closed (closes at 21:00)
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 16, 21, 5)).isOpen)
        // Thursday 2026-12-17 copied from Wed -> closed at 21:05 too
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 17, 21, 5)).isOpen)
        // Tuesday 2026-12-15 at 21:05 -> still open until 22:00
        assertTrue(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 21, 5)).isOpen)
        // Sunday 2026-12-20 at 12:00 -> disabled all day
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 20, 12, 0)).isOpen)
    }

    @Test
    fun `overnight schedule handles midnight rollover correctly`() {
        val cfg = FamilyChatConfig(
            familyId = "f1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(20 * 60, 6 * 60, enabled = true)
        )

        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 19, 59)).isOpen)
        assertTrue(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 20, 0)).isOpen)
        assertTrue(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 16, 5, 59)).isOpen)
        assertFalse(ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 16, 6, 0)).isOpen)
    }

    @Test
    fun `manual and extraordinary overrides honor expiration and pause flags`() {
        val closedMoment = atLocal(2026, 12, 15, 23, 0)
        val openExtraCfg = FamilyChatConfig(
            familyId = "f1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(7 * 60, 22 * 60, enabled = true),
            manualOverrideMode = ChatManualOverrideMode.OPEN_EXTRA.name,
            manualOverrideUntilMillis = closedMoment + 60L * 60_000L
        )

        assertTrue(ChatScheduleEvaluator.evaluate(openExtraCfg, closedMoment + 30L * 60_000L).isOpen)
        assertFalse(ChatScheduleEvaluator.evaluate(openExtraCfg, closedMoment + 61L * 60_000L).isOpen)

        val pausedCfg = openExtraCfg.copy(
            manualOverrideMode = ChatManualOverrideMode.NONE.name,
            manualOverrideUntilMillis = null,
            autoSchedulePaused = true
        )
        assertTrue(ChatScheduleEvaluator.evaluate(pausedCfg, closedMoment).isOpen)
    }

    @Test
    fun `next opening and closing instants are calculated accurately and DST offsets adapt`() {
        val nyZone = ZoneId.of("America/New_York")
        // Winter EST (UTC-5 = -300 min) vs Summer EDT (UTC-4 = -240 min)
        assertEquals(-300, ChatScheduleEvaluator.currentOffsetMinutes(nyZone, atLocal(2026, 1, 15, 12, 0, nyZone)))
        assertEquals(-240, ChatScheduleEvaluator.currentOffsetMinutes(nyZone, atLocal(2026, 7, 15, 12, 0, nyZone)))

        val cfg = FamilyChatConfig(
            familyId = "f1",
            autoScheduleEnabled = true,
            scheduleTimeZone = "America/Santo_Domingo",
            closedWritePolicy = ChatClosedWritePolicy.NO_ONE.name,
            daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(7 * 60, 22 * 60, enabled = true)
        )
        val evalAtNight = ChatScheduleEvaluator.evaluate(cfg, atLocal(2026, 12, 15, 23, 0))
        assertFalse(evalAtNight.isOpen)
        assertNotNull(evalAtNight.nextOpenEpochMillis)
        assertEquals(atLocal(2026, 12, 16, 7, 0), evalAtNight.nextOpenEpochMillis)
        assertEquals("CHAT CERRADO", evalAtNight.statusHeadline)
    }
}
