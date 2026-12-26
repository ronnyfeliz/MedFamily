package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.FamilyChatConfig

data class ChatSystemEventSpec(
    val actionType: String,
    val text: String,
    val eventKey: String,
    val timestampOffsetMillis: Long = 0L
)

sealed class ParsedSystemEvent {
    data object AutoOpened : ParsedSystemEvent()
    data object AutoClosed : ParsedSystemEvent()
    data class TempEnabled(val actor: String, val duration: String) : ParsedSystemEvent()
    data class TempDisabled(val actor: String) : ParsedSystemEvent()
    data class TempChanged(val actor: String, val duration: String) : ParsedSystemEvent()
    data class AdminOnlyOn(val actor: String) : ParsedSystemEvent()
    data class AdminOnlyOff(val actor: String) : ParsedSystemEvent()
    data class ChatPaused(val actor: String) : ParsedSystemEvent()
    data class ChatResumed(val actor: String) : ParsedSystemEvent()
    data class GroupPhotoUpdated(val actor: String) : ParsedSystemEvent()
    data class GroupInfoUpdated(val actor: String, val groupName: String) : ParsedSystemEvent()
    data class GroupPermsUpdated(val actor: String) : ParsedSystemEvent()
    data class ScheduleEnabled(val actor: String) : ParsedSystemEvent()
    data class ScheduleDisabled(val actor: String) : ParsedSystemEvent()
    data class ScheduleHoursChanged(val actor: String) : ParsedSystemEvent()
    data class SchedulePaused(val actor: String) : ParsedSystemEvent()
    data class ScheduleResumed(val actor: String) : ParsedSystemEvent()
    data class ScheduleUpdated(val actor: String) : ParsedSystemEvent()
    data class PinnedMessage(val actor: String) : ParsedSystemEvent()
    data class MemberAdded(val actor: String, val target: String) : ParsedSystemEvent()
    data class MemberRemoved(val actor: String, val target: String) : ParsedSystemEvent()
    data class MemberLeft(val actor: String) : ParsedSystemEvent()
    data class MemberJoined(val actor: String) : ParsedSystemEvent()
    data class MemberRoleChanged(val actor: String, val target: String, val role: String) : ParsedSystemEvent()
    data class MemberDesignatedAdmin(val actor: String, val target: String) : ParsedSystemEvent()
    data class MemberLevelChanged(val actor: String, val target: String, val level: String) : ParsedSystemEvent()
    data class MemberPermsUpdated(val actor: String, val target: String) : ParsedSystemEvent()
    data class MemberPermsSuspended(val actor: String, val target: String) : ParsedSystemEvent()
    data class MemberPermsRestored(val actor: String, val target: String) : ParsedSystemEvent()
}

/**
 * Reglas puras para decidir cuándo emitir eventos informativos en el historial
 * del Chat Familiar, evitando duplicados y cambios ficticios.
 */
object ChatSystemEventPolicy {

    const val ACTION_AUTO_OPENED = "CHAT_AUTO_OPENED"
    const val ACTION_AUTO_CLOSED = "CHAT_AUTO_CLOSED"
    const val ACTION_SCHEDULE_ENABLED = "CHAT_SCHEDULE_ENABLED"
    const val ACTION_SCHEDULE_DISABLED = "CHAT_SCHEDULE_DISABLED"
    const val ACTION_SCHEDULE_HOURS_CHANGED = "CHAT_SCHEDULE_HOURS_CHANGED"
    const val ACTION_SCHEDULE_UPDATED = "CHAT_SCHEDULE_UPDATED"
    const val ACTION_TEMP_CONFIG_CHANGED = "TEMP_CONFIG_CHANGED"
    const val ACTION_GROUP_CONFIG_CHANGED = "GROUP_CONFIG_CHANGED"
    const val ACTION_GROUP_PERMS_CHANGED = "GROUP_PERMS_CHANGED"
    const val ACTION_GROUP_INFO_CHANGED = "GROUP_INFO_CHANGED"
    const val ACTION_PIN_MESSAGE = "PIN_MESSAGE"
    const val ACTION_UNPIN_MESSAGE = "UNPIN_MESSAGE"
    const val ACTION_STAR_MESSAGE = "STAR_MESSAGE"
    const val ACTION_UNSTAR_MESSAGE = "UNSTAR_MESSAGE"

