package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateTimeUtilsAndFormatTest {

    @Test
    fun `parseFlexibleIsoDate supports ISO and dd-MM-yyyy inputs`() {
        assertEquals("2026-12-15", DateTimeUtils.parseFlexibleIsoDate("2026-12-15"))
        assertEquals("2026-03-05", DateTimeUtils.parseFlexibleIsoDate("5/3/2026"))
        assertEquals("2026-03-05", DateTimeUtils.parseFlexibleIsoDate("05/03/2026"))
        assertNull(DateTimeUtils.parseFlexibleIsoDate(""))
        assertNull(DateTimeUtils.parseFlexibleIsoDate("invalid"))
    }

    @Test
    fun `formatTimeForDisplay respects 12h and 24h formats`() {
        assertEquals("2:30 PM", DateTimeUtils.formatTimeForDisplay("14:30", use24Hour = false))
        assertEquals("14:30", DateTimeUtils.formatTimeForDisplay("14:30", use24Hour = true))
        assertEquals("12:05 AM", DateTimeUtils.formatTimeForDisplay("00:05", use24Hour = false))
        assertEquals("00:05", DateTimeUtils.formatTimeForDisplay("0:05", use24Hour = true))
    }

    @Test
    fun `isOutsideScheduleWindow accurately flags early and late doses while accepting inside window`() {
        val today = LocalDate.of(2026, 12, 15)
        assertFalse(
            DateTimeUtils.isOutsideScheduleWindow(
                fechaLog = "2026-12-15",
                horaReal = "08:30",
                horaProgramada = "08:00",
                ventanaInicio = "08:00",
                ventanaFin = "09:00",
                todayDate = today
            )
        )
        assertTrue(
            DateTimeUtils.isOutsideScheduleWindow(
                fechaLog = "2026-12-15",
                horaReal = "07:45",
                horaProgramada = "08:00",
                ventanaInicio = "08:00",
                ventanaFin = "09:00",
                todayDate = today
            )
        )
        assertTrue(
            DateTimeUtils.isOutsideScheduleWindow(
                fechaLog = "2026-12-15",
                horaReal = "09:10",
                horaProgramada = "08:00",
                ventanaInicio = "08:00",
                ventanaFin = "09:00",
                todayDate = today
            )
        )
    }

    @Test
    fun `SettingsManager time format fallback defaults safely in JVM tests`() {
        assertEquals("12h", SettingsManager.getTimeFormatMode())
        assertFalse(SettingsManager.is24HourClock(null))
    }
}
