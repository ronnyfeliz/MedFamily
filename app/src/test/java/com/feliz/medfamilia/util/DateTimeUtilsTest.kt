package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateTimeUtilsTest {

    @Test
    fun `normalizeHourMinute normaliza horas validas y rechaza entradas invalidas`() {
        assertEquals("08:05", DateTimeUtils.normalizeHourMinute("8:05"))
        assertEquals("21:30", DateTimeUtils.normalizeHourMinute("21:30"))
        assertEquals("00:00", DateTimeUtils.normalizeHourMinute("0:00"))
        assertNull(DateTimeUtils.normalizeHourMinute("25:00"))
        assertNull(DateTimeUtils.normalizeHourMinute("12:65"))
        assertNull(DateTimeUtils.normalizeHourMinute("abc"))
        assertNull(DateTimeUtils.normalizeHourMinute(""))
    }

    @Test
    fun `isOutsideScheduleWindow detecta correctamente tomas dentro y fuera del horario usando la hora real`() {
        val today = LocalDate.parse("2026-12-14")
        val todayIso = today.toString()

        // Ventana 08:00 - 09:00
        assertFalse(DateTimeUtils.isOutsideScheduleWindow(todayIso, "08:00", "08:00", "08:00", "09:00", today))
        assertFalse(DateTimeUtils.isOutsideScheduleWindow(todayIso, "08:35", "08:00", "08:00", "09:00", today))
        assertFalse(DateTimeUtils.isOutsideScheduleWindow(todayIso, "09:00", "08:00", "08:00", "09:00", today))

        // Antes o despues de la ventana
        assertTrue(DateTimeUtils.isOutsideScheduleWindow(todayIso, "07:45", "08:00", "08:00", "09:00", today))
        assertTrue(DateTimeUtils.isOutsideScheduleWindow(todayIso, "09:15", "08:00", "08:00", "09:00", today))

        // Ventana nocturna 23:30 - 00:30
        assertFalse(DateTimeUtils.isOutsideScheduleWindow(todayIso, "23:45", "23:30", "23:30", "00:30", today))
        assertFalse(DateTimeUtils.isOutsideScheduleWindow(todayIso, "00:15", "23:30", "23:30", "00:30", today))
        assertTrue(DateTimeUtils.isOutsideScheduleWindow(todayIso, "22:50", "23:30", "23:30", "00:30", today))
        assertTrue(DateTimeUtils.isOutsideScheduleWindow(todayIso, "01:00", "23:30", "23:30", "00:30", today))

        // Si el usuario modifica la hora real a una dentro de ventana o fecha distinta
        assertTrue(DateTimeUtils.isOutsideScheduleWindow("2026-12-13", "08:30", "08:00", "08:00", "09:00", today))
        assertTrue(DateTimeUtils.isAfterWindow(todayIso, "10:15", "09:00", "08:00"))
        assertFalse(DateTimeUtils.isAfterWindow(todayIso, "08:45", "09:00", "08:00"))
    }
}
