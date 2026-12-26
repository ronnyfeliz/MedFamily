package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AppNotification
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationCenterEngineTest {

    private val sampleList = listOf(
        AppNotification(
            id = "n1",
            type = "dose_pending",
            mensaje = "Toma pendiente: Vitamina B12 a las 12:00 p. m.",
            fecha = "2026-12-15",
            hora = "12:00:00",
            leido = false,
            createdAt = 5000L
        ),
        AppNotification(
            id = "n2",
            type = "chat_mention",
            mensaje = "María te mencionó en Familia Orquídea Feliz",
            fecha = "2026-12-15",
            hora = "11:30:00",
            leido = false,
            createdAt = 4000L
        ),
        AppNotification(
            id = "n3",
            type = "appointment",
            mensaje = "Cita médica con Neurología confirmada",
            fecha = "2026-12-15",
            hora = "09:00:00",
            leido = true,
            createdAt = 3000L
        ),
        AppNotification(
            id = "n4",
            type = "generic",
            mensaje = "Resumen informativo de respaldo sincronizado",
            fecha = "2026-12-14",
            hora = "20:00:00",
            leido = false,
            createdAt = 2000L
        )
    )

    @Test
    fun `calcula contadores exactos y deduplica manteniendo orden cronologico`() {
        val dup = sampleList + sampleList.first().copy(createdAt = 6000L, leido = true)
        val counters = NotificationCenterEngine.computeCounters(dup)

        assertEquals(4, counters.total)
        // n1 actualizado a leido=true y n3 leido=true -> 2 leidas, 2 no leidas
        assertEquals(2, counters.read)
        assertEquals(2, counters.unread)
        // n2 es chat_mention no leido (pendiente), n4 generic informativo no pendiente -> 1 pendiente
        assertEquals(1, counters.pending)
    }

    @Test
    fun `combina filtros de estado categoria y busqueda textual`() {
        val unreadMeds = NotificationCenterEngine.filterNotifications(
            notifications = sampleList,
            statusFilter = NotificationStatusFilter.UNREAD,
            categoryFilter = NotificationCategory.MEDICATIONS
        )
        assertEquals(listOf("n1"), unreadMeds.map { it.id })

        val chatSearch = NotificationCenterEngine.filterNotifications(
            notifications = sampleList,
            statusFilter = NotificationStatusFilter.ALL,
            categoryFilter = NotificationCategory.CHAT,
            query = "orquídea"
        )
        assertEquals(listOf("n2"), chatSearch.map { it.id })

        val readOnly = NotificationCenterEngine.filterNotifications(
            notifications = sampleList,
            statusFilter = NotificationStatusFilter.READ,
            categoryFilter = NotificationCategory.ALL
        )
        assertEquals(listOf("n3"), readOnly.map { it.id })
    }

    @Test
    fun `notification history alterna lectura y sincroniza flujo de no leidas`() {
        NotificationHistory.clearAll()
        NotificationHistory.setFromFirestore(sampleList, nowMillis = 999_999_999L)
        assertEquals(3, NotificationHistory.unreadCountFlow.value)

        NotificationHistory.markAsRead("n1")
        assertEquals(2, NotificationHistory.unreadCountFlow.value)

        NotificationHistory.markAsUnread("n1")
        assertEquals(3, NotificationHistory.unreadCountFlow.value)

        NotificationHistory.markAllAsRead()
        assertEquals(0, NotificationHistory.unreadCountFlow.value)

        NotificationHistory.clearAll()
        assertEquals(0, NotificationHistory.notifications.value.size)
    }
}