    val EXCLUDED_SYSTEM_ACTIONS: Set<String> = setOf(
        ACTION_UNPIN_MESSAGE,
        ACTION_STAR_MESSAGE,
        ACTION_UNSTAR_MESSAGE,
        "MESSAGE_DELETED_FOR_ALL"
    )

    val DISPLAYABLE_SYSTEM_ACTIONS: Set<String> = setOf(
        ACTION_TEMP_CONFIG_CHANGED,
        "MEMBER_JOINED",
        "MEMBER_ADDED",
        "MEMBER_LEFT",
        "MEMBER_REMOVED",
        ACTION_PIN_MESSAGE,
        ACTION_SCHEDULE_ENABLED,
        ACTION_SCHEDULE_DISABLED,
        ACTION_SCHEDULE_HOURS_CHANGED,
        ACTION_SCHEDULE_UPDATED,
        ACTION_AUTO_OPENED,
        ACTION_AUTO_CLOSED,
        ACTION_GROUP_CONFIG_CHANGED,
        ACTION_GROUP_PERMS_CHANGED,
        ACTION_GROUP_INFO_CHANGED,
        "MEMBER_ROLE_CHANGED",
        "MEMBER_PERMS_CHANGED"
    )

    private val PIN_EVENT_KEY_WITH_TS = Regex("^pin_(.+)_\\d{10,}$")

    fun pinEventKey(messageId: String): String = "pin_${messageId.trim()}"

    fun extractPinTargetId(eventKey: String): String? {
        val clean = eventKey.trim().removePrefix("sys_")
        if (!clean.startsWith("pin_")) return null
        val match = PIN_EVENT_KEY_WITH_TS.matchEntire(clean)
        val rawTarget = match?.groupValues?.getOrNull(1) ?: clean.removePrefix("pin_")
        return rawTarget.takeIf { it.isNotBlank() }
    }

    fun shouldDisplaySystemEvent(message: ChatMessage): Boolean {
        if (!ChatPolicies.isSystemEvent(message)) return true
        val action = message.systemAction.trim().uppercase()
        if (action in EXCLUDED_SYSTEM_ACTIONS) return false
        if (action.isNotEmpty()) {
            return action in DISPLAYABLE_SYSTEM_ACTIONS
        }
        val lowerText = message.text.trim().lowercase()
        if (lowerText.contains("destacó un mensaje") ||
            lowerText.contains("quitó un mensaje de destacados") ||
            lowerText.contains("desfijó un mensaje")
        ) {
            return false
        }
        return false
    }

    /**
     * Filtra eventos del sistema excluidos y deduplica eventos históricos repetidos
     * de fijación sobre el mismo mensaje conservando únicamente el primero cronológicamente.
     */
    fun filterVisibleConversationMessages(messages: List<ChatMessage>): List<ChatMessage> {
        val ordered = messages.sortedBy { it.createdAt }
        val seenPinnedMessageIds = mutableSetOf<String>()
        return ordered.filter { msg ->
            if (!ChatPolicies.isSystemEvent(msg)) return@filter true
            if (!shouldDisplaySystemEvent(msg)) return@filter false
            if (msg.systemAction.trim().equals(ACTION_PIN_MESSAGE, ignoreCase = true)) {
                val targetKey = extractPinTargetId(msg.systemEventKey.ifBlank { msg.messageId })
                if (targetKey != null && !seenPinnedMessageIds.add(targetKey)) {
                    return@filter false
                }
            }
            true
        }
    }

    private val PERMISSION_KEYS = setOf(
        "allowMemberPin",
        "allowMemberUnpin",
        "allowMemberEditGroupInfo",
        "allowMemberManageParticipants",
        "allowMemberChangeGroupPhoto",
        "allowMemberManageStarred",
        "allowMemberPolls",
        "allowMemberAllMention"
    )

