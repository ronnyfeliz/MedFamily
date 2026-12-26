package com.feliz.medfamilia.data.model

data class AppNotification(
    val id: String = "",
    val userId: String = "",
    val familyId: String = "",
    val treatmentId: String = "",
    val medicationId: String = "",
    val patientId: String = "",
    val logId: String = "",
    val appointmentId: String = "",
    val therapyId: String = "",
    val sessionId: String = "",
    val type: String = "",            // e.g. medication_reminder, dose_pending, treatment, appointment, therapy_session, therapy_payment, family, stock, report, generic
    val targetRoute: String = "",     // explicit nav route when available
    val mensaje: String = "",
    val fecha: String = "",
    val hora: String = "",
    val leido: Boolean = false,
    val createdAt: Long = 0L
)
