package com.feliz.medfamilia.data.model

enum class ChatMessageType {
    TEXT,
    GIF,
    STICKER,
    IMAGE,
    VIDEO,
    AUDIO,
    FILE,
    POLL,
    SYSTEM
}

enum class MessageReadStatus {
    SENDING,
    SENT,
    DELIVERED,
    READ
}

enum class ChatPinMode(val label: String) {
    PERMANENT("Fijo"),
    TEMPORARY("Temporal")
}

enum class ChatWallpaperType(val label: String) {
    DEFAULT("Predeterminado del sistema"),
    PRESET_IMAGE("Imágenes predeterminadas"),
    SOLID_COLOR("Colores sólidos"),
    GRADIENT("Gradientes"),
    REMOTE_IMAGE("Galería en línea")
}

enum class OnlineVideoPlatform(val displayName: String) {
    YOUTUBE("YouTube"),
    VIMEO("Vimeo"),
    DAILYMOTION("Dailymotion"),
    TWITCH("Twitch"),
    TIKTOK("TikTok"),
    FACEBOOK("Facebook"),
    INSTAGRAM("Instagram"),
    DIRECT_VIDEO("Video HTTPS")
}

enum class VideoPlaybackMechanism(val label: String) {
    NATIVE_EXOPLAYER("Reproductor nativo (Media3 ExoPlayer)"),
    OFFICIAL_IFRAME_EMBED("Reproductor oficial integrado"),
    EXTERNAL_ONLY("Solo navegador / app externa")
}

data class OnlineVideoPreview(
    val originalUrl: String = "",
    val canonicalUrl: String = "",
    val embedUrl: String = "",
    val platform: OnlineVideoPlatform = OnlineVideoPlatform.DIRECT_VIDEO,
    val videoId: String = "",
    val title: String = "",
    val thumbnailUrl: String = "",
    val supportsInlineEmbed: Boolean = false,
    val formatLabel: String = "",
    val sourceMessageId: String = ""
)

enum class ChatClosedWritePolicy(val label: String, val description: String) {
    NO_ONE(
        "Nadie puede enviar mensajes",
        "Durante el cierre nadie puede escribir; todos pueden leer el historial."
    ),
    ADMINS_ONLY(
        "Solo administradores pueden enviar",
        "Los administradores pueden publicar avisos durante el cierre; el resto solo consulta."
    ),
    HISTORY_ONLY(
        "Solo se permite consultar historial",
        "Solo lectura del historial familiar hasta la próxima apertura."
    )
}

enum class ChatManualOverrideMode(val label: String) {
    NONE("Automático según horario"),
    MANUAL_OPEN("Abierto manualmente"),
    MANUAL_CLOSED("Cerrado manualmente"),
    OPEN_EXTRA("Apertura extraordinaria"),
    CLOSED_EXTRA("Cierre extraordinario")
}

data class ChatDayScheduleConfig(
    val enabled: Boolean = true,
    val openMinute: Int = 7 * 60,   // 07:00 a. m.
    val closeMinute: Int = 22 * 60  // 10:00 p. m.
)

fun defaultWeekChatSchedule(): Map<String, ChatDayScheduleConfig> =
    (1..7).associate { it.toString() to ChatDayScheduleConfig() }

data class FamilyChatConfig(
    val familyId: String = "",
    val familyName: String = "",
    val groupDescription: String = "",
    val photoUrl: String = "",
    val adminOnly: Boolean = false,
    val chatPausedByAdmin: Boolean = false,
    val disappearingDurationSeconds: Long = 0L,
    val allowMemberPin: Boolean = false,
    val allowMemberUnpin: Boolean = false,
    val allowMemberEditGroupInfo: Boolean = false,
    val allowMemberManageParticipants: Boolean = false,
    val allowMemberChangeGroupPhoto: Boolean = false,
    val allowMemberManageStarred: Boolean = false,
    val allowMemberPolls: Boolean = true,
    val allowMemberAllMention: Boolean = true,
    val allowAdminReadInspection: Boolean = true,
    val lastMessageText: String = "",
    val lastMessageAt: Long = 0L,
    val lastMessageSenderName: String = "",
    val updatedAt: Long = 0L,
    // Programacion automatica y control manual de apertura/cierre
    val autoScheduleEnabled: Boolean = false,
    val autoSchedulePaused: Boolean = false,
    val scheduleTimeZone: String = "America/Santo_Domingo",
    val scheduleTimezoneOffsetMinutes: Int = -240,
    val closedWritePolicy: String = ChatClosedWritePolicy.NO_ONE.name,
    val daySchedules: Map<String, ChatDayScheduleConfig> = defaultWeekChatSchedule(),
    val manualOverrideMode: String = ChatManualOverrideMode.NONE.name,
    val manualOverrideUntilMillis: Long? = null,
    val manualOverrideReason: String = "",
    val manualOverrideByUid: String = "",
    val manualOverrideByName: String = "",
    val manualOverrideAtMillis: Long = 0L,
    val effectiveChatOpen: Boolean = true,
    val lastTransitionEventKey: String = "",
    val lastTransitionType: String = "",
    val lastTransitionAtMillis: Long = 0L
)