    fun isAutomatedSystemAction(actionType: String): Boolean {
        val clean = actionType.trim().uppercase()
        return clean == ACTION_AUTO_OPENED || clean == ACTION_AUTO_CLOSED
    }

    fun isStarNoOp(currentStarred: Boolean, nextStarred: Boolean): Boolean =
        currentStarred == nextStarred

    fun isPinNoOp(
        currentPinned: Boolean,
        nextPinned: Boolean,
        currentMode: String,
        nextMode: String,
        currentDurationSeconds: Long,
        nextDurationSeconds: Long
    ): Boolean {
        if (!currentPinned && !nextPinned) return true
        if (currentPinned && nextPinned) {
            return currentMode.equals(nextMode, ignoreCase = true) &&
                currentDurationSeconds == nextDurationSeconds
        }
        return false
    }

    fun buildConfigChangeEvents(
        previous: FamilyChatConfig,
        updates: Map<String, Any>,
        actorName: String,
        nowMillis: Long
    ): List<ChatSystemEventSpec> {
        val cleanActor = cleanActorLabel(actorName)
        val bucket = nowMillis / 1000L
        val events = mutableListOf<ChatSystemEventSpec>()
        var offset = 0L

        if (updates.containsKey("disappearingDurationSeconds")) {
            val newSec = (updates["disappearingDurationSeconds"] as? Number)?.toLong() ?: 0L
            val prevSec = previous.disappearingDurationSeconds
            val text = when {
                prevSec <= 0L && newSec > 0L ->
                    "$cleanActor activó los mensajes temporales (${ChatPolicies.formatDurationLabel(newSec)})"
                prevSec > 0L && newSec <= 0L ->
                    "$cleanActor desactivó los mensajes temporales"
                prevSec != newSec ->
                    "$cleanActor modificó la duración de los mensajes temporales a ${ChatPolicies.formatDurationLabel(newSec)}"
                else -> null
            }
            if (text != null) {
                events += ChatSystemEventSpec(
                    actionType = ACTION_TEMP_CONFIG_CHANGED,
                    text = text,
                    eventKey = "cfg_temp_${prevSec}_${newSec}_$bucket",
                    timestampOffsetMillis = offset++
                )
            }
        }

        if (updates.containsKey("adminOnly")) {
            val nextAdminOnly = updates["adminOnly"] as? Boolean
            if (nextAdminOnly != null && nextAdminOnly != previous.adminOnly) {
                val text = if (nextAdminOnly) {
                    "$cleanActor activó el envío exclusivo para administradores"
                } else {
                    "$cleanActor permitió que todos los integrantes envíen mensajes"
                }
                events += ChatSystemEventSpec(
                    actionType = ACTION_GROUP_CONFIG_CHANGED,
                    text = text,
                    eventKey = "cfg_admin_only_${nextAdminOnly}_$bucket",
                    timestampOffsetMillis = offset++
                )
            }
        }

        if (updates.containsKey("chatPausedByAdmin")) {
            val nextPaused = updates["chatPausedByAdmin"] as? Boolean
            if (nextPaused != null && nextPaused != previous.chatPausedByAdmin) {
                val text = if (nextPaused) {
                    "$cleanActor pausó la comunicación del chat"
                } else {
                    "$cleanActor reanudó la comunicación del chat"
                }
                events += ChatSystemEventSpec(
                    actionType = ACTION_GROUP_CONFIG_CHANGED,
                    text = text,
                    eventKey = "cfg_pause_${nextPaused}_$bucket",
                    timestampOffsetMillis = offset++
                )
            }
        }

        if (updates.containsKey("photoUrl")) {
            val nextUrl = (updates["photoUrl"] as? String)?.trim().orEmpty()
            if (nextUrl != previous.photoUrl.trim()) {
                events += ChatSystemEventSpec(
                    actionType = ACTION_GROUP_INFO_CHANGED,
                    text = "$cleanActor actualizó la imagen del grupo",
                    eventKey = "cfg_photo_$bucket",
                    timestampOffsetMillis = offset++
                )
            }
        }

        val anyPermChanged = updates.entries.any { (key, value) ->
            key in PERMISSION_KEYS && value is Boolean && previousPermissionValue(previous, key) != value
        }
        if (anyPermChanged) {
            events += ChatSystemEventSpec(
                actionType = ACTION_GROUP_PERMS_CHANGED,
                text = "$cleanActor modificó los permisos del grupo",
                eventKey = "cfg_perms_$bucket",
                timestampOffsetMillis = offset
            )
        }

        return events
    }

