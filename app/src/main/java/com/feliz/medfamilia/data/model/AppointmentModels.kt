package com.feliz.medfamilia.data.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class AppointmentStatus(val label: String) {
    SCHEDULED("PROGRAMADA"),
    PENDING("PENDIENTE"),
    COMPLETED("COMPLETADA"),
    CANCELLED("CANCELADA"),
    RESCHEDULED("REPROGRAMADA"),
    NO_SHOW("NO ASISTIÓ")
}

data class AppointmentReminderConfig(
    val enabled: Boolean = true,
    val daysBefore: List<Int> = listOf(10, 5, 3, 1),
    val hoursBefore: List<Int> = listOf(1),
    val minutesBefore: List<Int> = listOf(30),
    val atAppointmentTime: Boolean = true
)

data class MedicalAppointment(
    val appointmentId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val patientId: String = "",
    val patientNameManual: String = "",
    val title: String = "",
    val doctorName: String = "",
    val specialty: String = "",
    val location: String = "",
    val address: String = "",
    val appointmentDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val description: String = "",
    val notes: String = "",
    val price: Double? = null,
    val currency: String = "DOP",
    val phone: String = "",
    val status: AppointmentStatus = AppointmentStatus.SCHEDULED,
    val reminderConfig: AppointmentReminderConfig = AppointmentReminderConfig(),
    val notificationMethod: String = "both",
    val previousDateTime: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun formatAppointmentCountdown(dateIso: String, timeHm: String, now: LocalDateTime = LocalDateTime.now()): String {
    val date = runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull() ?: return ""
    val time = runCatching { LocalTime.parse(timeHm.trim()) }.getOrNull() ?: LocalTime.of(9, 0)
    val target = LocalDateTime.of(date, time)
    val diff = Duration.between(now, target)

    if (diff.isNegative || diff.toMinutes() <= 0) {
        return "Es el momento de tu cita"
    }
    val days = diff.toDays()
    val hours = diff.toHours() % 24
    val minutes = diff.toMinutes() % 60
    return when {
        days >= 2 -> if (hours > 0) "Faltan $days días y $hours horas" else "Faltan $days días"
        days == 1L -> "Mañana a las $timeHm"
        diff.toHours() >= 1 -> "Hoy a las $timeHm"
        else -> "En $minutes minutos"
    }
}
