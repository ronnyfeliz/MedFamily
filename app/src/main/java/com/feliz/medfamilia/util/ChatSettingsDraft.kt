package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.PresenceVisibilityMode

/**
 * Instantánea inmutable de todas las opciones editables en `ChatAdminSettingsDialog`.
 * Permite editar en memoria sin escribir en Firestore hasta confirmar «Guardar cambios»
 * y detectar exactamente qué campos cambiaron (dirty state).
 */
data class ChatSettingsDraft(
    val readReceiptsEnabled: Boolean,
    val presenceVisibility: PresenceVisibilityMode,
    val awayMinutes: Int,
    val notifyOnChatOpen: Boolean,
    val notifyOnChatClose: Boolean,
    val notifyOnScheduleChange: Boolean,
    val notifyOnExtraordinaryOpen: Boolean,
    val notifyOnExtraordinaryClose: Boolean,
    val allowMemberPin: Boolean,
    val allowMemberUnpin: Boolean,
    val allowMemberEditGroupInfo: Boolean,
    val allowMemberManageParticipants: Boolean,
    val allowMemberChangeGroupPhoto: Boolean,
    val allowMemberManageStarred: Boolean,
    val adminOnly: Boolean,
    val chatPausedByAdmin: Boolean,
    val disappearingDurationSeconds: Long,
    val allowMemberPolls: Boolean,
    val allowMemberAllMention: Boolean
) {
    fun hasUserPrefsChanges(original: ChatSettingsDraft): Boolean =
        readReceiptsEnabled != original.readReceiptsEnabled ||
            notifyOnChatOpen != original.notifyOnChatOpen ||
            notifyOnChatClose != original.notifyOnChatClose ||
            notifyOnScheduleChange != original.notifyOnScheduleChange ||
            notifyOnExtraordinaryOpen != original.notifyOnExtraordinaryOpen ||
            notifyOnExtraordinaryClose != original.notifyOnExtraordinaryClose

    fun hasPresenceChanges(original: ChatSettingsDraft): Boolean =
        presenceVisibility != original.presenceVisibility ||
            awayMinutes.coerceIn(1, 60) != original.awayMinutes.coerceIn(1, 60)

    fun diffAdminConfigUpdates(original: ChatSettingsDraft): Pair<Map<String, Any>, String> {
        val updates = linkedMapOf<String, Any>()
        val notes = mutableListOf<String>()
        fun addBool(key: String, newVal: Boolean, oldVal: Boolean, label: String) {
            if (newVal != oldVal) {
                updates[key] = newVal
                notes += "$label=$newVal"
            }
        }
        addBool("allowMemberPin", allowMemberPin, original.allowMemberPin, "allowMemberPin")
        addBool("allowMemberUnpin", allowMemberUnpin, original.allowMemberUnpin, "allowMemberUnpin")
        addBool("allowMemberEditGroupInfo", allowMemberEditGroupInfo, original.allowMemberEditGroupInfo, "allowMemberEditGroupInfo")
        addBool("allowMemberManageParticipants", allowMemberManageParticipants, original.allowMemberManageParticipants, "allowMemberManageParticipants")
        addBool("allowMemberChangeGroupPhoto", allowMemberChangeGroupPhoto, original.allowMemberChangeGroupPhoto, "allowMemberChangeGroupPhoto")
        addBool("allowMemberManageStarred", allowMemberManageStarred, original.allowMemberManageStarred, "allowMemberManageStarred")
        addBool("adminOnly", adminOnly, original.adminOnly, "Modo solo administradores")
        addBool("chatPausedByAdmin", chatPausedByAdmin, original.chatPausedByAdmin, "Chat pausado")
        if (disappearingDurationSeconds != original.disappearingDurationSeconds) {
            updates["disappearingDurationSeconds"] = disappearingDurationSeconds
            notes += "Duración de mensajes temporales=${ChatPolicies.formatDurationLabel(disappearingDurationSeconds)}"
        }
        addBool("allowMemberPolls", allowMemberPolls, original.allowMemberPolls, "allowMemberPolls")
        addBool("allowMemberAllMention", allowMemberAllMention, original.allowMemberAllMention, "allowMemberAllMention")
        return updates to notes.joinToString(", ")
    }

    fun hasChangesComparedTo(original: ChatSettingsDraft, isAdmin: Boolean): Boolean {
        if (hasUserPrefsChanges(original) || hasPresenceChanges(original)) return true
        return isAdmin && diffAdminConfigUpdates(original).first.isNotEmpty()
    }

    companion object {
        fun fromState(
            config: FamilyChatConfig,
            userPrefs: ChatUserPrefs,
            presenceVisibility: PresenceVisibilityMode,
            awayMinutes: Int
        ): ChatSettingsDraft = ChatSettingsDraft(
            readReceiptsEnabled = userPrefs.readReceiptsEnabled,
            presenceVisibility = presenceVisibility,
            awayMinutes = awayMinutes.coerceIn(1, 60),
            notifyOnChatOpen = userPrefs.notifyOnChatOpen,
            notifyOnChatClose = userPrefs.notifyOnChatClose,
            notifyOnScheduleChange = userPrefs.notifyOnScheduleChange,
            notifyOnExtraordinaryOpen = userPrefs.notifyOnExtraordinaryOpen,
            notifyOnExtraordinaryClose = userPrefs.notifyOnExtraordinaryClose,
            allowMemberPin = config.allowMemberPin,
            allowMemberUnpin = config.allowMemberUnpin,
            allowMemberEditGroupInfo = config.allowMemberEditGroupInfo,
            allowMemberManageParticipants = config.allowMemberManageParticipants,
            allowMemberChangeGroupPhoto = config.allowMemberChangeGroupPhoto,
            allowMemberManageStarred = config.allowMemberManageStarred,
            adminOnly = config.adminOnly,
            chatPausedByAdmin = config.chatPausedByAdmin,
            disappearingDurationSeconds = config.disappearingDurationSeconds,
            allowMemberPolls = config.allowMemberPolls,
            allowMemberAllMention = config.allowMemberAllMention
        )
    }
}