data class ChatUserPrefs(
    val uid: String = "",
    val familyId: String = "",
    val mutedUntilMillis: Long = 0L,
    val mutedIndefinite: Boolean = false,
    val archived: Boolean = false,
    val archivedAt: Long = 0L,
    val keepArchivedOnNewMessage: Boolean = true,
    val pinned: Boolean = false,
    val pinnedAt: Long = 0L,
    val markedUnread: Boolean = false,
    val markedUnreadAt: Long = 0L,
    val readReceiptsEnabled: Boolean = true,
    val lastReadAt: Long = 0L,
    val notifyOnChatOpen: Boolean = true,
    val notifyOnChatClose: Boolean = true,
    val notifyOnScheduleChange: Boolean = true,
    val notifyOnExtraordinaryOpen: Boolean = true,
    val notifyOnExtraordinaryClose: Boolean = true,
    val wallpaperType: String = ChatWallpaperType.DEFAULT.name,
    val wallpaperValue: String = "",
    val wallpaperThumbnailUrl: String = "",
    val wallpaperTitle: String = "",
    val wallpaperAuthor: String = "",
    val wallpaperLicense: String = "",
    val wallpaperSource: String = "",
    val wallpaperLandingUrl: String = ""
)

data class ChatClearMarker(
    val userId: String = "",
    val familyId: String = "",
    val clearedAt: Long = 0L,
    val lastClearedMessageId: String = "",
    val createdAtServerMillis: Long = 0L
)

data class ChatScheduleEvaluation(
    val isOpen: Boolean = true,
    val autoScheduleEnabled: Boolean = false,
    val autoSchedulePaused: Boolean = false,
    val manualOverride: ChatManualOverrideMode = ChatManualOverrideMode.NONE,
    val manualOverrideActive: Boolean = false,
    val manualOverrideUntilMillis: Long? = null,
    val manualOverrideByName: String = "",
    val closedWritePolicy: ChatClosedWritePolicy = ChatClosedWritePolicy.NO_ONE,
    val timeZoneId: String = "America/Santo_Domingo",
    val timezoneOffsetMinutes: Int = -240,
    val todayWindowLabel: String = "Todo el día",
    val nextOpenEpochMillis: Long? = null,
    val nextCloseEpochMillis: Long? = null,
    val nextOpenDisplay: String = "",
    val nextCloseDisplay: String = "",
    val statusHeadline: String = "CHAT ABIERTO",
    val closedNotice: String = "",
    val transitionEventKey: String = ""
)

enum class PresenceStatus(val label: String, val priority: Int) {
    ONLINE("En línea", 0),
    AWAY("Ausente", 1),
    RECENTLY_ACTIVE("Activo recientemente", 2),
    OFFLINE("Desconectado", 3)
}

enum class PresenceVisibilityMode(val label: String, val description: String) {
    ALL_FAMILIES(
        "Todos los integrantes de mis familias",
        "Muestra tu estado en línea mientras estés utilizando MEDFAMILY."
    ),
    CHAT_ONLY(
        "Solo cuando estoy utilizando el chat",
        "Solo muestra que estás en línea mientras tengas abierto el chat familiar."
    ),
    HIDDEN(
        "Ocultar mi estado en línea",
        "Nadie verá si estás en línea ni tu última hora de conexión."
    )
}