    fun buildScheduleConfigEvents(
        previous: FamilyChatConfig,
        next: FamilyChatConfig,
        actorName: String,
        nowMillis: Long
    ): List<ChatSystemEventSpec> {
        val cleanActor = cleanActorLabel(actorName)
        val bucket = nowMillis / 1000L
        val events = mutableListOf<ChatSystemEventSpec>()
        var offset = 0L

        val enabledChanged = previous.autoScheduleEnabled != next.autoScheduleEnabled
        val prevDays = ChatScheduleEvaluator.normalizedDaySchedules(previous.daySchedules)
        val nextDays = ChatScheduleEvaluator.normalizedDaySchedules(next.daySchedules)
        val daysChanged = prevDays != nextDays
        val pausedChanged = previous.autoSchedulePaused != next.autoSchedulePaused
        val metaChanged = previous.scheduleTimeZone != next.scheduleTimeZone ||
            previous.closedWritePolicy != next.closedWritePolicy

        if (enabledChanged) {
            val (action, text) = if (next.autoScheduleEnabled) {
                ACTION_SCHEDULE_ENABLED to "$cleanActor activó la programación automática del chat"
            } else {
                ACTION_SCHEDULE_DISABLED to "$cleanActor desactivó la programación automática del chat"
            }
            events += ChatSystemEventSpec(
                actionType = action,
                text = text,
                eventKey = "sched_toggle_${next.autoScheduleEnabled}_$bucket",
                timestampOffsetMillis = offset++
            )
        }

        if (daysChanged) {
            events += ChatSystemEventSpec(
                actionType = ACTION_SCHEDULE_HOURS_CHANGED,
                text = "$cleanActor modificó los horarios de apertura y cierre",
                eventKey = "sched_hours_$bucket",
                timestampOffsetMillis = offset++
            )
        }

        if (!enabledChanged && !daysChanged) {
            when {
                pausedChanged -> {
                    val text = if (next.autoSchedulePaused) {
                        "$cleanActor pausó la programación automática del chat"
                    } else {
                        "$cleanActor reanudó la programación automática del chat"
                    }
                    events += ChatSystemEventSpec(
                        actionType = ACTION_SCHEDULE_UPDATED,
                        text = text,
                        eventKey = "sched_pause_${next.autoSchedulePaused}_$bucket",
                        timestampOffsetMillis = offset
                    )
                }
                metaChanged -> {
                    events += ChatSystemEventSpec(
                        actionType = ACTION_SCHEDULE_UPDATED,
                        text = "$cleanActor actualizó la configuración del horario automático del chat",
                        eventKey = "sched_meta_$bucket",
                        timestampOffsetMillis = offset
                    )
                }
            }
        }

        return events
    }

    fun buildAutoTransitionEvent(
        isOpen: Boolean,
        transitionEventKey: String
    ): ChatSystemEventSpec? {
        val cleanKey = transitionEventKey.trim()
        if (cleanKey.isEmpty()) return null
        return if (isOpen) {
            ChatSystemEventSpec(
                actionType = ACTION_AUTO_OPENED,
                text = "El chat se abrió automáticamente",
                eventKey = cleanKey
            )
        } else {
            ChatSystemEventSpec(
                actionType = ACTION_AUTO_CLOSED,
                text = "El chat se cerró automáticamente",
                eventKey = cleanKey
            )
        }
    }

