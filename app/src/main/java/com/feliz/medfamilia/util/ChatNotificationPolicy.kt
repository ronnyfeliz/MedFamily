package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs

enum class ChatAlertMode {
    NONE,
    IN_CHAT_SOUND_ONLY,
    OUTSIDE_CHAT_NOTIFICATION
}

/**
 * Reglas puras (testeables en JVM) para decidir cuándo sonar o mostrar notificación
 * emergente de un mensaje del chat familiar sin duplicados ni falsas alertas.
 */
object ChatNotificationPolicy {

    const val MAX_PREVIEW_LENGTH = 240
    const val MAX_RECENT_LINES_PER_CHAT = 10

    fun resolveAlertMode(
        message: ChatMessage,
        familyId: String,
        currentUid: String,
        isInitialHistoryLoad: Boolean,
        alreadyNotifiedIds: Set<String>,
        userPrefs: ChatUserPrefs,
        notificationsEnabled: Boolean,
        familyNotificationsEnabled: Boolean,
        isAppForeground: Boolean,
        activeOpenFamilyId: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): ChatAlertMode {
        if (isInitialHistoryLoad) return ChatAlertMode.NONE
        if (familyId.isBlank() || currentUid.isBlank()) return ChatAlertMode.NONE
        if (message.messageId.isBlank() || message.messageId in alreadyNotifiedIds) return ChatAlertMode.NONE
        if (message.isLocalPending || message.deletedForAll) return ChatAlertMode.NONE
        if (ChatPolicies.isSystemEvent(message)) return ChatAlertMode.NONE
        if (message.senderId.isBlank() || message.senderId == currentUid) return ChatAlertMode.NONE
        if (ChatPolicies.isMessageExpired(message, nowMillis)) return ChatAlertMode.NONE
        if (ChatPolicies.isMuted(userPrefs, nowMillis)) return ChatAlertMode.NONE

        val inThisChatNow = isAppForeground && activeOpenFamilyId == familyId
        if (inThisChatNow) {
            return ChatAlertMode.IN_CHAT_SOUND_ONLY
        }
        if (!notificationsEnabled || !familyNotificationsEnabled) {
            return ChatAlertMode.NONE
        }
        return ChatAlertMode.OUTSIDE_CHAT_NOTIFICATION
    }

    /**
     * Evalúa si es seguro reproducir audio manual dentro del chat respetando ajustes
     * de la app, modo silencio/vibración y No molestar (DND).
     */
    fun canPlayManualSound(
        soundSettingAllowed: Boolean,
        isRingerNormal: Boolean,
        isDndAllAllowed: Boolean
    ): Boolean = soundSettingAllowed && isRingerNormal && isDndAllAllowed

    fun formatMessagePreview(message: ChatMessage): String {
        val text = message.text.trim()
        val preview = when {
            text.isNotBlank() -> text
            else -> ChatPolicies.formatTypePreview(message.type, message.mediaTitle)
                .ifBlank {
                    if (message.type == ChatMessageType.TEXT.name) "Mensaje nuevo" else "Archivo compartido"
                }
        }
        return if (preview.length > MAX_PREVIEW_LENGTH) {
            preview.take(MAX_PREVIEW_LENGTH - 1).trimEnd() + "…"
        } else {
            preview
        }
    }

    fun buildSafeLockScreenTitle(): String = "MedFamily"

    fun buildSafeLockScreenBody(messageCount: Int): String =
        if (messageCount <= 1) "Nuevo mensaje familiar" else "$messageCount mensajes familiares nuevos"

    fun formatMessagePreview(context: Context, message: ChatMessage): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val text = message.text.trim()
        val preview = when {
            ChatPolicies.isSystemEvent(message) -> ChatSystemEventPolicy.resolveLocalizedText(ctx, message)
            text.isNotBlank() -> text
            else -> ChatPolicies.formatTypePreview(ctx, message.type, message.mediaTitle)
                .ifBlank {
                    if (message.type == ChatMessageType.TEXT.name) ctx.getString(R.string.notif_chat_preview_new_msg)
                    else ctx.getString(R.string.notif_chat_preview_shared_file)
                }
        }
        return if (preview.length > MAX_PREVIEW_LENGTH) {
            preview.take(MAX_PREVIEW_LENGTH - 1).trimEnd() + "…"
        } else {
            preview
        }
    }

    fun buildSafeLockScreenBody(context: Context, messageCount: Int): String {
        val safe = messageCount.coerceAtLeast(1)
        return AppLocaleManager.localizedContext(context).resources
            .getQuantityString(R.plurals.notif_chat_lockscreen_body, safe, safe)
    }
}