data class PresenceSessionEntry(
    val sessionId: String = "",
    val platform: String = "ANDROID",
    val inChat: Boolean = false,
    val activeFamilyId: String = "",
    val lastHeartbeatMillis: Long = 0L,
    val lastInteractionMillis: Long = 0L,
    val expiresAtMillis: Long = 0L
)

data class FamilyMemberPresenceDoc(
    val uid: String = "",
    val familyId: String = "",
    val visibilityMode: String = PresenceVisibilityMode.ALL_FAMILIES.name,
    val awayThresholdMillis: Long = 5 * 60_000L,
    val sessions: Map<String, PresenceSessionEntry> = emptyMap(),
    val lastDisconnectedAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val isTyping: Boolean = false,
    val typingUpdatedAtMillis: Long = 0L,
    val typingExpiresAtMillis: Long = 0L
)

data class TypingMemberEntry(
    val uid: String = "",
    val displayName: String = "",
    val expiresAtMillis: Long = 0L
)

data class FamilyTypingSummary(
    val familyId: String = "",
    val typingMembers: List<TypingMemberEntry> = emptyList(),
    val baseLabel: String = "",
    val fullLabel: String = "",
    val earliestExpiryMillis: Long = 0L
) {
    val isAnyoneTyping: Boolean get() = typingMembers.isNotEmpty()
}

data class ResolvedMemberPresence(
    val uid: String,
    val displayName: String,
    val username: String = "",
    val userForAvatar: User? = null,
    val memberRole: String = "cuidador",
    val status: PresenceStatus = PresenceStatus.OFFLINE,
    val lastSeenAtMillis: Long = 0L,
    val lastSeenDisplay: String = "",
    val activeSessionCount: Int = 0,
    val isHiddenByPrivacy: Boolean = false
)

data class FamilyPresenceSummary(
    val familyId: String = "",
    val onlineCount: Int = 0,
    val activeOnlineCount: Int = 0,
    val totalMembersCount: Int = 0,
    val connectedMembers: List<ResolvedMemberPresence> = emptyList(),
    val disconnectedMembers: List<ResolvedMemberPresence> = emptyList()
)

data class ChatMessageEditEntry(
    val previousText: String = "",
    val editedAt: Long = 0L,
    val editedByUid: String = ""
)

data class ChatPollOption(
    val optionId: String = "",
    val text: String = "",
    val voterUids: List<String> = emptyList()
)

data class ChatPoll(
    val question: String = "",
    val options: List<ChatPollOption> = emptyList(),
    val allowMultiple: Boolean = false,
    val anonymous: Boolean = false,
    val closesAt: Long? = null,
    val closed: Boolean = false
)

data class ChatMessage(
    val messageId: String = "",
    val familyId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val senderRole: String = "cuidador",
    val type: String = ChatMessageType.TEXT.name,
    val text: String = "",
    val mediaUrl: String = "",
    val mediaThumbnailUrl: String = "",
    val mediaTitle: String = "",
    val createdAt: Long = 0L,
    @com.google.firebase.firestore.ServerTimestamp
    val createdAtServer: com.google.firebase.Timestamp? = null,
    val dateKey: String = "",
    val temporary: Boolean = false,
    val ttlSeconds: Long = 0L,
    val expiresAt: Long? = null,
    val replyToMessageId: String = "",
    val replyToSenderName: String = "",
    val replyToPreview: String = "",
    val replyToType: String = "",
    val mentionedUserIds: List<String> = emptyList(),
    val mentionAll: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    val pinned: Boolean = false,
    val pinnedByUid: String = "",
    val pinnedByName: String = "",
    val pinnedAt: Long = 0L,
    val pinMode: String = ChatPinMode.PERMANENT.name,
    val pinDurationSeconds: Long = 0L,
    val pinExpiresAt: Long? = null,
    val starred: Boolean = false,
    val starredByUid: String = "",
    val starredByName: String = "",
    val starredAt: Long = 0L,
    val edited: Boolean = false,
    val editedAt: Long = 0L,
    val editHistory: List<ChatMessageEditEntry> = emptyList(),
    val deletedForAll: Boolean = false,
    val deletedByUid: String = "",
    val deletedByName: String = "",
    val deletedByRole: String = "", // "AUTHOR" | "ADMIN" | ""
    val deletedReason: String = "",
    val deletedAt: Long = 0L,
    val poll: ChatPoll? = null,
    val recipientIds: List<String> = emptyList(),
    val deliveredTo: Map<String, Long> = emptyMap(),
    val readBy: Map<String, Long> = emptyMap(),
    val mentionReadBy: Map<String, Long> = emptyMap(),
    val forwarded: Boolean = false,
    val forwardedFromFamilyId: String = "",
    val linkPreviewUrl: String = "",
    val linkPreviewTitle: String = "",
    val linkPreviewDescription: String = "",
    val linkPreviewThumbnailUrl: String = "",
    val linkPreviewPlatform: String = "",
    val linkPreviewEmbedUrl: String = "",
    val scheduledSourceId: String = "",
    val systemAction: String = "",
    val systemEventKey: String = "",
    val systemTargetMessageId: String = "",
    @get:com.google.firebase.firestore.Exclude
    val isLocalPending: Boolean = false
)

