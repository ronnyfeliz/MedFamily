package com.feliz.medfamilia.util

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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
        // Medición estricta desde la hora programada (nunca desde horaReal).
        return !DoseAutoClosurePolicy.isPast24HoursFromScheduled(
            fecha = fecha,
            horaProgramada = horaProgramada
        )
    }

    fun getCurrentTimeString(): String {
        return LocalTime.now().format(timeFormatter)
    }

    fun parseHourMinuteOrNull(raw: String): LocalTime? {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return null
        return runCatching {
            LocalTime.parse(cleaned, timeFormatter)
        }.getOrElse {
            runCatching { LocalTime.parse(cleaned, DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull()
        }
    }

    fun normalizeHourMinute(raw: String): String? {
        val parsed = parseHourMinuteOrNull(raw) ?: return null
        return parsed.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    fun isWithinWindow(horaReal: String, ventanaInicio: String, ventanaFin: String): Boolean {
        return try {
            val real = parseHourMinuteOrNull(horaReal) ?: return false
            val inicio = parseHourMinuteOrNull(ventanaInicio) ?: return false
            val fin = parseHourMinuteOrNull(ventanaFin) ?: return false
            if (!fin.isBefore(inicio)) {
                !real.isAfter(fin) && !real.isBefore(inicio)
            } else {
                !real.isBefore(inicio) || !real.isAfter(fin)
            }
        } catch (e: Exception) {
            false
        }
    }

    fun isAfterWindow(horaReal: String, ventanaFin: String): Boolean {
        return try {
            val real = parseHourMinuteOrNull(horaReal) ?: return false
            val fin = parseHourMinuteOrNull(ventanaFin) ?: return false
            real.isAfter(fin)
        } catch (e: Exception) {
            false
        }
    }

    fun isAfterWindow(fechaLog: String, horaReal: String, ventanaFin: String, horaProgramada: String): Boolean {
        return isOutsideScheduleWindow(
            fechaLog = fechaLog,
            horaReal = horaReal,
            horaProgramada = horaProgramada,
            ventanaInicio = "",
            ventanaFin = ventanaFin,
            todayDate = runCatching { LocalDate.parse(fechaLog.trim(), dateFormatter) }.getOrDefault(LocalDate.now())
        )
    }

    fun isOutsideScheduleWindow(
        fechaLog: String,
        horaReal: String,
        horaProgramada: String,
        ventanaInicio: String = "",
        ventanaFin: String = "",
        todayDate: LocalDate = LocalDate.now()
    ): Boolean {
        return try {
            val real = parseHourMinuteOrNull(horaReal) ?: return false
            val start = parseHourMinuteOrNull(ventanaInicio.ifBlank { horaProgramada })
                ?: parseHourMinuteOrNull(horaProgramada)
                ?: return false
            val end = parseHourMinuteOrNull(ventanaFin.ifBlank { horaProgramada })
                ?: start

            val logDate = runCatching { LocalDate.parse(fechaLog.trim(), dateFormatter) }.getOrNull()
            if (logDate != null && logDate != todayDate) {
                return true
            }

            if (!end.isBefore(start)) {
                real.isBefore(start) || real.isAfter(end)
            } else {
                // Ventana nocturna (p. ej. 23:30 - 00:30)
                real.isBefore(start) && real.isAfter(end)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun parseFlexibleIsoDate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val asIso = runCatching { LocalDate.parse(trimmed, dateFormatter) }.getOrNull()
        if (asIso != null) return asIso.format(dateFormatter)
        val slash = runCatching { LocalDate.parse(trimmed, DateTimeFormatter.ofPattern("d/M/yyyy")) }.getOrNull()
        return slash?.format(dateFormatter)
    }

    fun formatDateDisplay(date: String): String {
        val iso = parseFlexibleIsoDate(date) ?: return date
        return try {
            val parsed = LocalDate.parse(iso, dateFormatter)
            AppLocaleManager.formatLongDate(parsed)
        } catch (e: Exception) {
            date
        }
    }

    fun formatShortDateDisplay(date: String, today: LocalDate = LocalDate.now()): String {
        val iso = parseFlexibleIsoDate(date) ?: return date
        return try {
            val parsed = LocalDate.parse(iso, dateFormatter)
            AppLocaleManager.formatShortDate(parsed, today)
        } catch (e: Exception) {
            date
        }
    }

    fun formatTimeForDisplay(
        hora: String,
        use24Hour: Boolean = SettingsManager.is24HourClock()
    ): String {
        return try {
            val time = parseHourMinuteOrNull(hora) ?: return hora
            val hour = time.hour
            val minute = time.minute
            if (use24Hour) {
                String.format(Locale.US, "%02d:%02d", hour, minute)
            } else {
                val amPm = if (hour < 12) "AM" else "PM"
                val displayHour = if (hour % 12 == 0) 12 else hour % 12
                String.format(Locale.US, "%d:%02d %s", displayHour, minute, amPm)
            }
        } catch (e: Exception) {
            hora
        }
    }

    fun isTodayScheduled(diasSemana: List<String>): Boolean {
        val normalized = diasSemana.map { ListOrganizationEngine.normalizeText(it) }
        if (normalized.isEmpty()) return true
        if ("segun_necesidad" in normalized || "puntual" in normalized) return false
        if ("diario" in normalized) return true
        if ("cada_2_dias" in normalized) return true
        val todayName = ListOrganizationEngine.normalizeText(getTodayDayName())
        return normalized.contains(todayName)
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