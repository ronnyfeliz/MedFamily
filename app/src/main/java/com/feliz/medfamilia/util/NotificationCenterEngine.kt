package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import java.util.Locale

enum class NotificationCategory(val label: String) {
    ALL("Todas"),
    MEDICATIONS("Medicamentos"),
    TREATMENTS("Tratamientos"),
    APPOINTMENTS("Citas médicas"),
    THERAPIES("Terapias"),
    FAMILY("Familias"),
    CHAT("Chat familiar"),
    STOCK_SHOPPING("Stock y compras"),
    SYSTEM("Sistema")
}

enum class NotificationStatusFilter(val label: String) {
    ALL("Todas"),
    UNREAD("No leídas"),
    READ("Leídas"),
    PENDING_ACTION("Pendientes")
}

data class NotificationCounters(
    val total: Int = 0,
    val unread: Int = 0,
    val read: Int = 0,
    val pending: Int = 0
)

object NotificationCenterEngine {

    private val medicationTypes = setOf(
        "medication_reminder",
        "dose_pending",
        "dose_missed",
        "dose_taken",
        "dose_reversal"
    )

    private val treatmentTypes = setOf(
        "treatment",
        "treatment_update",
        "treatment_completed"
    )

    private val therapyTypes = setOf(
        "therapy_reminder",
        "therapy_session",
        "therapy_not_completed",
        "therapy_rescheduled",
        "therapy_schedule_change",
        "therapy_finished",
        "therapy_reversion",
        "therapy_payment_pending",
        "therapy_payment_registered"
    )

    private val chatTypes = setOf(
        "chat_message",
        "chat_mention",
        "chat_open",
        "chat_close",
        "chat_schedule_change",
        "chat_extraordinary_open",
        "chat_extraordinary_close"
    )

    private val stockShoppingTypes = setOf("stock", "shopping")

    private val pendingAttentionTypes = setOf(
        "medication_reminder",
        "dose_pending",
        "dose_missed",
        "appointment",
        "therapy_reminder",
        "therapy_session",
        "therapy_payment_pending",
        "family",
        "chat_mention",
        "stock",
        "shopping"
    )

    fun resolveCategory(notification: AppNotification): NotificationCategory {
        val type = notification.type.trim().lowercase(Locale.ROOT)
        return when {
            type in medicationTypes -> NotificationCategory.MEDICATIONS
            type in treatmentTypes -> NotificationCategory.TREATMENTS
            type == "appointment" -> NotificationCategory.APPOINTMENTS
            type in therapyTypes || type.startsWith("therapy_") -> NotificationCategory.THERAPIES
            type == "family" -> NotificationCategory.FAMILY
            type in chatTypes || type.startsWith("chat_") -> NotificationCategory.CHAT
            type in stockShoppingTypes -> NotificationCategory.STOCK_SHOPPING
            notification.appointmentId.isNotBlank() -> NotificationCategory.APPOINTMENTS
            notification.therapyId.isNotBlank() -> NotificationCategory.THERAPIES
            notification.medicationId.isNotBlank() -> NotificationCategory.MEDICATIONS
            notification.treatmentId.isNotBlank() -> NotificationCategory.TREATMENTS
            else -> NotificationCategory.SYSTEM
        }
    }

    fun isPendingAttention(notification: AppNotification): Boolean {
        if (notification.leido) return false
        val type = notification.type.trim().lowercase(Locale.ROOT)
        if (type in pendingAttentionTypes) return true
        val msgLower = notification.mensaje.lowercase(Locale.ROOT)
        return msgLower.contains("pendiente") ||
            msgLower.contains("solicita") ||
            msgLower.contains("próxima") ||
            msgLower.contains("recordatorio") ||
            msgLower.contains("por vencer") ||
            msgLower.contains("agot")
    }

    fun computeCounters(notifications: List<AppNotification>): NotificationCounters {
        val unique = deduplicateAndSort(notifications)
        val total = unique.size
        val unread = unique.count { !it.leido }
        val read = total - unread
        val pending = unique.count { isPendingAttention(it) }
        return NotificationCounters(
            total = total,
            unread = unread,
            read = read,
            pending = pending
        )
    }

    fun deduplicateAndSort(notifications: List<AppNotification>): List<AppNotification> {
        val byKey = LinkedHashMap<String, AppNotification>()
        notifications.forEachIndexed { idx, item ->
            val key = item.id.ifBlank { "_blank_${idx}_${item.createdAt}_${item.mensaje.hashCode()}" }
            val existing = byKey[key]
            if (existing == null || item.createdAt > existing.createdAt) {
                byKey[key] = item
            }
        }
        return byKey.values.sortedWith(
            compareByDescending<AppNotification> { it.createdAt }
                .thenByDescending { "${it.fecha} ${it.hora}" }
        )
    }

    fun filterNotifications(
        notifications: List<AppNotification>,
        statusFilter: NotificationStatusFilter,
        categoryFilter: NotificationCategory,
        query: String = ""
    ): List<AppNotification> {
        val q = query.trim().lowercase(Locale.ROOT)
        return deduplicateAndSort(notifications).filter { item ->
            val matchesStatus = when (statusFilter) {
                NotificationStatusFilter.ALL -> true
                NotificationStatusFilter.UNREAD -> !item.leido
                NotificationStatusFilter.READ -> item.leido
                NotificationStatusFilter.PENDING_ACTION -> isPendingAttention(item)
            }
            val matchesCat = categoryFilter == NotificationCategory.ALL || resolveCategory(item) == categoryFilter
            val matchesQuery = q.isBlank() ||
                item.mensaje.lowercase(Locale.ROOT).contains(q) ||
                item.fecha.lowercase(Locale.ROOT).contains(q) ||
                resolveCategory(item).label.lowercase(Locale.ROOT).contains(q)
            matchesStatus && matchesCat && matchesQuery
        }
    }
}
