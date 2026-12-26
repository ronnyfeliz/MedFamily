package com.feliz.medfamilia.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class ChatBannerType {
    /** Aviso superior de estado abierto/cerrado del chat. */
    STATUS,
    /** Aviso superior compacto de programación/horario automático. */
    SCHEDULE
}

/**
 * Controlador en memoria (alcance de proceso) para la visibilidad diaria por sesión
 * de los avisos superiores del Chat Familiar:
 * - Si el usuario cierra un aviso con «X», permanece oculto durante esa sesión y ese día.
 * - Recomposiciones, sincronizaciones, navegación entre pantallas o paso a segundo plano
 *   no lo hacen reaparecer.
 * - Al iniciar un nuevo día calendario, vuelve a ser elegible.
 * - Al cerrar completamente la app (reinicio de proceso) y volver a abrirla, se reinicia.
 */
object ChatBannerVisibilityTracker {

    private val _dismissedByKey = MutableStateFlow<Map<String, String>>(emptyMap())
    val dismissedByKey: StateFlow<Map<String, String>> = _dismissedByKey.asStateFlow()

    private fun keyOf(familyId: String, type: ChatBannerType): String =
        "${familyId.trim()}|${type.name}"

    fun isVisible(
        familyId: String,
        type: ChatBannerType,
        dismissedSnapshot: Map<String, String> = _dismissedByKey.value,
        todayIso: String = LocalDate.now().toString()
    ): Boolean {
        if (familyId.isBlank()) return false
        return dismissedSnapshot[keyOf(familyId, type)] != todayIso
    }

    fun dismiss(
        familyId: String,
        type: ChatBannerType,
        todayIso: String = LocalDate.now().toString()
    ) {
        if (familyId.isBlank()) return
        val updated = _dismissedByKey.value.toMutableMap()
        updated[keyOf(familyId, type)] = todayIso
        _dismissedByKey.value = updated
    }

    /** Utilidad exclusiva para pruebas unitarias o simulación de reinicio de proceso. */
    internal fun resetForNewSession() {
        _dismissedByKey.value = emptyMap()
    }
}
