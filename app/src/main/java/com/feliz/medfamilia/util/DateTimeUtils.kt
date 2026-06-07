package com.feliz.medfamilia.util

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object DateTimeUtils {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm")

    fun getTodayString(): String {
        return LocalDate.now().format(dateFormatter)
    }

    fun getDateDaysAgo(days: Int): String {
        return LocalDate.now().minusDays(days.toLong()).format(dateFormatter)
    }

    fun isWithin24Hours(fecha: String, horaReal: String?, horaProgramada: String): Boolean {
        val time = horaReal ?: horaProgramada
        return try {
            val logDateTime = LocalDateTime.parse("$fecha $time", dateTimeFormatter)
            val now = LocalDateTime.now()
            val diff = Duration.between(logDateTime, now)
            diff.toHours() < 24
        } catch (e: Exception) {
            false
        }
    }

    fun getCurrentTimeString(): String {
        return LocalTime.now().format(timeFormatter)
    }

    fun isWithinWindow(horaReal: String, ventanaInicio: String, ventanaFin: String): Boolean {
        return try {
            val real = LocalTime.parse(horaReal.trim(), timeFormatter)
            val inicio = LocalTime.parse(ventanaInicio.trim(), timeFormatter)
            val fin = LocalTime.parse(ventanaFin.trim(), timeFormatter)
            !real.isAfter(fin) && !real.isBefore(inicio)
        } catch (e: Exception) {
            false
        }
    }

    fun isAfterWindow(horaReal: String, ventanaFin: String): Boolean {
        return try {
            val real = LocalTime.parse(horaReal.trim(), timeFormatter)
            val fin = LocalTime.parse(ventanaFin.trim(), timeFormatter)
            real.isAfter(fin)
        } catch (e: Exception) {
            false
        }
    }

    fun isAfterWindow(fechaLog: String, horaReal: String, ventanaFin: String, horaProgramada: String): Boolean {
        return try {
            val date = LocalDate.parse(fechaLog, dateFormatter)
            val schedTime = LocalTime.parse(horaProgramada.trim(), timeFormatter)
            val finTime = LocalTime.parse(ventanaFin.trim(), timeFormatter)
            val realTime = LocalTime.parse(horaReal.trim(), timeFormatter)

            val schedDateTime = date.atTime(schedTime)
            var finDateTime = date.atTime(finTime)
            if (finTime.isBefore(schedTime)) {
                finDateTime = finDateTime.plusDays(1)
            }

            // Usamos LocalDateTime.now() para comparar con la fecha y hora de finalización de ventana
            val realDateTime = LocalDateTime.now()
            realDateTime.isAfter(finDateTime)
        } catch (e: Exception) {
            false
        }
    }

    fun formatDateDisplay(date: String): String {
        return try {
            val parsed = LocalDate.parse(date, dateFormatter)
            val months = arrayOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
            "${parsed.dayOfMonth} ${months[parsed.monthValue - 1]} ${parsed.year}"
        } catch (e: Exception) {
            date
        }
    }

    fun formatTimeForDisplay(hora: String): String {
        return try {
            val time = LocalTime.parse(hora.trim(), timeFormatter)
            val hour = time.hour
            val minute = time.minute
            val amPm = if (hour < 12) "AM" else "PM"
            val displayHour = if (hour % 12 == 0) 12 else hour % 12
            String.format("%d:%02d %s", displayHour, minute, amPm)
        } catch (e: Exception) {
            hora
        }
    }

    fun isTodayScheduled(diasSemana: List<String>): Boolean {
        if (diasSemana.contains("diario")) return true
        val todayName = getTodayDayName()
        return diasSemana.contains(todayName)
    }

    private fun getTodayDayName(): String {
        return when (LocalDate.now().dayOfWeek) {
            DayOfWeek.MONDAY -> "lunes"
            DayOfWeek.TUESDAY -> "martes"
            DayOfWeek.WEDNESDAY -> "miércoles"
            DayOfWeek.THURSDAY -> "jueves"
            DayOfWeek.FRIDAY -> "viernes"
            DayOfWeek.SATURDAY -> "sábado"
            DayOfWeek.SUNDAY -> "domingo"
        }
    }
}