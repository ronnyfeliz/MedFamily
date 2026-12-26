package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatClearMarker
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageReceiptSummary
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.model.ChatTimelineEntry
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.MessageReadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ChatPolicies {

    const val EDIT_WINDOW_MILLIS = 10L * 60L * 1000L // 10 minutos
    const val TTL_OFF = 0L
    const val TTL_24_HOURS = 86_400L
    const val TTL_7_DAYS = 604_800L
    const val TTL_30_DAYS = 2_592_000L
    const val PIN_DURATION_OFF = 0L
    const val PIN_DURATION_1_HOUR = 3_600L
    const val PIN_DURATION_12_HOURS = 43_200L
    const val PIN_DURATION_24_HOURS = 86_400L
    const val PIN_DURATION_3_DAYS = 259_200L
    const val PIN_DURATION_7_DAYS = 604_800L
    const val PIN_DURATION_30_DAYS = 2_592_000L
    const val MAX_BASE64_IMAGE_LENGTH = 450_000
    const val MAX_BASE64_FILE_LENGTH = 450_000
    const val MAX_RAW_ATTACHMENT_BYTES = 330 * 1024
    const val MAX_MESSAGE_LENGTH = 2000
    const val MESSAGE_WARNING_THRESHOLD = 1700
    const val MAX_FORWARD_RECIPIENTS = 10
    const val MAX_MEDIA_RECENTS = 24
    const val MAX_MEDIA_FAVORITES = 60

    fun messageCharCount(text: String): Int {
        if (text.isEmpty()) return 0
        return text.codePointCount(0, text.length)
    }

    fun validateMessageTextLength(text: String): String? {
        val count = messageCharCount(text)
        if (count > MAX_MESSAGE_LENGTH) {
            return "El mensaje supera el límite de $MAX_MESSAGE_LENGTH caracteres ($count/$MAX_MESSAGE_LENGTH)."
        }
        return null
    }

    fun isMentionTargetingUser(message: ChatMessage, uid: String): Boolean {
        if (uid.isBlank() || message.deletedForAll || isSystemEvent(message)) return false
        if (message.senderId == uid) return false
        return uid in message.mentionedUserIds || message.mentionAll
    }

    fun isMentionUnreadForUser(message: ChatMessage, uid: String): Boolean {
        return isMentionTargetingUser(message, uid) && uid !in message.mentionReadBy
    }

    fun computeUnreadMentionsBreakdown(
        messages: List<ChatMessage>,
        uid: String,
        hiddenIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis(),
        clearedAt: Long = 0L,
        lastClearedMessageId: String = ""
    ): Pair<Int, Int> {
        if (uid.isBlank()) return 0 to 0
        var direct = 0
        var all = 0
        messages.forEach { msg ->
            if (msg.messageId in hiddenIds) return@forEach
            if (isClearedForUser(msg, clearedAt, lastClearedMessageId)) return@forEach
            if (msg.temporary && msg.expiresAt != null && msg.expiresAt in 1L..nowMillis) return@forEach
            if (!isMentionUnreadForUser(msg, uid)) return@forEach
            if (uid in msg.mentionedUserIds) direct++ else if (msg.mentionAll) all++
        }
        return direct to all
    }

    private val spanishMonthsUpper = arrayOf(
        "ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO",
        "JULIO", "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"
    )

    private val timeDisplayFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-ES"))
    private val pinDateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy h:mm a", Locale.forLanguageTag("es-ES"))

    fun isAdmin(family: Family, member: FamilyMember?, uid: String): Boolean {
        if (uid.isBlank()) return false
        return FamilySuccessionPolicy.isOwner(family, uid) || member?.role == "admin"
    }

    fun canAccessChat(family: Family?, member: FamilyMember?, uid: String): Boolean {
        if (family == null || uid.isBlank()) return false
        if (family.deleted || !family.chatActive) return false
        return member != null && member.uid == uid
    }

    fun canSendMessage(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canAccessChat(family, member, uid)) return false
        val perms = FamilyPermissionsPolicy.resolveEffectivePermissions(family, member)
        if (!perms.permissions.chatParticipate) return false
        val admin = isAdmin(family, member, uid)
        if (config.chatPausedByAdmin && !admin) return false
        val sched = ChatScheduleEvaluator.evaluate(config, nowMillis)
        if (!sched.isOpen) {
            return admin && sched.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY
        }
        if (config.adminOnly && !admin) return false
        return true
    }

    fun evaluateSchedule(
        config: FamilyChatConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): ChatScheduleEvaluation = ChatScheduleEvaluator.evaluate(config, nowMillis)

    fun canConfigureChat(family: Family, member: FamilyMember?, uid: String): Boolean =
        canAccessChat(family, member, uid) && isAdmin(family, member, uid)

    fun canConfigureGroupPermissions(family: Family, member: FamilyMember?, uid: String): Boolean =
        canConfigureChat(family, member, uid)

    private fun hasActiveChatParticipantPrivilege(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        memberFlag: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        respectScheduleWindow: Boolean = true
    ): Boolean {
        if (!canAccessChat(family, member, uid)) return false
        val perms = FamilyPermissionsPolicy.resolveEffectivePermissions(family, member)
        if (perms.isSuspended) return false
        if (isAdmin(family, member, uid)) return true
        if (!memberFlag || !perms.permissions.chatParticipate) return false
        if (respectScheduleWindow) {
            val sched = ChatScheduleEvaluator.evaluate(config, nowMillis)
            if (!sched.isOpen) return false
        }
        return true
    }

    fun canPinMessage(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (message.deletedForAll || isSystemEvent(message)) return false
        val sched = ChatScheduleEvaluator.evaluate(config, nowMillis)
        if (!sched.isOpen && !(isAdmin(family, member, uid) && sched.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY)) {
            return false
        }
        return hasActiveChatParticipantPrivilege(family, member, config, uid, config.allowMemberPin, nowMillis, respectScheduleWindow = false)
    }

    fun canUnpinMessage(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (message.deletedForAll || isSystemEvent(message)) return false
        val sched = ChatScheduleEvaluator.evaluate(config, nowMillis)
        if (!sched.isOpen && !(isAdmin(family, member, uid) && sched.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY)) {
            return false
        }
        return hasActiveChatParticipantPrivilege(family, member, config, uid, config.allowMemberUnpin, nowMillis, respectScheduleWindow = false)
    }

    /**
     * Mantener en false mientras `family_chats` en producción no incluya el Paquete 3
     * (edición delegada de `groupDescription`/`photoUrl` para no administradores).
     * Los administradores conservan edición completa. Al desplegar las reglas del
     * Paquete 3, cambiar a `true` sin reescribir pantallas ni repositorios.
     */
    const val PACKAGE3_NON_ADMIN_CHAT_METADATA_RULES_ENABLED = false

    /** Permiso estricto para cambiar el nombre compartido (`families.name`). */
    fun canEditFamilyName(
        family: Family,
        member: FamilyMember?,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = FamilyAvatarPolicy.canEditFamilyIdentity(family, member, uid, nowMillis)

    /** Permiso específico del Chat Familiar para editar su descripción (`family_chats.groupDescription`). */
    fun canEditGroupInfo(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        nowMillis: Long = System.currentTimeMillis(),
        nonAdminRulesEnabled: Boolean = PACKAGE3_NON_ADMIN_CHAT_METADATA_RULES_ENABLED
    ): Boolean {
        if (!canAccessChat(family, member, uid)) return false
        return hasActiveChatParticipantPrivilege(
            family, member, config, uid,
            nonAdminRulesEnabled && config.allowMemberEditGroupInfo,
            nowMillis, respectScheduleWindow = false
        )
    }

    fun canManageParticipants(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canAccessChat(family, member, uid)) return false
        val perms = FamilyPermissionsPolicy.resolveEffectivePermissions(family, member)
        if (perms.isSuspended) return false
        if (isAdmin(family, member, uid) || perms.permissions.familyManageMembers) return true
        return config.allowMemberManageParticipants && perms.permissions.chatParticipate
    }

    /** Permiso específico del Chat Familiar para cambiar su foto (`family_chats.photoUrl`). */
    fun canChangeGroupPhoto(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        nowMillis: Long = System.currentTimeMillis(),
        nonAdminRulesEnabled: Boolean = PACKAGE3_NON_ADMIN_CHAT_METADATA_RULES_ENABLED
    ): Boolean {
        if (!canAccessChat(family, member, uid)) return false
        return hasActiveChatParticipantPrivilege(
            family, member, config, uid,
            nonAdminRulesEnabled && config.allowMemberChangeGroupPhoto,
            nowMillis, respectScheduleWindow = false
        )
    }

    fun canManageStarredMessages(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (message.deletedForAll || isSystemEvent(message)) return false
        return hasActiveChatParticipantPrivilege(
            family, member, config, uid, config.allowMemberManageStarred, nowMillis, respectScheduleWindow = false
        )
    }

    fun canReplyToMessage(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (message.deletedForAll || message.type == ChatMessageType.SYSTEM.name) return false
        return canSendMessage(family, member, config, uid, nowMillis)
    }

    fun canDeleteForMe(
        family: Family?,
        member: FamilyMember?,
        uid: String
    ): Boolean = canAccessChat(family, member, uid)

    fun isHiddenForUser(message: ChatMessage, hiddenMessageIds: Set<String>): Boolean =
        message.messageId.isNotBlank() && message.messageId in hiddenMessageIds

    fun isClearedForUser(
        message: ChatMessage,
        clearedAt: Long,
        lastClearedMessageId: String = ""
    ): Boolean {
        if (clearedAt <= 0L) return false
        if (lastClearedMessageId.isNotBlank() && message.messageId == lastClearedMessageId) return true
        return message.createdAt <= clearedAt
    }

    fun isClearedForUser(
        message: ChatMessage,
        clearMarker: ChatClearMarker?
    ): Boolean {
        if (clearMarker == null) return false
        return isClearedForUser(message, clearMarker.clearedAt, clearMarker.lastClearedMessageId)
    }

    fun computeMonotonicClearedAt(
        existingClearedAt: Long,
        latestMessageTimestamp: Long,
        nowMillis: Long
    ): Long = maxOf(existingClearedAt, latestMessageTimestamp, nowMillis)

    fun formatTypePreview(typeName: String, title: String = ""): String = when (typeName) {
        ChatMessageType.IMAGE.name -> "📷 Imagen"
        ChatMessageType.VIDEO.name -> if (title.isNotBlank()) "🎥 Video: $title" else "🎥 Video"
        ChatMessageType.AUDIO.name -> if (title.isNotBlank()) "🎙️ Audio: $title" else "🎙️ Nota de audio"
        ChatMessageType.GIF.name -> "🎞️ GIF"
        ChatMessageType.STICKER.name -> "🌟 Sticker"
        ChatMessageType.FILE.name -> if (title.isNotBlank()) "📎 $title" else "📎 Archivo adjunto"
        ChatMessageType.POLL.name -> "📊 Encuesta"
        else -> ""
    }

    fun parsePinMode(raw: String): ChatPinMode =
        ChatPinMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ChatPinMode.PERMANENT

    fun computePinExpiration(
        mode: ChatPinMode,
        durationSeconds: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (mode == ChatPinMode.PERMANENT || durationSeconds <= 0L) return null
        return nowMillis + durationSeconds * 1000L
    }

    fun isPinExpired(
        message: ChatMessage,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!message.pinned) return false
        if (parsePinMode(message.pinMode) != ChatPinMode.TEMPORARY) return false
        val exp = message.pinExpiresAt ?: return false
        return exp > 0L && nowMillis >= exp
    }

    fun isActivelyPinned(
        message: ChatMessage,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return !message.deletedForAll &&
            message.pinned &&
            !isMessageExpired(message, nowMillis) &&
            !isPinExpired(message, nowMillis)
    }

    fun formatPinDateTime(
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (timestampMillis <= 0L) return ""
        return Instant.ofEpochMilli(timestampMillis).atZone(zoneId).format(pinDateTimeFormatter)
    }

    fun formatPinRemainingLabel(
        expiresAtMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (expiresAtMillis == null || expiresAtMillis <= 0L) return "Fijo"
        val remainingMillis = expiresAtMillis - nowMillis
        if (remainingMillis <= 0L) return "Expirado"
        val totalMinutes = (remainingMillis / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val days = hours / 24L
        return when {
            days >= 1L -> "Faltan $days ${if (days == 1L) "día" else "días"}"
            hours >= 1L -> "Faltan $hours ${if (hours == 1L) "hora" else "horas"}"
            else -> "Faltan $totalMinutes min"
        }
    }

    fun formatPinDurationLabel(seconds: Long): String = when {
        seconds <= 0L -> "Permanente (Fijo)"
        seconds == PIN_DURATION_1_HOUR -> "1 hora"
        seconds == PIN_DURATION_12_HOURS -> "12 horas"
        seconds == PIN_DURATION_24_HOURS -> "24 horas"
        seconds == PIN_DURATION_3_DAYS -> "3 días"
        seconds == PIN_DURATION_7_DAYS -> "7 días"
        seconds == PIN_DURATION_30_DAYS -> "30 días"
        seconds % 86_400L == 0L -> "${seconds / 86_400L} días"
        seconds % 3_600L == 0L -> "${seconds / 3_600L} horas"
        else -> "${(seconds / 60L).coerceAtLeast(1L)} min"
    }

    fun effectiveMessageOriginMillis(message: ChatMessage): Long =
        message.createdAtServer?.toDate()?.time?.takeIf { it > 0L } ?: message.createdAt

    fun isWithinEditDeleteWindow(
        message: ChatMessage,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val origin = effectiveMessageOriginMillis(message)
        if (origin <= 0L) return false
        val elapsed = nowMillis - origin
        return elapsed in 0L..EDIT_WINDOW_MILLIS
    }

    fun canDeleteForEveryone(
        family: Family,
        member: FamilyMember?,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canAccessChat(family, member, uid) || message.deletedForAll || isSystemEvent(message)) return false
        if (!isWithinEditDeleteWindow(message, nowMillis)) return false
        return message.senderId == uid || isAdmin(family, member, uid)
    }

    fun canEditMessage(
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (uid.isBlank() || message.senderId != uid) return false
        if (message.deletedForAll || isSystemEvent(message)) return false
        if (message.type != ChatMessageType.TEXT.name) return false
        return isWithinEditDeleteWindow(message, nowMillis)
    }

    fun canCreatePoll(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canSendMessage(family, member, config, uid, nowMillis)) return false
        return isAdmin(family, member, uid) || config.allowMemberPolls
    }

    fun canVotePoll(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        poll: ChatPoll,
        message: ChatMessage,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!canAccessChat(family, member, uid) || message.deletedForAll) return false
        val admin = isAdmin(family, member, uid)
        if (config.chatPausedByAdmin && !admin) return false
        val sched = ChatScheduleEvaluator.evaluate(config, nowMillis)
        if (!sched.isOpen && !(admin && sched.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY)) {
            return false
        }
        if (poll.closed) return false
        if (poll.closesAt != null && nowMillis > poll.closesAt) return false
        return true
    }

    fun canUseAllMention(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        uid: String
    ): Boolean = isAdmin(family, member, uid) || config.allowMemberAllMention

    fun computeExpirationTimestamp(
        individualTtlSeconds: Long,
        chatDefaultTtlSeconds: Long,
        nowMillis: Long
    ): Long? {
        val effectiveTtl = when {
            individualTtlSeconds > 0L -> individualTtlSeconds
            chatDefaultTtlSeconds > 0L -> chatDefaultTtlSeconds
            else -> 0L
        }
        return if (effectiveTtl > 0L) nowMillis + effectiveTtl * 1000L else null
    }

    fun isMessageExpired(
        message: ChatMessage,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val exp = message.expiresAt ?: return false
        return exp > 0L && nowMillis >= exp
    }

    fun isMuted(prefs: ChatUserPrefs, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return prefs.mutedIndefinite || (prefs.mutedUntilMillis > nowMillis)
    }

    fun isArchived(prefs: ChatUserPrefs): Boolean = prefs.archived

    fun isSystemEvent(message: ChatMessage): Boolean =
        message.type.equals(ChatMessageType.SYSTEM.name, ignoreCase = true)

    fun extractUrlsFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return Regex("https?://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+")
            .findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']', '!') }
            .distinct()
            .toList()
    }

    fun computeReceiptSummary(
        message: ChatMessage,
        activeMembers: List<FamilyMember> = emptyList()
    ): ChatMessageReceiptSummary {
        if (message.isLocalPending) {
            return ChatMessageReceiptSummary(status = MessageReadStatus.SENDING)
        }
        val senderId = message.senderId
        val eligibleRecipients: List<String> = when {
            activeMembers.isNotEmpty() -> {
                val activeSet = activeMembers.mapNotNull { it.uid.takeIf { id -> id.isNotBlank() } }.toSet()
                if (message.recipientIds.isNotEmpty()) {
                    message.recipientIds
                        .filter { it.isNotBlank() && it != senderId && it in activeSet }
                        .distinct()
                } else {
                    activeMembers
                        .filter { m ->
                            m.uid.isNotBlank() &&
                                m.uid != senderId &&
                                (m.joinedAt <= 0L || message.createdAt <= 0L || m.joinedAt <= message.createdAt + 5_000L)
                        }
                        .map { it.uid }
                        .distinct()
                }
            }
            message.recipientIds.isNotEmpty() -> {
                message.recipientIds.filter { it.isNotBlank() && it != senderId }.distinct()
            }
            else -> emptyList()
        }

        val hasBoundedRecipients = eligibleRecipients.isNotEmpty() || activeMembers.isNotEmpty()
        val eligibleSet = eligibleRecipients.toSet()

        val readMap = linkedMapOf<String, Long>()
        message.readBy.forEach { (uid, ts) ->
            if (uid.isBlank() || uid == senderId) return@forEach
            if (!hasBoundedRecipients || uid in eligibleSet) {
                val prev = readMap[uid]
                if (prev == null || (ts > 0L && (prev <= 0L || ts < prev))) {
                    readMap[uid] = ts
                }
            }
        }

        val deliveredMap = linkedMapOf<String, Long>()
        message.deliveredTo.forEach { (uid, ts) ->
            if (uid.isBlank() || uid == senderId) return@forEach
            if (!hasBoundedRecipients || uid in eligibleSet) {
                val prev = deliveredMap[uid]
                if (prev == null || (ts > 0L && (prev <= 0L || ts < prev))) {
                    deliveredMap[uid] = ts
                }
            }
        }
        // Invariant: reading a message ALWAYS implies it was delivered to that user
        readMap.forEach { (uid, readTs) ->
            val prev = deliveredMap[uid]
            if (prev == null) {
                deliveredMap[uid] = readTs
            } else if (readTs > 0L && (prev <= 0L || readTs < prev)) {
                deliveredMap[uid] = readTs
            }
        }

        val totalRecipients = if (hasBoundedRecipients) eligibleRecipients.size else deliveredMap.size
        val deliveredEntries = deliveredMap.entries.sortedByDescending { it.value }.map { it.key to it.value }
        val readEntries = readMap.entries.sortedByDescending { it.value }.map { it.key to it.value }
        val pendingReadUids = if (hasBoundedRecipients) {
            eligibleRecipients.filter { it !in readMap }
        } else {
            deliveredMap.keys.filter { it !in readMap }
        }
        val pendingDeliveryUids = if (hasBoundedRecipients) {
            eligibleRecipients.filter { it !in deliveredMap }
        } else {
            emptyList()
        }

        val status = when {
            readEntries.isNotEmpty() -> MessageReadStatus.READ
            deliveredEntries.isNotEmpty() -> MessageReadStatus.DELIVERED
            else -> MessageReadStatus.SENT
        }

        return ChatMessageReceiptSummary(
            totalRecipients = totalRecipients,
            deliveredCount = deliveredEntries.size,
            readCount = readEntries.size,
            pendingReadCount = pendingReadUids.size,
            deliveredEntries = deliveredEntries,
            readEntries = readEntries,
            pendingReadUids = pendingReadUids,
            pendingDeliveryUids = pendingDeliveryUids,
            status = status
        )
    }

    fun computeReadStatus(
        message: ChatMessage,
        currentUid: String,
        activeMembers: List<FamilyMember> = emptyList()
    ): MessageReadStatus = computeReceiptSummary(message, activeMembers).status

    fun formatDateSeparator(
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): String {
        if (timestampMillis <= 0L) return "HOY"
        val date = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
        return when (date) {
            today -> "HOY"
            today.minusDays(1) -> "AYER"
            else -> "${date.dayOfMonth} DE ${spanishMonthsUpper[date.monthValue - 1]} DE ${date.year}"
        }
    }

    fun formatMessageTime(
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (timestampMillis <= 0L) return ""
        return Instant.ofEpochMilli(timestampMillis).atZone(zoneId).format(timeDisplayFormatter)
    }

    fun buildTimelineWithSeparators(
        messages: List<ChatMessage>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<ChatTimelineEntry> {
        if (messages.isEmpty()) return emptyList()
        val entries = mutableListOf<ChatTimelineEntry>()
        var lastHeader: String? = null
        messages.sortedBy { it.createdAt }.forEach { msg ->
            val header = formatDateSeparator(msg.createdAt, zoneId, today)
            if (header != lastHeader) {
                entries += ChatTimelineEntry(key = "sep_${header}_${msg.createdAt}", dateHeader = header)
                lastHeader = header
            }
            entries += ChatTimelineEntry(key = "msg_${msg.messageId}", message = msg)
        }
        return entries
    }

    fun extractActiveMentionQuery(text: String): String? {
        val idx = text.lastIndexOf('@')
        if (idx < 0) return null
        if (idx > 0 && !text[idx - 1].isWhitespace()) return null
        val fragment = text.substring(idx + 1)
        if (fragment.contains(' ') || fragment.contains('\n')) return null
        return fragment
    }

    fun resolveMentions(
        text: String,
        membersWithUsernames: List<Pair<String, String>>, // uid to username
        allowAll: Boolean
    ): Pair<List<String>, Boolean> {
        val mentionedIds = linkedSetOf<String>()
        var mentionAll = false
        val tokens = Regex("@([A-Za-z0-9_]{2,32})").findAll(text)
        for (m in tokens) {
            val handle = m.groupValues[1].lowercase()
            if (handle == "all" && allowAll) {
                mentionAll = true
            } else {
                membersWithUsernames.firstOrNull { (_, uname) ->
                    uname.isNotBlank() && uname.equals(handle, ignoreCase = true)
                }?.let { (uid, _) -> mentionedIds.add(uid) }
            }
        }
        return mentionedIds.toList() to mentionAll
    }

    fun normalizeForSearch(text: String): String = ListOrganizationEngine.normalizeText(text)

    fun isConversationUnread(summary: FamilyChatThreadSummary): Boolean =
        summary.unreadCount > 0 || summary.userPrefs.markedUnread

    fun sortDirectorySummaries(summaries: List<FamilyChatThreadSummary>): List<FamilyChatThreadSummary> =
        summaries.sortedWith(
            compareByDescending<FamilyChatThreadSummary> { it.userPrefs.pinned }
                .thenByDescending { if (it.userPrefs.pinned) it.userPrefs.pinnedAt else 0L }
                .thenByDescending { it.lastMessageAt }
                .thenByDescending { it.isPinnedOrActiveWorkspace }
                .thenBy { normalizeForSearch(it.family.name) }
        )

    fun filterDirectoryFamilies(
        summaries: List<FamilyChatThreadSummary>,
        query: String
    ): List<FamilyChatThreadSummary> {
        val normQuery = normalizeForSearch(query)
        if (normQuery.isBlank()) return summaries
        return summaries.filter { s ->
            val haystacks = buildList {
                add(s.family.name)
                add(s.family.publicId)
                add(s.config.familyName)
                add(s.config.groupDescription)
                addAll(s.memberNames)
            }
            haystacks.any { normalizeForSearch(it).contains(normQuery) }
        }
    }

    fun extractSearchSnippet(
        message: ChatMessage,
        query: String,
        maxChars: Int = 110
    ): String {
        val candidates = buildList {
            if (message.text.isNotBlank()) add(message.text)
            message.poll?.question?.takeIf { it.isNotBlank() }?.let { add("Encuesta: $it") }
            message.poll?.options?.forEach { if (it.text.isNotBlank()) add("Opción: ${it.text}") }
            if (message.mediaTitle.isNotBlank()) add(message.mediaTitle)
            if (message.linkPreviewTitle.isNotBlank()) add(message.linkPreviewTitle)
            if (message.linkPreviewDescription.isNotBlank()) add(message.linkPreviewDescription)
            if (message.linkPreviewUrl.isNotBlank()) add(message.linkPreviewUrl)
            if (message.mediaUrl.startsWith("http", ignoreCase = true)) add(message.mediaUrl)
        }
        val normQuery = normalizeForSearch(query)
        val raw = if (normQuery.isNotBlank()) {
            candidates.firstOrNull { normalizeForSearch(it).contains(normQuery) }
                ?: candidates.firstOrNull()
                ?: formatTypePreview(message.type, message.mediaTitle)
        } else {
            candidates.firstOrNull() ?: formatTypePreview(message.type, message.mediaTitle)
        }.replace(Regex("\\s+"), " ").trim()
        if (raw.length <= maxChars) return raw
        if (normQuery.isNotBlank()) {
            val idx = raw.indexOf(query.trim(), ignoreCase = true).takeIf { it >= 0 }
                ?: normalizeForSearch(raw).indexOf(normQuery).coerceAtLeast(0)
            val start = (idx - maxChars / 3).coerceAtLeast(0)
            val end = (start + maxChars).coerceAtMost(raw.length)
            val adjustedStart = (end - maxChars).coerceAtLeast(0)
            val prefix = if (adjustedStart > 0) "…" else ""
            val suffix = if (end < raw.length) "…" else ""
            return prefix + raw.substring(adjustedStart, end).trim() + suffix
        }
        return raw.take(maxChars).trimEnd() + "…"
    }

    fun searchMessages(
        messages: List<ChatMessage>,
        query: String = "",
        authorId: String? = null,
        onlyPinned: Boolean = false,
        mentioningUid: String? = null,
        fromDateIso: String? = null,
        toDateIso: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ChatMessage> {
        val normQuery = normalizeForSearch(query)
        val fromDate = fromDateIso?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val toDate = toDateIso?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return messages.filter { msg ->
            if (msg.deletedForAll) return@filter false
            if (isMessageExpired(msg, nowMillis)) return@filter false
            if (onlyPinned && !isActivelyPinned(msg, nowMillis)) return@filter false
            if (!authorId.isNullOrBlank() && msg.senderId != authorId) return@filter false
            if (!mentioningUid.isNullOrBlank() &&
                mentioningUid !in msg.mentionedUserIds &&
                !msg.mentionAll
            ) return@filter false
            if (fromDate != null || toDate != null) {
                val msgDate = Instant.ofEpochMilli(msg.createdAt).atZone(zoneId).toLocalDate()
                if (fromDate != null && msgDate.isBefore(fromDate)) return@filter false
                if (toDate != null && msgDate.isAfter(toDate)) return@filter false
            }
            if (normQuery.isNotBlank()) {
                val searchFields = buildList {
                    add(msg.text)
                    msg.poll?.question?.let { add(it) }
                    msg.poll?.options?.forEach { add(it.text) }
                    add(msg.mediaTitle)
                    add(msg.linkPreviewTitle)
                    add(msg.linkPreviewDescription)
                    add(msg.linkPreviewUrl)
                    if (msg.mediaUrl.startsWith("http", ignoreCase = true)) add(msg.mediaUrl)
                    add(msg.senderName)
                    add(msg.senderUsername)
                }
                if (searchFields.none { normalizeForSearch(it).contains(normQuery) }) return@filter false
            }
            true
        }
    }

    fun formatDurationLabel(seconds: Long): String = when (seconds) {
        TTL_24_HOURS -> "24 horas"
        TTL_7_DAYS -> "7 días"
        TTL_30_DAYS -> "30 días"
        else -> "Desactivado"
    }

    fun isChatScrollAtBottom(
        totalItems: Int,
        lastVisibleIndex: Int?,
        lastItemEndOffset: Int?,
        viewportEndOffset: Int,
        canScrollForward: Boolean,
        bottomTolerancePx: Int = 120
    ): Boolean {
        if (totalItems <= 0) return true
        if (!canScrollForward) return true
        val idx = lastVisibleIndex ?: return false
        val endOffset = lastItemEndOffset ?: return false
        return idx >= totalItems - 1 && endOffset <= (viewportEndOffset + bottomTolerancePx)
    }

    /**
     * Cuenta únicamente mensajes entrantes nuevos posteriores a [lastSeenCreatedAt].
     * Excluye mensajes propios, historial paginado (createdAt <= lastSeenCreatedAt),
     * ediciones/reacciones (conservan createdAt original), eventos de sistema, borrados
     * y mensajes locales pendientes.
     */
    fun countUnreadIncomingSince(
        messages: List<ChatMessage>,
        lastSeenCreatedAt: Long,
        currentUid: String
    ): Int {
        if (lastSeenCreatedAt <= 0L || currentUid.isBlank()) return 0
        return messages.count { m ->
            m.createdAt > lastSeenCreatedAt &&
                m.senderId.isNotBlank() &&
                m.senderId != currentUid &&
                !m.isLocalPending &&
                !m.deletedForAll &&
                !isSystemEvent(m)
        }
    }

    fun formatUnreadBadgeCount(count: Int): String = when {
        count <= 0 -> ""
        count > 99 -> "99+"
        else -> count.toString()
    }

    fun formatMessageTime(
        timestampMillis: Long,
        zoneId: ZoneId,
        locale: Locale,
        use24Hour: Boolean
    ): String {
        if (timestampMillis <= 0L) return ""
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
            .format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun formatMessageTime(
        context: Context,
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return formatMessageTime(
            timestampMillis = timestampMillis,
            zoneId = zoneId,
            locale = AppLocaleManager.activeLocale(),
            use24Hour = SettingsManager.is24HourClock(ctx)
        )
    }

    fun formatPinDateTime(
        timestampMillis: Long,
        zoneId: ZoneId,
        locale: Locale,
        use24Hour: Boolean
    ): String {
        if (timestampMillis <= 0L) return ""
        val pattern = if (use24Hour) "dd/MM/yyyy HH:mm" else "dd/MM/yyyy h:mm a"
        return Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
            .format(DateTimeFormatter.ofPattern(pattern, locale))
    }

    fun formatPinDateTime(
        context: Context,
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return formatPinDateTime(
            timestampMillis = timestampMillis,
            zoneId = zoneId,
            locale = AppLocaleManager.activeLocale(),
            use24Hour = SettingsManager.is24HourClock(ctx)
        )
    }

    fun localizedProfileLabel(context: Context, profile: FamilyPermissionProfile?): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (profile) {
            FamilyPermissionProfile.PRIMARY_ADMIN -> ctx.getString(R.string.chat_grp_role_primary_admin)
            FamilyPermissionProfile.DESIGNATED_ADMIN -> ctx.getString(R.string.chat_grp_role_designated_admin)
            FamilyPermissionProfile.READ_ONLY -> ctx.getString(R.string.chat_role_readonly)
            FamilyPermissionProfile.OPERATIONAL -> ctx.getString(R.string.chat_role_operational)
            FamilyPermissionProfile.CUSTOM -> ctx.getString(R.string.chat_role_custom)
            null -> ""
        }
    }

    fun localizeProfileLabelText(context: Context, rawLabel: String, profile: FamilyPermissionProfile? = null): String {
        if (profile != null) return localizedProfileLabel(context, profile)
        val ctx = AppLocaleManager.localizedContext(context)
        return when (rawLabel.trim().lowercase()) {
            "administrador principal" -> ctx.getString(R.string.chat_grp_role_primary_admin)
            "administrador designado" -> ctx.getString(R.string.chat_grp_role_designated_admin)
            "solo lectura" -> ctx.getString(R.string.chat_role_readonly)
            "perfil operativo" -> ctx.getString(R.string.chat_role_operational)
            "perfil personalizado" -> ctx.getString(R.string.chat_role_custom)
            else -> rawLabel
        }
    }

    sealed class ParsedChatPreview {
        data object SentGif : ParsedChatPreview()
        data object SentSticker : ParsedChatPreview()
        data object SharedImage : ParsedChatPreview()
        data object SharedVideo : ParsedChatPreview()
        data object SentAudio : ParsedChatPreview()
        data class AttachedFile(val title: String) : ParsedChatPreview()
        data class Poll(val question: String) : ParsedChatPreview()
    }

    fun parseLegacyPreview(rawText: String): ParsedChatPreview? {
        val t = rawText.trim()
        return when {
            t.equals("Envió un GIF", ignoreCase = true) -> ParsedChatPreview.SentGif
            t.equals("Envió un sticker", ignoreCase = true) -> ParsedChatPreview.SentSticker
            t.equals("Compartió una imagen", ignoreCase = true) -> ParsedChatPreview.SharedImage
            t.equals("Compartió un video", ignoreCase = true) -> ParsedChatPreview.SharedVideo
            t.equals("Envió un audio", ignoreCase = true) -> ParsedChatPreview.SentAudio
            t.startsWith("Adjuntó archivo:", ignoreCase = true) ->
                ParsedChatPreview.AttachedFile(t.substringAfter(':').trim())
            t.startsWith("Adjuntó:", ignoreCase = true) ->
                ParsedChatPreview.AttachedFile(t.substringAfter(':').trim())
            t.startsWith("Encuesta:", ignoreCase = true) ->
                ParsedChatPreview.Poll(t.substringAfter(':').trim())
            else -> null
        }
    }

    fun localizeStoredPreview(
        context: Context,
        rawText: String,
        typeName: String = "",
        mediaTitle: String = "",
        systemMessage: ChatMessage? = null
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val cleanType = typeName.trim().uppercase()
        if (cleanType == ChatMessageType.SYSTEM.name && systemMessage != null) {
            return ChatSystemEventPolicy.resolveLocalizedText(ctx, systemMessage)
        }
        val cleanFileTitle: (String) -> String = { rawTitle ->
            when (rawTitle.trim().lowercase()) {
                "", "documento" -> ctx.getString(R.string.chat_prev_doc_fallback)
                "archivo" -> ctx.getString(R.string.chat_prev_file_fallback)
                else -> rawTitle.trim()
            }
        }
        when (cleanType) {
            ChatMessageType.GIF.name -> return ctx.getString(R.string.chat_prev_sent_gif)
            ChatMessageType.STICKER.name -> return ctx.getString(R.string.chat_prev_sent_sticker)
            ChatMessageType.IMAGE.name -> return ctx.getString(R.string.chat_prev_shared_image)
            ChatMessageType.VIDEO.name -> return ctx.getString(R.string.chat_prev_shared_video)
            ChatMessageType.AUDIO.name -> return ctx.getString(R.string.chat_prev_sent_audio)
            ChatMessageType.FILE.name -> {
                val parsedTitle = parseLegacyPreview(rawText).let { (it as? ParsedChatPreview.AttachedFile)?.title }.orEmpty()
                return ctx.getString(R.string.chat_prev_attached_file_fmt, cleanFileTitle(mediaTitle.ifBlank { parsedTitle }))
            }
            ChatMessageType.POLL.name -> {
                val q = (parseLegacyPreview(rawText) as? ParsedChatPreview.Poll)?.question ?: rawText.trim()
                return ctx.getString(R.string.chat_prev_poll_fmt, q)
            }
            ChatMessageType.TEXT.name -> return rawText
        }
        if (rawText.isBlank()) return rawText
        val parsedSys = ChatSystemEventPolicy.parseSystemEvent(ChatMessage(type = ChatMessageType.SYSTEM.name, text = rawText))
        if (parsedSys != null && rawText.startsWith("El chat se ", ignoreCase = true)) {
            return ChatSystemEventPolicy.resolveLocalizedText(ctx, ChatMessage(type = ChatMessageType.SYSTEM.name, text = rawText))
        }
        return when (val parsed = parseLegacyPreview(rawText)) {
            ParsedChatPreview.SentGif -> ctx.getString(R.string.chat_prev_sent_gif)
            ParsedChatPreview.SentSticker -> ctx.getString(R.string.chat_prev_sent_sticker)
            ParsedChatPreview.SharedImage -> ctx.getString(R.string.chat_prev_shared_image)
            ParsedChatPreview.SharedVideo -> ctx.getString(R.string.chat_prev_shared_video)
            ParsedChatPreview.SentAudio -> ctx.getString(R.string.chat_prev_sent_audio)
            is ParsedChatPreview.AttachedFile -> ctx.getString(R.string.chat_prev_attached_file_fmt, cleanFileTitle(parsed.title))
            is ParsedChatPreview.Poll -> ctx.getString(R.string.chat_prev_poll_fmt, parsed.question)
            null -> rawText
        }
    }

    fun localizeReplyPreview(
        context: Context,
        replyToType: String,
        replyToPreview: String
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val t = replyToPreview.trim()
        return when (replyToType.trim().uppercase()) {
            ChatMessageType.GIF.name -> "GIF"
            ChatMessageType.STICKER.name -> "Sticker"
            ChatMessageType.IMAGE.name -> ctx.getString(R.string.chat_reply_image)
            ChatMessageType.VIDEO.name -> {
                val title = t.removePrefix("Video:").trim().ifBlank { ctx.getString(R.string.chat_bub_video_cd) }
                ctx.getString(R.string.chat_reply_video_fmt, title)
            }
            ChatMessageType.AUDIO.name -> {
                val rawTitle = t.removePrefix("Audio:").trim()
                val title = if (rawTitle.isBlank() || rawTitle.equals("Nota de audio", ignoreCase = true)) {
                    ctx.getString(R.string.chat_reply_audio_fallback)
                } else rawTitle
                ctx.getString(R.string.chat_reply_audio_fmt, title)
            }
            ChatMessageType.FILE.name -> {
                val rawTitle = t.removePrefix("Archivo:").trim()
                val title = if (rawTitle.isBlank() || rawTitle.equals("Documento", ignoreCase = true)) {
                    ctx.getString(R.string.chat_prev_doc_fallback)
                } else rawTitle
                ctx.getString(R.string.chat_reply_file_fmt, title)
            }
            ChatMessageType.POLL.name -> {
                val q = t.removePrefix("Encuesta:").trim()
                ctx.getString(R.string.chat_prev_poll_fmt, q)
            }
            else -> replyToPreview
        }
    }

    fun extractSearchSnippet(
        context: Context,
        message: ChatMessage,
        query: String,
        maxChars: Int = 110
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        val candidates = buildList {
            if (isSystemEvent(message)) {
                add(ChatSystemEventPolicy.resolveLocalizedText(ctx, message))
            } else if (message.text.isNotBlank()) {
                add(message.text)
            }
            message.poll?.question?.takeIf { it.isNotBlank() }?.let { add(ctx.getString(R.string.chat_prev_poll_fmt, it)) }
            message.poll?.options?.forEach { if (it.text.isNotBlank()) add(ctx.getString(R.string.chat_search_option_fmt, it.text)) }
            if (message.mediaTitle.isNotBlank()) add(message.mediaTitle)
            if (message.linkPreviewTitle.isNotBlank()) add(message.linkPreviewTitle)
            if (message.linkPreviewDescription.isNotBlank()) add(message.linkPreviewDescription)
            if (message.linkPreviewUrl.isNotBlank()) add(message.linkPreviewUrl)
            if (message.mediaUrl.startsWith("http", ignoreCase = true)) add(message.mediaUrl)
        }
        val normQuery = normalizeForSearch(query)
        val raw = if (normQuery.isNotBlank()) {
            candidates.firstOrNull { normalizeForSearch(it).contains(normQuery) }
                ?: candidates.firstOrNull()
                ?: formatTypePreview(ctx, message.type, message.mediaTitle)
        } else {
            candidates.firstOrNull() ?: formatTypePreview(ctx, message.type, message.mediaTitle)
        }.replace(Regex("\\s+"), " ").trim()
        if (raw.length <= maxChars) return raw
        if (normQuery.isNotBlank()) {
            val idx = raw.indexOf(query.trim(), ignoreCase = true).takeIf { it >= 0 }
                ?: normalizeForSearch(raw).indexOf(normQuery).coerceAtLeast(0)
            val start = (idx - maxChars / 3).coerceAtLeast(0)
            val end = (start + maxChars).coerceAtMost(raw.length)
            val adjustedStart = (end - maxChars).coerceAtLeast(0)
            val prefix = if (adjustedStart > 0) "…" else ""
            val suffix = if (end < raw.length) "…" else ""
            return prefix + raw.substring(adjustedStart, end).trim() + suffix
        }
        return raw.take(maxChars).trimEnd() + "…"
    }

    fun formatTypePreview(context: Context, typeName: String, title: String = ""): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (typeName) {
            ChatMessageType.IMAGE.name -> ctx.getString(R.string.chat_pol_prev_image)
            ChatMessageType.VIDEO.name -> if (title.isNotBlank()) ctx.getString(R.string.chat_pol_prev_video_fmt, title) else ctx.getString(R.string.chat_pol_prev_video)
            ChatMessageType.AUDIO.name -> if (title.isNotBlank()) ctx.getString(R.string.chat_pol_prev_audio_fmt, title) else ctx.getString(R.string.chat_pol_prev_audio)
            ChatMessageType.GIF.name -> ctx.getString(R.string.chat_pol_prev_gif)
            ChatMessageType.STICKER.name -> ctx.getString(R.string.chat_pol_prev_sticker)
            ChatMessageType.FILE.name -> if (title.isNotBlank()) ctx.getString(R.string.chat_pol_prev_file_fmt, title) else ctx.getString(R.string.chat_pol_prev_file)
            ChatMessageType.POLL.name -> ctx.getString(R.string.chat_pol_prev_poll)
            else -> ""
        }
    }

    fun formatPinRemainingLabel(
        context: Context,
        expiresAtMillis: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        if (expiresAtMillis == null || expiresAtMillis <= 0L) return ctx.getString(R.string.chat_pol_pin_fixed)
        val remainingMillis = expiresAtMillis - nowMillis
        if (remainingMillis <= 0L) return ctx.getString(R.string.chat_pol_pin_expired)
        val totalMinutes = (remainingMillis / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val days = hours / 24L
        return when {
            days >= 1L -> ctx.resources.getQuantityString(R.plurals.chat_pol_pin_rem_days, days.toInt(), days.toInt())
            hours >= 1L -> ctx.resources.getQuantityString(R.plurals.chat_pol_pin_rem_hours, hours.toInt(), hours.toInt())
            else -> ctx.getString(R.string.chat_pol_pin_rem_min_fmt, totalMinutes.toInt())
        }
    }

    fun formatPinDurationLabel(context: Context, seconds: Long): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when {
            seconds <= 0L -> ctx.getString(R.string.chat_pol_pin_perm_label)
            seconds % 86_400L == 0L -> {
                val d = (seconds / 86_400L).toInt()
                ctx.resources.getQuantityString(R.plurals.chat_pol_dur_days, d, d)
            }
            seconds % 3_600L == 0L -> {
                val h = (seconds / 3_600L).toInt()
                ctx.resources.getQuantityString(R.plurals.chat_pol_dur_hours, h, h)
            }
            else -> "${(seconds / 60L).coerceAtLeast(1L)} min"
        }
    }

    fun formatDurationLabel(context: Context, seconds: Long): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (seconds) {
            TTL_24_HOURS -> ctx.getString(R.string.chat_pol_dur_24h)
            TTL_7_DAYS -> ctx.getString(R.string.chat_pol_dur_7d)
            TTL_30_DAYS -> ctx.getString(R.string.chat_pol_dur_30d)
            else -> ctx.getString(R.string.chat_pol_dur_off)
        }
    }

    fun formatDateSeparator(
        context: Context,
        timestampMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): String {
        val ctx = AppLocaleManager.localizedContext(context)
        if (timestampMillis <= 0L) return ctx.getString(R.string.chat_pol_sep_today)
        val date = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate()
        val locale = AppLocaleManager.activeLocale()
        return when (date) {
            today -> ctx.getString(R.string.chat_pol_sep_today)
            today.minusDays(1) -> ctx.getString(R.string.chat_pol_sep_yesterday)
            else -> when (locale.language) {
                AppLocaleManager.LANG_ES -> "${date.dayOfMonth} DE ${spanishMonthsUpper[date.monthValue - 1]} DE ${date.year}"
                AppLocaleManager.LANG_PT -> date.format(DateTimeFormatter.ofPattern("d 'DE' MMMM 'DE' yyyy", locale)).uppercase(locale)
                AppLocaleManager.LANG_FR,
                AppLocaleManager.LANG_IT -> date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)).uppercase(locale)
                else -> date.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", locale)).uppercase(locale)
            }
        }
    }

    fun buildTimelineWithSeparators(
        context: Context,
        messages: List<ChatMessage>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<ChatTimelineEntry> {
        if (messages.isEmpty()) return emptyList()
        val entries = mutableListOf<ChatTimelineEntry>()
        var lastHeader: String? = null
        messages.sortedBy { it.createdAt }.forEach { msg ->
            val header = formatDateSeparator(context, msg.createdAt, zoneId, today)
            if (header != lastHeader) {
                entries += ChatTimelineEntry(key = "sep_${header}_${msg.createdAt}", dateHeader = header)
                lastHeader = header
            }
            entries += ChatTimelineEntry(key = "msg_${msg.messageId}", message = msg)
        }
        return entries
    }
}