    private fun cleanActorLabel(actorName: String): String {
        val trimmed = actorName.trim()
        return if (UserDisplayNameResolver.isValidDisplayName(trimmed)) trimmed else "El administrador"
    }

    private fun previousPermissionValue(cfg: FamilyChatConfig, key: String): Boolean? = when (key) {
        "allowMemberPin" -> cfg.allowMemberPin
        "allowMemberUnpin" -> cfg.allowMemberUnpin
        "allowMemberEditGroupInfo" -> cfg.allowMemberEditGroupInfo
        "allowMemberManageParticipants" -> cfg.allowMemberManageParticipants
        "allowMemberChangeGroupPhoto" -> cfg.allowMemberChangeGroupPhoto
        "allowMemberManageStarred" -> cfg.allowMemberManageStarred
        "allowMemberPolls" -> cfg.allowMemberPolls
        "allowMemberAllMention" -> cfg.allowMemberAllMention
        else -> null
    }

    private val RX_TEMP_ENABLED = Regex("^(.+)\\s+activó los mensajes temporales\\s+\\((.+)\\)$")
    private val RX_TEMP_DISABLED = Regex("^(.+)\\s+desactivó los mensajes temporales$")
    private val RX_TEMP_CHANGED = Regex("^(.+)\\s+modificó la duración de los mensajes temporales a\\s+(.+)$")
    private val RX_ADMIN_ONLY_ON = Regex("^(.+)\\s+activó el envío exclusivo para administradores$")
    private val RX_ADMIN_ONLY_OFF = Regex("^(.+)\\s+permitió que todos los integrantes envíen mensajes$")
    private val RX_CHAT_PAUSED = Regex("^(.+)\\s+pausó la comunicación del chat$")
    private val RX_CHAT_RESUMED = Regex("^(.+)\\s+reanudó la comunicación del chat$")
    private val RX_GROUP_PHOTO = Regex("^(.+)\\s+actualizó la imagen del grupo$")
    private val RX_GROUP_INFO = Regex("^(.+)\\s+modificó la información del grupo\\s+\\((.+)\\)$")
    private val RX_GROUP_PERMS = Regex("^(.+)\\s+modificó los permisos del grupo$")
    private val RX_SCHED_ENABLED = Regex("^(.+)\\s+activó la programación automática del chat$")
    private val RX_SCHED_DISABLED = Regex("^(.+)\\s+desactivó la programación automática del chat$")
    private val RX_SCHED_HOURS = Regex("^(.+)\\s+modificó los horarios de apertura y cierre$")
    private val RX_SCHED_PAUSED = Regex("^(.+)\\s+pausó la programación automática del chat$")
    private val RX_SCHED_RESUMED = Regex("^(.+)\\s+reanudó la programación automática del chat$")
    private val RX_SCHED_UPDATED = Regex("^(.+)\\s+actualizó la configuración del horario automático del chat$")
    private val RX_PIN_MESSAGE = Regex("^(.+)\\s+fijó un mensaje$")
    private val RX_MEMBER_ADDED = Regex("^(.+)\\s+agregó a\\s+(.+)\\s+a la familia$")
    private val RX_MEMBER_REMOVED = Regex("^(.+)\\s+retiró a\\s+(.+)\\s+de la familia$")
    private val RX_MEMBER_LEFT = Regex("^(.+)\\s+abandonó la familia$")
    private val RX_MEMBER_JOINED = Regex("^(.+)\\s+se unió a la (?:familia|grupo)$")
    private val RX_MEMBER_JOINED_ALT = Regex("^(.+)\\s+se unió al grupo$")
    private val RX_MEMBER_ROLE = Regex("^(.+)\\s+cambió el rol de\\s+(.+)\\s+a\\s+(.+)$")
    private val RX_MEMBER_DESIGNATED_ADMIN = Regex("^(.+)\\s+designó a\\s+(.+)\\s+como Administrador$")
    private val RX_MEMBER_LEVEL = Regex("^(.+)\\s+cambió el nivel de\\s+(.+)\\s+a\\s+(.+)$")
    private val RX_MEMBER_PERMS_UPDATED = Regex("^(.+)\\s+modificó los permisos de\\s+(.+)$")
    private val RX_MEMBER_PERMS_SUSPENDED = Regex("^(.+)\\s+suspendió los permisos de\\s+(.+)$")
    private val RX_MEMBER_PERMS_RESTORED = Regex("^(.+)\\s+restableció los permisos de\\s+(.+)$")