/**
 * Instantánea inmutable del formulario de programación de apertura/cierre de chats.
 */
data class ChatScheduleDraft(
    val autoScheduleEnabled: Boolean,
    val scheduleTimeZone: String,
    val closedWritePolicy: ChatClosedWritePolicy,
    val daySchedules: Map<String, ChatDayScheduleConfig>
) {
    fun isValid(): Boolean {
        val cleanTz = scheduleTimeZone.trim()
        if (cleanTz.isEmpty()) return false
        val tzValid = runCatching { java.time.ZoneId.of(cleanTz) }.isSuccess
        if (!tzValid) return false
        return daySchedules.values.all { it.openMinute in 0..1439 && it.closeMinute in 0..1439 }
    }

    fun hasChangesComparedTo(original: ChatScheduleDraft): Boolean {
        if (autoScheduleEnabled != original.autoScheduleEnabled) return true
        if (scheduleTimeZone.trim() != original.scheduleTimeZone.trim()) return true
        if (closedWritePolicy != original.closedWritePolicy) return true
        val curNorm = ChatScheduleEvaluator.normalizedDaySchedules(daySchedules)
        val origNorm = ChatScheduleEvaluator.normalizedDaySchedules(original.daySchedules)
        return curNorm != origNorm
    }

    companion object {
        fun fromConfig(config: FamilyChatConfig): ChatScheduleDraft = ChatScheduleDraft(
            autoScheduleEnabled = config.autoScheduleEnabled,
            scheduleTimeZone = config.scheduleTimeZone.ifBlank { java.time.ZoneId.systemDefault().id }.trim(),
            closedWritePolicy = ChatScheduleEvaluator.parseClosedWritePolicy(config.closedWritePolicy),
            daySchedules = ChatScheduleEvaluator.normalizedDaySchedules(config.daySchedules)
        )
    }
}

object ChatWallpaperSelection {
    fun keyFor(option: ChatWallpaperOption?): String =
        if (option == null || option.type == ChatWallpaperType.DEFAULT) {
            "DEFAULT"
        } else {
            "${option.type.name}:${option.id.trim()}"
        }
}

object ChatDiscardChangesDefaults {
    const val TITLE = "¿Descartar cambios?"
    const val MESSAGE = "Tienes cambios que todavía no se han guardado. Si continúas, perderás todas las modificaciones realizadas. ¿Estás seguro de que deseas descartarlas?"
    const val CONTINUE_LABEL = "Seguir editando"
    const val DISCARD_LABEL = "Descartar cambios"
}