data class ChatMessageReceiptSummary(
    val totalRecipients: Int = 0,
    val deliveredCount: Int = 0,
    val readCount: Int = 0,
    val pendingReadCount: Int = 0,
    val deliveredEntries: List<Pair<String, Long>> = emptyList(),
    val readEntries: List<Pair<String, Long>> = emptyList(),
    val pendingReadUids: List<String> = emptyList(),
    val pendingDeliveryUids: List<String> = emptyList(),
    val status: MessageReadStatus = MessageReadStatus.SENT
)

data class ScheduledChatMessage(
    val scheduledId: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val scheduledAtMillis: Long = 0L,
    val scheduledDate: String = "",
    val scheduledTime: String = "",
    val status: String = "PENDIENTE",
    val executedAtMillis: Long = 0L,
    val executedDateTimeDisplay: String = "",
    val errorMessage: String = "",
    val deferredByClosure: Boolean = false,
    val originalScheduledAtMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMediaItem(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val thumbnailUrl: String = "",
    val kind: ChatMessageType = ChatMessageType.IMAGE,
    val source: String = "",
    val usedAt: Long = 0L,
    val sourceMessageId: String = "",
    val metadata: String = ""
)

data class ChatMediaPack(
    val packId: String = "",
    val name: String = "",
    val category: String = "", // MediaPickerCategory.name: STICKERS | GIFS | IMAGES | VIDEOS
    val items: List<ChatMediaItem> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class ChatMediaPreferences(
    val recents: List<ChatMediaItem> = emptyList(),
    val favorites: List<ChatMediaItem> = emptyList(),
    val packs: List<ChatMediaPack> = emptyList(),
    val updatedAt: Long = 0L
)

data class ChatTimelineEntry(
    val key: String,
    val dateHeader: String? = null,
    val message: ChatMessage? = null
)

data class FamilyChatThreadSummary(
    val family: Family = Family(),
    val config: FamilyChatConfig = FamilyChatConfig(),
    val userPrefs: ChatUserPrefs = ChatUserPrefs(),
    val membersCount: Int = 0,
    val myProfileLabel: String = "",
    @get:com.google.firebase.firestore.Exclude
    val myProfile: FamilyPermissionProfile? = null,
    val isAdmin: Boolean = false,
    val canParticipate: Boolean = true,
    val lastMessageText: String = "",
    @get:com.google.firebase.firestore.Exclude
    val lastMessageType: String = "",
    @get:com.google.firebase.firestore.Exclude
    val lastMessageMediaTitle: String = "",
    @get:com.google.firebase.firestore.Exclude
    val lastMessageSystemMessage: ChatMessage? = null,
    val lastMessageSenderName: String = "",
    val lastMessageAt: Long = 0L,
    val unreadCount: Int = 0,
    val unreadDirectMentionsCount: Int = 0,
    val unreadAllMentionsCount: Int = 0,
    val isPinnedOrActiveWorkspace: Boolean = false,
    val onlineMembersCount: Int = 0,
    val memberNames: List<String> = emptyList(),
    @get:com.google.firebase.firestore.Exclude
    val typingSummary: FamilyTypingSummary = FamilyTypingSummary()
) {
    val hasUnreadMentions: Boolean
        get() = unreadDirectMentionsCount > 0 || unreadAllMentionsCount > 0
}

data class GlobalChatMessageHit(
    val familyId: String,
    val familyName: String,
    val message: ChatMessage,
    val snippet: String,
    val isArchived: Boolean = false
)