    fun parseSystemEvent(message: ChatMessage): ParsedSystemEvent? {
        val action = message.systemAction.trim().uppercase()
        val text = message.text.trim()
        val actorFallback = message.senderName.trim()

        if (action == ACTION_AUTO_OPENED) return ParsedSystemEvent.AutoOpened
        if (action == ACTION_AUTO_CLOSED) return ParsedSystemEvent.AutoClosed
        if (text.equals("El chat se abrió automáticamente", ignoreCase = true)) return ParsedSystemEvent.AutoOpened
        if (text.equals("El chat se cerró automáticamente", ignoreCase = true)) return ParsedSystemEvent.AutoClosed

        RX_TEMP_ENABLED.matchEntire(text)?.let {
            return ParsedSystemEvent.TempEnabled(it.groupValues[1], it.groupValues[2])
        }
        RX_TEMP_DISABLED.matchEntire(text)?.let {
            return ParsedSystemEvent.TempDisabled(it.groupValues[1])
        }
        RX_TEMP_CHANGED.matchEntire(text)?.let {
            return ParsedSystemEvent.TempChanged(it.groupValues[1], it.groupValues[2])
        }
        RX_ADMIN_ONLY_ON.matchEntire(text)?.let {
            return ParsedSystemEvent.AdminOnlyOn(it.groupValues[1])
        }
        RX_ADMIN_ONLY_OFF.matchEntire(text)?.let {
            return ParsedSystemEvent.AdminOnlyOff(it.groupValues[1])
        }
        RX_CHAT_PAUSED.matchEntire(text)?.let {
            return ParsedSystemEvent.ChatPaused(it.groupValues[1])
        }
        RX_CHAT_RESUMED.matchEntire(text)?.let {
            return ParsedSystemEvent.ChatResumed(it.groupValues[1])
        }
        RX_GROUP_PHOTO.matchEntire(text)?.let {
            return ParsedSystemEvent.GroupPhotoUpdated(it.groupValues[1])
        }
        RX_GROUP_INFO.matchEntire(text)?.let {
            return ParsedSystemEvent.GroupInfoUpdated(it.groupValues[1], it.groupValues[2])
        }
        RX_GROUP_PERMS.matchEntire(text)?.let {
            return ParsedSystemEvent.GroupPermsUpdated(it.groupValues[1])
        }
        RX_SCHED_ENABLED.matchEntire(text)?.let {
            return ParsedSystemEvent.ScheduleEnabled(it.groupValues[1])
        }
        RX_SCHED_DISABLED.matchEntire(text)?.let {
            return ParsedSystemEvent.ScheduleDisabled(it.groupValues[1])
        }
        RX_SCHED_HOURS.matchEntire(text)?.let {
            return ParsedSystemEvent.ScheduleHoursChanged(it.groupValues[1])
        }
        RX_SCHED_PAUSED.matchEntire(text)?.let {
            return ParsedSystemEvent.SchedulePaused(it.groupValues[1])
        }
        RX_SCHED_RESUMED.matchEntire(text)?.let {
            return ParsedSystemEvent.ScheduleResumed(it.groupValues[1])
        }
        RX_SCHED_UPDATED.matchEntire(text)?.let {
            return ParsedSystemEvent.ScheduleUpdated(it.groupValues[1])
        }
        RX_PIN_MESSAGE.matchEntire(text)?.let {
            return ParsedSystemEvent.PinnedMessage(it.groupValues[1])
        }
        RX_MEMBER_ADDED.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberAdded(it.groupValues[1], it.groupValues[2])
        }
        RX_MEMBER_REMOVED.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberRemoved(it.groupValues[1], it.groupValues[2])
        }
        RX_MEMBER_LEFT.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberLeft(it.groupValues[1])
        }
        (RX_MEMBER_JOINED.matchEntire(text) ?: RX_MEMBER_JOINED_ALT.matchEntire(text))?.let {
            return ParsedSystemEvent.MemberJoined(it.groupValues[1])
        }
        RX_MEMBER_ROLE.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberRoleChanged(it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        RX_MEMBER_DESIGNATED_ADMIN.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberDesignatedAdmin(it.groupValues[1], it.groupValues[2])
        }
        RX_MEMBER_LEVEL.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberLevelChanged(it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        RX_MEMBER_PERMS_UPDATED.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberPermsUpdated(it.groupValues[1], it.groupValues[2])
        }
        RX_MEMBER_PERMS_SUSPENDED.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberPermsSuspended(it.groupValues[1], it.groupValues[2])
        }
        RX_MEMBER_PERMS_RESTORED.matchEntire(text)?.let {
            return ParsedSystemEvent.MemberPermsRestored(it.groupValues[1], it.groupValues[2])
        }

        // Fallbacks minimalistas por actionType si el texto guardado difiere
        return when (action) {
            ACTION_PIN_MESSAGE -> ParsedSystemEvent.PinnedMessage(actorFallback)
            ACTION_GROUP_PERMS_CHANGED -> ParsedSystemEvent.GroupPermsUpdated(actorFallback)
            ACTION_SCHEDULE_ENABLED -> ParsedSystemEvent.ScheduleEnabled(actorFallback)
            ACTION_SCHEDULE_DISABLED -> ParsedSystemEvent.ScheduleDisabled(actorFallback)
            ACTION_SCHEDULE_HOURS_CHANGED -> ParsedSystemEvent.ScheduleHoursChanged(actorFallback)
            ACTION_SCHEDULE_UPDATED -> ParsedSystemEvent.ScheduleUpdated(actorFallback)
            "MEMBER_LEFT" -> ParsedSystemEvent.MemberLeft(actorFallback)
            "MEMBER_JOINED" -> ParsedSystemEvent.MemberJoined(actorFallback)
            else -> null
        }
    }

    private fun localizeActorToken(ctx: Context, raw: String): String {
        val trimmed = raw.trim()
        return when (trimmed.lowercase()) {
            "", "el administrador", "administrador", "un administrador", "administrador principal" ->
                ctx.getString(R.string.chat_sys_actor_admin)
            "un integrante", "integrante" ->
                ctx.getString(R.string.chat_sys_actor_member)
            "sistema" ->
                ctx.getString(R.string.chat_sys_actor_system)
            else -> trimmed
        }
    }

    private fun localizeDurationToken(ctx: Context, raw: String): String {
        return when (raw.trim().lowercase()) {
            "24 horas" -> ctx.getString(R.string.chat_pol_dur_24h)
            "7 días", "7 dias" -> ctx.getString(R.string.chat_pol_dur_7d)
            "30 días", "30 dias" -> ctx.getString(R.string.chat_pol_dur_30d)
            "desactivado" -> ctx.getString(R.string.chat_pol_dur_off)
            else -> raw.trim()
        }
    }

    private fun localizeRoleToken(ctx: Context, raw: String): String {
        return when (raw.trim().lowercase()) {
            "administrador principal", "primary_admin" -> ctx.getString(R.string.chat_grp_role_primary_admin)
            "administrador designado", "designated_admin" -> ctx.getString(R.string.chat_grp_role_designated_admin)
            "administrador", "admin" -> ctx.getString(R.string.chat_sys_role_admin)
            "cuidador", "member_caregiver" -> ctx.getString(R.string.fmp_role_caregiver)
            "solo lectura", "readonly", "read_only", "member_readonly" -> ctx.getString(R.string.chat_role_readonly)
            "perfil operativo", "operational" -> ctx.getString(R.string.chat_role_operational)
            "perfil personalizado", "custom" -> ctx.getString(R.string.chat_role_custom)
            else -> raw.trim()
        }
    }

    /**
     * Resuelve el texto visible de un evento del sistema según el idioma activo de la app,
     * preservando total compatibilidad con eventos históricos persistidos en español en Firestore.
     */
    fun resolveLocalizedText(context: Context, message: ChatMessage): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val parsed = parseSystemEvent(message) ?: return message.text
        return when (parsed) {
            ParsedSystemEvent.AutoOpened -> ctx.getString(R.string.chat_sys_auto_opened)
            ParsedSystemEvent.AutoClosed -> ctx.getString(R.string.chat_sys_auto_closed)
            is ParsedSystemEvent.TempEnabled -> ctx.getString(
                R.string.chat_sys_temp_enabled_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeDurationToken(ctx, parsed.duration)
            )
            is ParsedSystemEvent.TempDisabled -> ctx.getString(
                R.string.chat_sys_temp_disabled_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.TempChanged -> ctx.getString(
                R.string.chat_sys_temp_changed_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeDurationToken(ctx, parsed.duration)
            )
            is ParsedSystemEvent.AdminOnlyOn -> ctx.getString(
                R.string.chat_sys_admin_only_on_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.AdminOnlyOff -> ctx.getString(
                R.string.chat_sys_admin_only_off_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ChatPaused -> ctx.getString(
                R.string.chat_sys_chat_paused_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ChatResumed -> ctx.getString(
                R.string.chat_sys_chat_resumed_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.GroupPhotoUpdated -> ctx.getString(
                R.string.chat_sys_group_photo_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.GroupInfoUpdated -> ctx.getString(
                R.string.chat_sys_group_info_fmt,
                localizeActorToken(ctx, parsed.actor),
                parsed.groupName.trim()
            )
            is ParsedSystemEvent.GroupPermsUpdated -> ctx.getString(
                R.string.chat_sys_group_perms_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ScheduleEnabled -> ctx.getString(
                R.string.chat_sys_sched_enabled_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ScheduleDisabled -> ctx.getString(
                R.string.chat_sys_sched_disabled_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ScheduleHoursChanged -> ctx.getString(
                R.string.chat_sys_sched_hours_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.SchedulePaused -> ctx.getString(
                R.string.chat_sys_sched_paused_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ScheduleResumed -> ctx.getString(
                R.string.chat_sys_sched_resumed_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.ScheduleUpdated -> ctx.getString(
                R.string.chat_sys_sched_updated_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.PinnedMessage -> ctx.getString(
                R.string.chat_sys_pin_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.MemberAdded -> ctx.getString(
                R.string.chat_sys_member_added_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
            is ParsedSystemEvent.MemberRemoved -> ctx.getString(
                R.string.chat_sys_member_removed_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
            is ParsedSystemEvent.MemberLeft -> ctx.getString(
                R.string.chat_sys_member_left_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.MemberJoined -> ctx.getString(
                R.string.chat_sys_member_joined_fmt,
                localizeActorToken(ctx, parsed.actor)
            )
            is ParsedSystemEvent.MemberRoleChanged -> ctx.getString(
                R.string.chat_sys_member_role_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target),
                localizeRoleToken(ctx, parsed.role)
            )
            is ParsedSystemEvent.MemberDesignatedAdmin -> ctx.getString(
                R.string.chat_sys_member_designated_admin_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
            is ParsedSystemEvent.MemberLevelChanged -> ctx.getString(
                R.string.chat_sys_member_level_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target),
                localizeRoleToken(ctx, parsed.level)
            )
            is ParsedSystemEvent.MemberPermsUpdated -> ctx.getString(
                R.string.chat_sys_member_perms_updated_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
            is ParsedSystemEvent.MemberPermsSuspended -> ctx.getString(
                R.string.chat_sys_member_perms_suspended_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
            is ParsedSystemEvent.MemberPermsRestored -> ctx.getString(
                R.string.chat_sys_member_perms_restored_fmt,
                localizeActorToken(ctx, parsed.actor),
                localizeActorToken(ctx, parsed.target)
            )
        }
    }
}
