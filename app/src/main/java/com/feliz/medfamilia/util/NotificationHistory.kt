package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object NotificationHistory {

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _unreadCountFlow = MutableStateFlow(0)
    val unreadCountFlow: StateFlow<Int> = _unreadCountFlow.asStateFlow()

    val unreadCount: Int
        get() = _notifications.value.count { !it.leido }

    private fun publish(list: List<AppNotification>) {
        val sorted = NotificationCenterEngine.deduplicateAndSort(list)
        _notifications.value = sorted
        _unreadCountFlow.value = sorted.count { !it.leido }
    }

    fun add(
        mensaje: String,
        userId: String = "",
        familyId: String = "",
        treatmentId: String = "",
        type: String = "generic",
        targetRoute: String = "",
        medicationId: String = "",
        patientId: String = "",
        logId: String = "",
        appointmentId: String = "",
        id: String = UUID.randomUUID().toString()
    ) {
        val now = DateTimeUtils.getCurrentTimeString()
        val today = DateTimeUtils.getTodayString()
        val notification = AppNotification(
            id = id.ifBlank { UUID.randomUUID().toString() },
            userId = userId,
            familyId = familyId,
            treatmentId = treatmentId,
            medicationId = medicationId,
            patientId = patientId,
            logId = logId,
            appointmentId = appointmentId,
            type = type,
            targetRoute = targetRoute,
            mensaje = mensaje,
            fecha = today,
            hora = now,
            leido = false,
            createdAt = System.currentTimeMillis()
        )
        publish(listOf(notification) + _notifications.value)
    }

    fun markAsRead(notificationId: String) {
        publish(_notifications.value.map {
            if (it.id == notificationId) it.copy(leido = true) else it
        })
    }

    fun markAsUnread(notificationId: String) {
        publish(_notifications.value.map {
            if (it.id == notificationId) it.copy(leido = false) else it
        })
    }

    fun remove(notificationId: String) {
        publish(_notifications.value.filter { it.id != notificationId })
    }

    fun markAllAsRead() {
        publish(_notifications.value.map { it.copy(leido = true) })
    }

    fun clear() {
        publish(emptyList())
    }

    fun clearAll() {
        publish(emptyList())
    }

    fun setFromFirestore(list: List<AppNotification>, nowMillis: Long = System.currentTimeMillis()) {
        val remoteIds = list.map { it.id }.toSet()
        // Conserva solo notificaciones locales muy recientes aún en tránsito hacia Firestore
        val freshLocalOnly = _notifications.value.filter {
            it.id !in remoteIds && (nowMillis - it.createdAt) in 0L..20_000L
        }
        publish(list + freshLocalOnly)
    }

    fun mergeRemote(remoteItems: List<AppNotification>) {
        if (remoteItems.isEmpty()) return
        publish(_notifications.value + remoteItems)
    }
}
