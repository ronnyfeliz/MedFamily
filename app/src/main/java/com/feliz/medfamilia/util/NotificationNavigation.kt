package com.feliz.medfamilia.util

import android.content.Intent
import android.net.Uri
import com.feliz.medfamilia.data.model.AppNotification

object NotificationNavigation {
    const val EXTRA_NOTIFICATION_ID = "nav_notification_id"
    const val EXTRA_TARGET_ROUTE = "nav_target_route"
    const val EXTRA_NOTIFICATION_TYPE = "nav_notification_type"
    const val EXTRA_TREATMENT_ID = "nav_treatment_id"
    const val EXTRA_MEDICATION_ID = "nav_medication_id"
    const val EXTRA_PATIENT_ID = "nav_patient_id"
    const val EXTRA_LOG_ID = "nav_log_id"
    const val EXTRA_APPOINTMENT_ID = "nav_appointment_id"
    const val EXTRA_THERAPY_ID = "nav_therapy_id"
    const val EXTRA_SESSION_ID = "nav_session_id"
    const val EXTRA_FAMILY_ID = "nav_family_id"

    fun buildDeepLinkUri(notification: AppNotification): Uri {
        val route = resolveRoute(notification).ifBlank { "notifications" }
        return Uri.Builder()
            .scheme("medfamily")
            .authority("notification")
            .appendPath("open")
            .appendQueryParameter("route", route)
            .appendQueryParameter("notificationId", notification.id)
            .appendQueryParameter("type", notification.type)
            .appendQueryParameter("treatmentId", notification.treatmentId)
            .appendQueryParameter("medicationId", notification.medicationId)
            .appendQueryParameter("patientId", notification.patientId)
            .appendQueryParameter("logId", notification.logId)
            .appendQueryParameter("appointmentId", notification.appointmentId)
            .appendQueryParameter("therapyId", notification.therapyId)
            .appendQueryParameter("sessionId", notification.sessionId)
            .appendQueryParameter("familyId", notification.familyId)
            .build()
    }

    fun putExtras(intent: Intent, notification: AppNotification): Intent {
        val route = resolveRoute(notification)
        intent.putExtra(EXTRA_NOTIFICATION_ID, notification.id)
        intent.putExtra(EXTRA_TARGET_ROUTE, route)
        intent.putExtra(EXTRA_NOTIFICATION_TYPE, notification.type)
        intent.putExtra(EXTRA_TREATMENT_ID, notification.treatmentId)
        intent.putExtra(EXTRA_MEDICATION_ID, notification.medicationId)
        intent.putExtra(EXTRA_PATIENT_ID, notification.patientId)
        intent.putExtra(EXTRA_LOG_ID, notification.logId)
        intent.putExtra(EXTRA_APPOINTMENT_ID, notification.appointmentId)
        intent.putExtra(EXTRA_THERAPY_ID, notification.therapyId)
        intent.putExtra(EXTRA_SESSION_ID, notification.sessionId)
        intent.putExtra(EXTRA_FAMILY_ID, notification.familyId)
        intent.data = buildDeepLinkUri(notification)
        intent.action = Intent.ACTION_VIEW
        return intent
    }

    fun fromIntent(intent: Intent?): NotificationDestination? {
        if (intent == null) return null
        val data = intent.data
        val route = intent.getStringExtra(EXTRA_TARGET_ROUTE)
            ?: data?.getQueryParameter("route")
            ?: ""
        val notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID)
            ?: data?.getQueryParameter("notificationId")
            ?: ""
        val type = intent.getStringExtra(EXTRA_NOTIFICATION_TYPE)
            ?: data?.getQueryParameter("type")
            ?: ""
        val treatmentId = intent.getStringExtra(EXTRA_TREATMENT_ID)
            ?: data?.getQueryParameter("treatmentId")
            ?: ""
        val medicationId = intent.getStringExtra(EXTRA_MEDICATION_ID)
            ?: data?.getQueryParameter("medicationId")
            ?: ""
        val patientId = intent.getStringExtra(EXTRA_PATIENT_ID)
            ?: data?.getQueryParameter("patientId")
            ?: ""
        val logId = intent.getStringExtra(EXTRA_LOG_ID)
            ?: data?.getQueryParameter("logId")
            ?: ""
        val appointmentId = intent.getStringExtra(EXTRA_APPOINTMENT_ID)
            ?: data?.getQueryParameter("appointmentId")
            ?: ""
        val therapyId = intent.getStringExtra(EXTRA_THERAPY_ID)
            ?: data?.getQueryParameter("therapyId")
            ?: ""
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
            ?: data?.getQueryParameter("sessionId")
            ?: ""
        val familyId = intent.getStringExtra(EXTRA_FAMILY_ID)
            ?: data?.getQueryParameter("familyId")
            ?: ""

        val hasSignal = listOf(route, notificationId, type, treatmentId, medicationId, patientId, logId, appointmentId, therapyId).any { it.isNotBlank() }
        if (!hasSignal) return null
        return NotificationDestination(
            notificationId = notificationId,
            route = route,
            type = type,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = patientId,
            logId = logId,
            appointmentId = appointmentId,
            therapyId = therapyId,
            sessionId = sessionId,
            familyId = familyId
        )
    }

    fun resolveRoute(n: AppNotification): String {
        if (n.targetRoute.isNotBlank()) return n.targetRoute
        return when (n.type) {
            "medication_reminder", "dose_pending", "dose_missed", "dose_taken", "dose_reversal" -> when {
                n.treatmentId.isNotBlank() -> "treatment_home/${n.treatmentId}"
                else -> "home"
            }
            "treatment", "treatment_update" -> when {
                n.treatmentId.isNotBlank() -> "treatment_detail/${n.treatmentId}"
                else -> "treatments"
            }
            "therapy_reminder", "therapy_session", "therapy_not_completed",
            "therapy_rescheduled", "therapy_schedule_change", "therapy_finished",
            "therapy_reversion", "therapy_payment_pending", "therapy_payment_registered" -> when {
                n.therapyId.isNotBlank() -> "therapy_detail/${n.therapyId}"
                else -> "therapies"
            }
            "appointment" -> "appointments"
            "family" -> "family"
            "chat_message", "chat_mention" -> when {
                n.familyId.isNotBlank() && n.logId.isNotBlank() -> "family_chat/${n.familyId}/${n.logId}"
                n.familyId.isNotBlank() -> "family_chat/${n.familyId}"
                else -> "family_chat"
            }
            "chat_open", "chat_close", "chat_schedule_change",
            "chat_extraordinary_open", "chat_extraordinary_close" -> when {
                n.familyId.isNotBlank() -> "family_chat/${n.familyId}"
                else -> "family_chat"
            }
            "stock" -> "stock"
            "shopping" -> "shopping_list"
            "report" -> "reports"
            "medical_history" -> "medical_history"
            else -> when {
                n.therapyId.isNotBlank() -> "therapy_detail/${n.therapyId}"
                n.treatmentId.isNotBlank() -> "treatment_home/${n.treatmentId}"
                n.appointmentId.isNotBlank() -> "appointments"
                else -> "notifications"
            }
        }
    }
}

data class NotificationDestination(
    val notificationId: String = "",
    val route: String = "",
    val type: String = "",
    val treatmentId: String = "",
    val medicationId: String = "",
    val patientId: String = "",
    val logId: String = "",
    val appointmentId: String = "",
    val therapyId: String = "",
    val sessionId: String = "",
    val familyId: String = ""
)
