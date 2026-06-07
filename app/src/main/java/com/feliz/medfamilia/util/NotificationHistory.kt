package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object NotificationHistory {

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    val unreadCount: Int
        get() = _notifications.value.count { !it.leido }

    fun add(mensaje: String, userId: String = "", familyId: String = "", treatmentId: String = "") {
        val now = DateTimeUtils.getCurrentTimeString()
        val today = DateTimeUtils.getTodayString()
        val notification = AppNotification(
            id = UUID.randomUUID().toString(),
            userId = userId,
            familyId = familyId,
            treatmentId = treatmentId,
            mensaje = mensaje,
            fecha = today,
            hora = now,
            leido = false
        )
        _notifications.value = listOf(notification) + _notifications.value
    }

    fun markAsRead(notificationId: String) {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(leido = true) else it
        }
    }

    fun markAllAsRead() {
        _notifications.value = _notifications.value.map { it.copy(leido = true) }
    }

    fun remove(notificationId: String) {
        _notifications.value = _notifications.value.filter { it.id != notificationId }
    }

    fun clearAll() {
        _notifications.value = emptyList()
    }

    fun setFromFirestore(notifications: List<AppNotification>) {
        val existingIds = _notifications.value.map { it.id }.toSet()
        val newOnes = notifications.filter { it.id !in existingIds }
        if (newOnes.isNotEmpty()) {
            _notifications.value = (_notifications.value + newOnes).sortedByDescending { "${it.fecha} ${it.hora}" }
        }
    }
}