object ChatUrlValidator {

    private val TRUSTED_MEDIA_HOSTS = setOf(
        "upload.wikimedia.org",
        "commons.wikimedia.org",
        "api.openverse.org",
        "live.staticflickr.com",
        "images.unsplash.com",
        "images.rawpixel.com",
        "cdn.jsdelivr.net",
        "openmoji.org",
        "img.youtube.com",
        "i.ytimg.com",
        "i.vimeocdn.com",
        "www.dailymotion.com",
        "s1.dmcdn.net",
        "s2.dmcdn.net",
        "media.tenor.com",
        "c.tenor.com",
        "i.giphy.com",
        "media.giphy.com",
        "api.dicebear.com",
        "firebasestorage.googleapis.com",
        "storage.googleapis.com"
    )

    private val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg")
    private val VIDEO_EXTENSIONS = listOf(".mp4", ".webm", ".mov", ".m4v", ".3gp", ".mkv", ".ogv", ".m3u8", ".mpd")
    private val AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".wav", ".ogg", ".aac")
    private val DOCUMENT_EXTENSIONS = listOf(
        ".pdf", ".txt", ".csv", ".json", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx"
    )
    private val ALLOWED_FILE_DATA_PREFIXES = listOf(
        "data:application/pdf;base64,",
        "data:text/plain;base64,",
        "data:text/csv;base64,",
        "data:application/json;base64,",
        "data:application/msword;base64,",
        "data:application/vnd.openxmlformats-officedocument.wordprocessingml.document;base64,",
        "data:application/vnd.ms-excel;base64,",
        "data:application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;base64,",
        "data:image/jpeg;base64,",
        "data:image/png;base64,",
        "data:image/webp;base64,",
        "data:video/mp4;base64,",
        "data:video/webm;base64,",
        "data:video/quicktime;base64,",
        "data:video/3gpp;base64,",
        "data:audio/mpeg;base64,",
        "data:audio/mp4;base64,",
        "data:audio/wav;base64,",
        "data:audio/ogg;base64,",
        "data:audio/aac;base64,"
    )

    fun validateAttachmentUrl(
        rawUrl: String,
        isFile: Boolean = false,
        allowLegacyDataUri: Boolean = false
    ): Result<String> {
        if (!isFile) return validateMediaUrl(rawUrl, allowGif = true, allowLegacyDataUri = allowLegacyDataUri)
        val url = rawUrl.trim()
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("El enlace HTTPS del documento no puede estar vacío."))
        }
        if (url.any { it.isWhitespace() || it.isISOControl() }) {
            return Result.failure(IllegalArgumentException("El enlace del archivo contiene caracteres inválidos."))
        }
        if (url.startsWith("data:", ignoreCase = true)) {
            if (!allowLegacyDataUri) {
                return Result.failure(
                    IllegalArgumentException("Solo se permiten enlaces HTTPS en línea; no se permite subir archivos desde el dispositivo.")
                )
            }
            if (ALLOWED_FILE_DATA_PREFIXES.none { url.startsWith(it, ignoreCase = true) }) {
                return Result.failure(
                    IllegalArgumentException("Formato de archivo no permitido.")
                )
            }
            if (url.length > ChatPolicies.MAX_BASE64_FILE_LENGTH) {
                return Result.failure(
                    IllegalArgumentException("El archivo supera el límite máximo permitido (330 KB).")
                )
            }
            return Result.success(url)
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("El enlace del archivo no tiene un formato válido."))
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Solo se permiten enlaces seguros HTTPS para documentos y multimedia."))
        }
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.') || isPrivateOrLocalHost(host)) {
            return Result.failure(IllegalArgumentException("El origen del enlace no es válido o pertenece a una red privada."))
        }
        val pathLower = uri.path.orEmpty().lowercase()
        if (ChatOnlineLinkParser.isDangerousExtension(pathLower)) {
            return Result.failure(IllegalArgumentException("Por seguridad no se permiten enlaces a archivos ejecutables o instaladores."))
        }
        val allowedExt = (DOCUMENT_EXTENSIONS + IMAGE_EXTENSIONS + VIDEO_EXTENSIONS + AUDIO_EXTENSIONS).any { pathLower.endsWith(it) }
        val isTrustedDoc = ChatOnlineLinkParser.isTrustedDocumentHost(host)
        val isOnlineVideo = ChatVideoLinkParser.parseVideoUrl(url) != null
        if (!allowedExt && !isTrustedDoc && !isOnlineVideo) {
            return Result.failure(
                IllegalArgumentException("Enlace no reconocido. Pega un enlace directo HTTPS (.pdf, .docx, .xlsx, imagen, video, audio) o de Google Drive, Dropbox u OneDrive.")
            )
        }
        return Result.success(url)
    }

    fun validateMediaUrl(
        rawUrl: String,
        allowGif: Boolean = true,
        allowLegacyDataUri: Boolean = false
    ): Result<String> {
        val url = rawUrl.trim()
        if (url.isBlank()) {
            return Result.failure(IllegalArgumentException("La URL no puede estar vacía."))
        }
        if (url.any { it.isWhitespace() || it.isISOControl() }) {
            return Result.failure(IllegalArgumentException("La URL contiene caracteres inválidos."))
        }
        if (url.startsWith("preset://")) {
            val resName = url.removePrefix("preset://")
            return if (Regex("^[a-z0-9_]+$").matches(resName)) Result.success(url)
            else Result.failure(IllegalArgumentException("Identificador de recurso predefinido inválido."))
        }
        if (url.startsWith("data:", ignoreCase = true)) {
            if (!allowLegacyDataUri) {
                return Result.failure(
                    IllegalArgumentException("Solo se permiten imágenes y GIFs por enlace HTTPS en línea; no se almacenan archivos locales.")
                )
            }
            val allowedPrefix = listOf("data:image/jpeg;base64,", "data:image/png;base64,", "data:image/webp;base64,")
            if (allowedPrefix.none { url.startsWith(it, ignoreCase = true) }) {
                return Result.failure(IllegalArgumentException("Formato de imagen codificada no permitido."))
            }
            if (url.length > ChatPolicies.MAX_BASE64_IMAGE_LENGTH) {
                return Result.failure(IllegalArgumentException("La imagen supera el tamaño máximo permitido."))
            }
            return Result.success(url)
        }

        val uri = runCatching { URI(url) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("El enlace no tiene un formato válido."))
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Solo se permiten enlaces seguros HTTPS para imágenes o GIFs."))
        }
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.')) {
            return Result.failure(IllegalArgumentException("El dominio de la imagen no es válido."))
        }
        if (isPrivateOrLocalHost(host)) {
            return Result.failure(IllegalArgumentException("No se permiten direcciones locales ni redes privadas."))
        }

        val pathLower = uri.path.orEmpty().lowercase()
        val hasImageExt = IMAGE_EXTENSIONS.any { pathLower.endsWith(it) }
        val isTrustedHost = host in TRUSTED_MEDIA_HOSTS || host.endsWith(".giphy.com") || host.endsWith(".wikimedia.org") || host.endsWith(".tenor.com")
        if (!hasImageExt && !isTrustedHost) {
            return Result.failure(
                IllegalArgumentException("El enlace debe apuntar directamente a una imagen válida (.png, .jpg, .webp${if (allowGif) ", .gif" else ""}).")
            )
        }
        if (!allowGif && pathLower.endsWith(".gif")) {
            return Result.failure(IllegalArgumentException("Este campo no admite formato GIF animado."))
        }
        return Result.success(url)
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        return host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            host.startsWith("169.254.") ||
            host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*")) ||
            host.contains("::1")
    }
}

object ChatBadgeStore {
    private val _unreadChatCount = MutableStateFlow(0)
    val unreadChatCount: StateFlow<Int> = _unreadChatCount.asStateFlow()

    fun updateUnreadChatCount(count: Int) {
        _unreadChatCount.value = count.coerceAtLeast(0)
    }

    fun updateFromSummaries(summaries: List<FamilyChatThreadSummary>) {
        val total = summaries.sumOf { summary ->
            val unreadEffective = if (summary.unreadCount > 0) summary.unreadCount
            else if (summary.userPrefs.markedUnread) 1
            else 0
            if (unreadEffective > 0 &&
                !summary.userPrefs.archived &&
                !ChatPolicies.isMuted(summary.userPrefs)
            ) {
                unreadEffective
            } else {
                0
            }
        }
        _unreadChatCount.value = total.coerceAtLeast(0)
    }

    fun clear() {
        _unreadChatCount.value = 0
    }
}
