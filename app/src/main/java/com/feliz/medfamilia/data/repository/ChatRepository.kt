package com.feliz.medfamilia.data.repository

import android.content.Context
import android.util.Log
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.ChatClearMarker
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatManualOverrideMode
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageEditEntry
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.ScheduledChatMessage
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatOnlineLinkParser
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatScheduleEvaluator
import com.feliz.medfamilia.util.ChatSystemEventPolicy
import com.feliz.medfamilia.util.ChatUrlValidator
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.ChatWallpaperOption
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.TypingIndicatorPolicy
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ManualChatControlAction {
    OPEN_MANUAL,
    CLOSE_MANUAL,
    EXTRAORDINARY_OPEN,
    EXTRAORDINARY_CLOSE,
    PAUSE_SCHEDULE,
    RESUME_SCHEDULE,
    RETURN_TO_AUTO
}

class ChatRepository(
    private val mainRepo: FirebaseRepository = FirebaseRepository()
) {
    private val db = FirebaseFirestore.getInstance()

    private fun chatDoc(familyId: String) = db.collection("family_chats").document(familyId)
    private fun messagesCol(familyId: String) = chatDoc(familyId).collection("messages")
    private fun prefsDoc(familyId: String, uid: String) = chatDoc(familyId).collection("user_prefs").document(uid)
    private fun hiddenMessagesCol(familyId: String, uid: String) = prefsDoc(familyId, uid).collection("hidden_messages")
    private fun clearMarkerDoc(familyId: String, uid: String) =
        prefsDoc(familyId, uid).collection("private_state").document("clear_marker")
    private fun scheduledCol(familyId: String) = chatDoc(familyId).collection("scheduled_messages")

    private fun parseClearMarker(snap: DocumentSnapshot?, familyId: String, uid: String): ChatClearMarker? {
        if (snap == null || !snap.exists()) return null
        val clearedAt = snap.getLong("clearedAt") ?: 0L
        if (clearedAt <= 0L) return null
        return ChatClearMarker(
            userId = snap.getString("userId").orEmpty().ifBlank { uid },
            familyId = snap.getString("familyId").orEmpty().ifBlank { familyId },
            clearedAt = clearedAt,
            lastClearedMessageId = snap.getString("lastClearedMessageId").orEmpty(),
            createdAtServerMillis = snap.getTimestamp("createdAtServer")?.toDate()?.time ?: 0L
        )
    }

    suspend fun getChatClearMarker(familyId: String, uid: String): ChatClearMarker? {
        if (familyId.isBlank() || uid.isBlank()) return null
        return runCatching {
            parseClearMarker(clearMarkerDoc(familyId, uid).get().await(), familyId, uid)
        }.getOrNull()
    }

    fun listenChatClearMarker(
        familyId: String,
        uid: String,
        onMarker: (ChatClearMarker?) -> Unit
    ): ListenerRegistration {
        if (familyId.isBlank() || uid.isBlank()) return ListenerRegistration { }
        return clearMarkerDoc(familyId, uid).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenChatClearMarker error for $familyId: ${err.message}")
                return@addSnapshotListener
            }
            onMarker(parseClearMarker(snap, familyId, uid))
        }
    }

    suspend fun clearChatForMe(
        family: Family,
        member: FamilyMember?,
        latestKnownMessage: ChatMessage? = null
    ): Result<ChatClearMarker> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canAccessChat(family, member, uid)) {
            return Result.failure(SecurityException("No perteneces a este chat familiar."))
        }
        return try {
            val now = System.currentTimeMillis()
            val latestMsg = latestKnownMessage ?: runCatching {
                messagesCol(family.familyId)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(1L)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                    ?.let { doc -> doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id) }
            }.getOrNull()

            val markerRef = clearMarkerDoc(family.familyId, uid)
            val savedMarker = db.runTransaction { tx ->
                val prevSnap = tx.get(markerRef)
                val prevClearedAt = prevSnap.getLong("clearedAt") ?: 0L
                val clearedAt = ChatPolicies.computeMonotonicClearedAt(
                    existingClearedAt = prevClearedAt,
                    latestMessageTimestamp = latestMsg?.createdAt ?: 0L,
                    nowMillis = now
                )
                val lastMsgId = latestMsg?.messageId.orEmpty()
                    .ifBlank { prevSnap.getString("lastClearedMessageId").orEmpty() }
                val payload = mapOf(
                    "userId" to uid,
                    "familyId" to family.familyId,
                    "clearedAt" to clearedAt,
                    "lastClearedMessageId" to lastMsgId,
                    "createdAtServer" to FieldValue.serverTimestamp()
                )
                tx.set(markerRef, payload, SetOptions.merge())
                ChatClearMarker(
                    userId = uid,
                    familyId = family.familyId,
                    clearedAt = clearedAt,
                    lastClearedMessageId = lastMsgId,
                    createdAtServerMillis = clearedAt
                )
            }.await()

            runCatching {
                prefsDoc(family.familyId, uid).set(
                    mapOf(
                        "uid" to uid,
                        "familyId" to family.familyId,
                        "lastReadAt" to savedMarker.clearedAt,
                        "markedUnread" to false,
                        "markedUnreadAt" to 0L
                    ),
                    SetOptions.merge()
                ).await()
            }
            Result.success(savedMarker)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCurrentUserId(): String? = mainRepo.getCurrentUserId()

    suspend fun getAuthorizedFamilies(): List<Family> = mainRepo.getAuthorizedFamiliesForChat()

    suspend fun loadFamilyChatSummaries(families: List<Family>): List<FamilyChatThreadSummary> {
        val uid = mainRepo.getCurrentUserId() ?: return emptyList()
        if (families.isEmpty()) return emptyList()
        val activeWorkspaceFid = runCatching { mainRepo.getUser(uid)?.familyId.orEmpty() }.getOrDefault("")
        val now = System.currentTimeMillis()
        return coroutineScope {
            families.map { family ->
                async {
                    val fid = family.familyId
                    val cfg = runCatching {
                        chatDoc(fid).get().await().toObject(FamilyChatConfig::class.java)
                            ?.copy(familyId = fid, familyName = family.name)
                    }.getOrNull() ?: FamilyChatConfig(familyId = fid, familyName = family.name)

                    val prefs = runCatching {
                        prefsDoc(fid, uid).get().await().toObject(ChatUserPrefs::class.java)
                            ?.copy(uid = uid, familyId = fid)
                    }.getOrNull() ?: ChatUserPrefs(uid = uid, familyId = fid, readReceiptsEnabled = true)

                    val members = runCatching { mainRepo.getFamilyMembers(fid) }.getOrDefault(emptyList())
                    val myMember = members.firstOrNull { it.uid == uid }
                    val permCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, myMember, now)

                    val hiddenIds = runCatching {
                        hiddenMessagesCol(fid, uid).get().await().documents.map { it.id }.toSet()
                    }.getOrDefault(emptySet())
                    val clearMarker = getChatClearMarker(fid, uid)

                    val recentMsgs = runCatching {
                        messagesCol(fid)
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(35L)
                            .get()
                            .await()
                            .documents
                            .mapNotNull { it.toObject(ChatMessage::class.java)?.copy(messageId = it.id) }
                    }.getOrDefault(emptyList())

                    val (unreadDirectMentions, unreadAllMentions) = ChatPolicies.computeUnreadMentionsBreakdown(
                        messages = recentMsgs,
                        uid = uid,
                        hiddenIds = hiddenIds,
                        nowMillis = now,
                        clearedAt = clearMarker?.clearedAt ?: 0L,
                        lastClearedMessageId = clearMarker?.lastClearedMessageId.orEmpty()
                    )

                    val latestOverall = recentMsgs.firstOrNull { !it.deletedForAll && !ChatPolicies.isMessageExpired(it, now) }
                    val latestVisible = recentMsgs.firstOrNull {
                        !it.deletedForAll &&
                            !ChatPolicies.isMessageExpired(it, now) &&
                            it.messageId !in hiddenIds &&
                            !ChatPolicies.isClearedForUser(it, clearMarker)
                    }
                    val latestWasHiddenForUser = (latestOverall != null &&
                        (latestOverall.messageId in hiddenIds || ChatPolicies.isClearedForUser(latestOverall, clearMarker))) ||
                        (clearMarker != null && clearMarker.clearedAt > 0L && cfg.lastMessageAt <= clearMarker.clearedAt)
                    val useCfgText = !latestWasHiddenForUser && cfg.lastMessageText.isNotBlank()
                    val previewText = when {
                        useCfgText -> cfg.lastMessageText
                        latestVisible == null -> ""
                        latestVisible.type == ChatMessageType.GIF.name -> "Envió un GIF"
                        latestVisible.type == ChatMessageType.STICKER.name -> "Envió un sticker"
                        latestVisible.type == ChatMessageType.IMAGE.name -> "Compartió una imagen"
                        latestVisible.type == ChatMessageType.VIDEO.name -> "Compartió un video"
                        latestVisible.type == ChatMessageType.AUDIO.name -> "Envió un audio"
                        latestVisible.type == ChatMessageType.FILE.name -> "Adjuntó: ${latestVisible.mediaTitle.ifBlank { "Archivo" }}"
                        latestVisible.type == ChatMessageType.POLL.name -> "Encuesta: ${latestVisible.poll?.question.orEmpty()}"
                        else -> latestVisible.text
                    }.take(100)
                    val resolvedSummaryType = when {
                        !useCfgText && latestVisible != null -> latestVisible.type
                        useCfgText && latestVisible != null && !ChatPolicies.isSystemEvent(latestVisible) && latestVisible.createdAt >= cfg.lastMessageAt -> latestVisible.type
                        else -> ""
                    }
                    val resolvedSummaryMediaTitle = if (resolvedSummaryType.isNotBlank()) latestVisible?.mediaTitle.orEmpty() else ""
                    val resolvedSummarySystemMsg = if (!useCfgText && latestVisible != null && ChatPolicies.isSystemEvent(latestVisible)) latestVisible else null
                    val lastAt = if (latestWasHiddenForUser) (latestVisible?.createdAt ?: 0L)
                    else maxOf(cfg.lastMessageAt, latestVisible?.createdAt ?: 0L)
                    val lastSender = if (latestWasHiddenForUser) latestVisible?.senderName.orEmpty()
                    else cfg.lastMessageSenderName.ifBlank { latestVisible?.senderName.orEmpty() }

                    val unread = recentMsgs.count { msg ->
                        !msg.deletedForAll &&
                            !ChatPolicies.isMessageExpired(msg, now) &&
                            msg.messageId !in hiddenIds &&
                            !ChatPolicies.isClearedForUser(msg, clearMarker) &&
                            msg.senderId != uid &&
                            msg.createdAt > prefs.lastReadAt
                    }

                    // Registrar entrega silenciosa en dispositivos que reciben la conversacion (sin marcar como leido)
                    recentMsgs
                        .filter { msg ->
                            msg.senderId != uid &&
                                !msg.deletedForAll &&
                                !ChatPolicies.isSystemEvent(msg) &&
                                !ChatPolicies.isMessageExpired(msg, now) &&
                                !ChatPolicies.isClearedForUser(msg, clearMarker) &&
                                uid !in msg.deliveredTo
                        }
                        .take(15)
                        .forEach { msg ->
                            runCatching {
                                messagesCol(fid).document(msg.messageId)
                                    .update("deliveredTo.$uid", now)
                                    .await()
                            }
                        }

                    FamilyChatThreadSummary(
                        family = family,
                        config = cfg,
                        userPrefs = prefs,
                        membersCount = maxOf(members.size, family.activeMemberCount),
                        myProfileLabel = permCtx.profile.label,
                        myProfile = permCtx.profile,
                        isAdmin = ChatPolicies.isAdmin(family, myMember, uid),
                        canParticipate = permCtx.isPrimaryAdmin || (!permCtx.isSuspended && permCtx.permissions.chatParticipate),
                        lastMessageText = previewText,
                        lastMessageType = resolvedSummaryType,
                        lastMessageMediaTitle = resolvedSummaryMediaTitle,
                        lastMessageSystemMessage = resolvedSummarySystemMsg,
                        lastMessageSenderName = lastSender,
                        lastMessageAt = lastAt,
                        unreadCount = unread,
                        unreadDirectMentionsCount = unreadDirectMentions,
                        unreadAllMentionsCount = unreadAllMentions,
                        isPinnedOrActiveWorkspace = fid == activeWorkspaceFid,
                        memberNames = members.mapNotNull { m -> m.name.trim().takeIf { it.isNotBlank() } }.distinct()
                    )
                }
            }.awaitAll().let { ChatPolicies.sortDirectorySummaries(it) }
        }
    }

    fun listenFamilyChatConfigs(
        familyIds: List<String>,
        uid: String = "",
        onAnyChanged: () -> Unit
    ): List<ListenerRegistration> {
        val uniqueIds = familyIds.filter { it.isNotBlank() }.distinct()
        val regs = mutableListOf<ListenerRegistration>()
        uniqueIds.forEach { fid ->
            regs += chatDoc(fid).addSnapshotListener { _, err ->
                if (err == null) onAnyChanged()
            }
            if (uid.isNotBlank()) {
                regs += prefsDoc(fid, uid).addSnapshotListener { _, err ->
                    if (err == null) onAnyChanged()
                }
                regs += clearMarkerDoc(fid, uid).addSnapshotListener { _, err ->
                    if (err == null) onAnyChanged()
                }
            }
        }
        return regs
    }

    suspend fun setConversationArchived(
        familyId: String,
        archived: Boolean,
        keepArchivedOnNewMessage: Boolean = true
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (familyId.isBlank()) return Result.failure(IllegalArgumentException("Familia inválida"))
        val now = System.currentTimeMillis()
        return try {
            prefsDoc(familyId, uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "archived" to archived,
                    "archivedAt" to if (archived) now else 0L,
                    "keepArchivedOnNewMessage" to keepArchivedOnNewMessage
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setConversationPinned(
        familyId: String,
        pinned: Boolean
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (familyId.isBlank()) return Result.failure(IllegalArgumentException("Familia inválida"))
        val now = System.currentTimeMillis()
        return try {
            prefsDoc(familyId, uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "pinned" to pinned,
                    "pinnedAt" to if (pinned) now else 0L
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setConversationMuted(
        familyId: String,
        durationMillis: Long?,
        indefinite: Boolean
    ): Result<Long> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (familyId.isBlank()) return Result.failure(IllegalArgumentException("Familia inválida"))
        val until = when {
            indefinite -> 0L
            durationMillis != null && durationMillis > 0L -> System.currentTimeMillis() + durationMillis
            else -> 0L
        }
        return try {
            prefsDoc(familyId, uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "mutedIndefinite" to indefinite,
                    "mutedUntilMillis" to until
                ),
                SetOptions.merge()
            ).await()
            Result.success(until)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setConversationReadState(
        familyId: String,
        markAsRead: Boolean,
        latestMessageTimestamp: Long = 0L
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (familyId.isBlank()) return Result.failure(IllegalArgumentException("Familia inválida"))
        val now = System.currentTimeMillis()
        val payload = if (markAsRead) {
            mapOf(
                "uid" to uid,
                "familyId" to familyId,
                "lastReadAt" to maxOf(now, latestMessageTimestamp),
                "markedUnread" to false,
                "markedUnreadAt" to 0L
            )
        } else {
            mapOf(
                "uid" to uid,
                "familyId" to familyId,
                "markedUnread" to true,
                "markedUnreadAt" to now
            )
        }
        return try {
            prefsDoc(familyId, uid).set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(
        familyId: String,
        uid: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (familyId.isBlank() || uid.isBlank()) return
        runCatching {
            prefsDoc(familyId, uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "lastReadAt" to timestampMillis,
                    "markedUnread" to false,
                    "markedUnreadAt" to 0L
                ),
                SetOptions.merge()
            ).await()
        }
    }

    suspend fun getMembersWithProfiles(familyId: String): Pair<List<FamilyMember>, Map<String, User>> {
        val members = mainRepo.getFamilyMembers(familyId)
        val users = mutableMapOf<String, User>()
        for (m in members) {
            if (m.uid.isBlank()) continue
            mainRepo.getUser(m.uid)?.let { parsed ->
                users[m.uid] = parsed.copy(userId = parsed.userId.ifBlank { m.uid })
            }
        }
        return members to users
    }

    fun listenMemberProfiles(
        userIds: List<String>,
        onProfilesUpdated: (Map<String, User>) -> Unit
    ): List<ListenerRegistration> {
        val cleanIds = userIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return emptyList()
        return cleanIds.chunked(10).map { chunk ->
            db.collection("users")
                .whereIn(FieldPath.documentId(), chunk)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w("ChatRepo", "listenMemberProfiles error: ${err.message}")
                        return@addSnapshotListener
                    }
                    val updated = mutableMapOf<String, User>()
                    snap?.documents?.forEach { doc ->
                        val uid = doc.id.trim()
                        val parsed = doc.toObject(User::class.java)?.let { u ->
                            u.copy(userId = u.userId.ifBlank { uid })
                        }
                        if (parsed != null && uid.isNotEmpty()) {
                            updated[uid] = parsed
                            FirebaseRepository.invalidateUserNameCache(uid)
                        }
                    }
                    if (updated.isNotEmpty()) {
                        onProfilesUpdated(updated)
                    }
                }
        }
    }

    suspend fun ensureChatExists(family: Family) {
        val uid = mainRepo.getCurrentUserId() ?: return
        val existing = runCatching { chatDoc(family.familyId).get().await() }.getOrNull() ?: return
        if (!existing.exists()) {
            val initial = FamilyChatConfig(
                familyId = family.familyId,
                familyName = family.name,
                updatedAt = System.currentTimeMillis()
            )
            // Usar creacion pura (sin merge sobre documentos existentes) para no infringir la regla update de miembros no administradores.
            runCatching { chatDoc(family.familyId).set(initial).await() }
                .onFailure { Log.w("ChatRepo", "ensureChatExists create failed for $uid: ${it.message}") }
        }
    }

    fun listenChatConfig(
        familyId: String,
        fallbackName: String,
        onConfig: (FamilyChatConfig) -> Unit
    ): ListenerRegistration {
        return chatDoc(familyId).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenChatConfig error", err)
                return@addSnapshotListener
            }
            val cfg = snap?.toObject(FamilyChatConfig::class.java)
                ?.copy(familyId = familyId, familyName = snap.getString("familyName")?.ifBlank { fallbackName } ?: fallbackName)
                ?: FamilyChatConfig(familyId = familyId, familyName = fallbackName)
            onConfig(cfg)
        }
    }

    fun listenUserPrefs(
        familyId: String,
        uid: String,
        onPrefs: (ChatUserPrefs) -> Unit
    ): ListenerRegistration {
        return prefsDoc(familyId, uid).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenUserPrefs error", err)
                return@addSnapshotListener
            }
            val prefs = snap?.toObject(ChatUserPrefs::class.java)
                ?.copy(uid = uid, familyId = familyId)
                ?: ChatUserPrefs(uid = uid, familyId = familyId, readReceiptsEnabled = true)
            onPrefs(prefs)
        }
    }

    fun listenHiddenMessageIds(
        familyId: String,
        uid: String,
        onHiddenIds: (Set<String>) -> Unit
    ): ListenerRegistration {
        if (familyId.isBlank() || uid.isBlank()) return ListenerRegistration { }
        return hiddenMessagesCol(familyId, uid).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenHiddenMessageIds error", err)
                return@addSnapshotListener
            }
            val ids = snap?.documents?.map { it.id }?.toSet().orEmpty()
            onHiddenIds(ids)
        }
    }

    suspend fun hideMessageForMe(
        family: Family,
        member: FamilyMember?,
        messageId: String
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canDeleteForMe(family, member, uid)) {
            return Result.failure(SecurityException("No perteneces a este chat familiar."))
        }
        return try {
            hiddenMessagesCol(family.familyId, uid).document(messageId).set(
                mapOf(
                    "messageId" to messageId,
                    "familyId" to family.familyId,
                    "uid" to uid,
                    "hiddenAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listenLatestMessages(
        familyId: String,
        pageSize: Int,
        onMessages: (List<ChatMessage>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration {
        return messagesCol(familyId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(pageSize.toLong())
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    onError(err.message ?: "Error de sincronización del chat")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
                }?.sortedBy { it.createdAt } ?: emptyList()
                onMessages(list)
            }
    }

    fun listenPinnedMessages(
        familyId: String,
        onPinned: (List<ChatMessage>) -> Unit,
        onExpiredPinsDetected: (List<ChatMessage>) -> Unit = {}
    ): ListenerRegistration {
        return messagesCol(familyId)
            .whereEqualTo("pinned", true)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                val allPinnedDocs = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
                }.orEmpty()
                val expiredPins = allPinnedDocs.filter { ChatPolicies.isPinExpired(it, now) }
                if (expiredPins.isNotEmpty()) {
                    onExpiredPinsDetected(expiredPins)
                }
                val activePinned = allPinnedDocs
                    .filter { ChatPolicies.isActivelyPinned(it, now) }
                    .sortedByDescending { it.pinnedAt }
                onPinned(activePinned)
            }
    }

    fun listenStarredMessages(
        familyId: String,
        onStarred: (List<ChatMessage>) -> Unit
    ): ListenerRegistration {
        return messagesCol(familyId)
            .whereEqualTo("starred", true)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                val activeStarred = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
                }.orEmpty()
                    .filter { !it.deletedForAll && !ChatPolicies.isMessageExpired(it, now) }
                    .sortedByDescending { it.starredAt }
                onStarred(activeStarred)
            }
    }

    fun listenFamilyPresence(
        familyId: String,
        onPresence: (Map<String, FamilyMemberPresenceDoc>) -> Unit
    ): ListenerRegistration {
        return chatDoc(familyId).collection("presence")
            .whereIn(
                "visibilityMode",
                listOf(PresenceVisibilityMode.ALL_FAMILIES.name, PresenceVisibilityMode.CHAT_ONLY.name)
            )
            .addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenFamilyPresence error for $familyId: ${err.message}")
                return@addSnapshotListener
            }
            val map = snap?.documents?.mapNotNull { doc ->
                val parsed = doc.toObject(FamilyMemberPresenceDoc::class.java)?.copy(
                    uid = doc.id,
                    familyId = familyId
                )
                if (parsed != null) doc.id to parsed else null
            }?.toMap().orEmpty()
            onPresence(map)
        }
    }

    /**
     * Publica o limpia el estado efímero de escritura dentro de presence/{uid}.
     * No modifica mensajes, resúmenes, notificaciones ni auditoría.
     */
    suspend fun updateTypingState(
        familyId: String,
        uid: String,
        isTyping: Boolean,
        visibilityMode: PresenceVisibilityMode,
        awayThresholdMillis: Long
    ) {
        if (familyId.isBlank() || uid.isBlank()) return
        if (isTyping && visibilityMode == PresenceVisibilityMode.HIDDEN) return
        val now = System.currentTimeMillis()
        val expiresAt = if (isTyping) now + TypingIndicatorPolicy.TYPING_LEASE_TTL_MS else 0L
        val docRef = chatDoc(familyId).collection("presence").document(uid)
        val payload = mapOf(
            "uid" to uid,
            "familyId" to familyId,
            "visibilityMode" to visibilityMode.name,
            "awayThresholdMillis" to awayThresholdMillis.coerceIn(60_000L, 60L * 60_000L),
            "isTyping" to isTyping,
            "typingUpdatedAtMillis" to now,
            "typingExpiresAtMillis" to expiresAt,
            "updatedAtMillis" to now
        )
        runCatching {
            val updated = runCatching { docRef.update(payload).await() }
            if (updated.isFailure && isTyping) {
                docRef.set(payload, SetOptions.merge()).await()
            }
        }.onFailure { err ->
            Log.w("ChatRepo", "updateTypingState failed for $familyId (isTyping=$isTyping): ${err.message}")
        }
    }

    fun listenScheduledMessages(
        familyId: String,
        uid: String = "",
        isAdmin: Boolean = false,
        onScheduled: (List<ScheduledChatMessage>) -> Unit
    ): ListenerRegistration {
        val query = when {
            isAdmin -> scheduledCol(familyId)
            uid.isNotBlank() -> scheduledCol(familyId).whereEqualTo("senderId", uid)
            else -> return ListenerRegistration { }
        }
        return query.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w("ChatRepo", "listenScheduledMessages error for $familyId: ${err.message}")
                return@addSnapshotListener
            }
            val items = snap?.documents?.mapNotNull { doc ->
                doc.toObject(ScheduledChatMessage::class.java)?.copy(scheduledId = doc.id)
            }?.sortedBy { it.scheduledAtMillis } ?: emptyList()
            onScheduled(items)
        }
    }

    suspend fun loadOlderMessages(
        familyId: String,
        beforeCreatedAt: Long,
        pageSize: Int = 40,
        afterClearedAt: Long = 0L,
        lastClearedMessageId: String = ""
    ): List<ChatMessage> {
        if (afterClearedAt > 0L && beforeCreatedAt <= afterClearedAt) return emptyList()
        return try {
            var q = messagesCol(familyId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .whereLessThan("createdAt", beforeCreatedAt)
                .limit(pageSize.toLong())
            if (afterClearedAt > 0L) {
                q = q.whereGreaterThan("createdAt", afterClearedAt)
            }
            val snap = q.get().await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
            }.filter {
                !ChatPolicies.isClearedForUser(it, afterClearedAt, lastClearedMessageId)
            }.sortedBy { it.createdAt }
        } catch (e: Exception) {
            Log.e("ChatRepo", "loadOlderMessages failed", e)
            emptyList()
        }
    }

    data class FamilyMessageSearchBatch(
        val familyId: String,
        val messages: List<ChatMessage>,
        val hasMoreOlder: Boolean,
        val oldestTimestamp: Long?
    )

    suspend fun fetchFamilyMessagesBatchForGlobalSearch(
        familyId: String,
        limit: Long = 250L,
        beforeTimestampMillis: Long? = null
    ): FamilyMessageSearchBatch {
        val uid = mainRepo.getCurrentUserId() ?: return FamilyMessageSearchBatch(familyId, emptyList(), false, null)
        return try {
            val hiddenIds = runCatching {
                hiddenMessagesCol(familyId, uid).get().await().documents.map { it.id }.toSet()
            }.getOrDefault(emptySet())
            val clearMarker = getChatClearMarker(familyId, uid)
            var query = messagesCol(familyId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
            if (beforeTimestampMillis != null && beforeTimestampMillis > 0L) {
                query = query.whereLessThan("createdAt", beforeTimestampMillis)
            }
            if (clearMarker != null && clearMarker.clearedAt > 0L) {
                query = query.whereGreaterThan("createdAt", clearMarker.clearedAt)
            }
            val snap = query.get().await()
            val now = System.currentTimeMillis()
            val rawDocs = snap.documents
            val messages = rawDocs.mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
            }.filter { msg ->
                !msg.deletedForAll &&
                    !ChatPolicies.isMessageExpired(msg, now) &&
                    msg.messageId !in hiddenIds &&
                    !ChatPolicies.isClearedForUser(msg, clearMarker) &&
                    !ChatPolicies.isSystemEvent(msg)
            }
            val oldestTs = rawDocs.mapNotNull { it.getLong("createdAt") }.minOrNull()
            FamilyMessageSearchBatch(
                familyId = familyId,
                messages = messages,
                hasMoreOlder = rawDocs.size >= limit,
                oldestTimestamp = oldestTs
            )
        } catch (e: Exception) {
            Log.w("ChatRepo", "fetchFamilyMessagesBatchForGlobalSearch failed for $familyId: ${e.message}")
            FamilyMessageSearchBatch(familyId, emptyList(), false, null)
        }
    }

    suspend fun searchHistoricalMessages(
        familyId: String,
        query: String,
        authorId: String? = null,
        onlyPinned: Boolean = false,
        mentioningUid: String? = null,
        fromDateIso: String? = null,
        toDateIso: String? = null,
        clearedAt: Long = 0L,
        lastClearedMessageId: String = ""
    ): List<ChatMessage> {
        var q = messagesCol(familyId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(400L)
        if (clearedAt > 0L) {
            q = q.whereGreaterThan("createdAt", clearedAt)
        }
        val snap = q.get().await()
        val all = snap.documents.mapNotNull { doc ->
            doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
        }.filter {
            !ChatPolicies.isMessageExpired(it) &&
                !ChatPolicies.isClearedForUser(it, clearedAt, lastClearedMessageId)
        }.sortedBy { it.createdAt }
        return ChatPolicies.searchMessages(
            messages = all,
            query = query,
            authorId = authorId,
            onlyPinned = onlyPinned,
            mentioningUid = mentioningUid,
            fromDateIso = fromDateIso,
            toDateIso = toDateIso
        )
    }

    suspend fun sendMessage(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        type: ChatMessageType,
        text: String,
        mediaUrl: String = "",
        mediaThumbnailUrl: String = "",
        mediaTitle: String = "",
        replyTo: ChatMessage? = null,
        individualTtlSeconds: Long = 0L,
        poll: ChatPoll? = null,
        membersWithProfiles: Pair<List<FamilyMember>, Map<String, User>>,
        explicitMessageId: String = "",
        scheduledSourceId: String = "",
        forwarded: Boolean = false,
        forwardedFromFamilyId: String = "",
        preResolvedVideoPreview: OnlineVideoPreview? = null
    ): Result<ChatMessage> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canSendMessage(family, member, config, uid)) {
            val sched = ChatScheduleEvaluator.evaluate(config)
            val errMsg = if (!sched.isOpen) {
                sched.closedNotice
            } else {
                "Solo los administradores pueden enviar mensajes en este chat en este momento."
            }
            return Result.failure(SecurityException(errMsg))
        }
        if (type == ChatMessageType.POLL && !ChatPolicies.canCreatePoll(family, member, config, uid)) {
            return Result.failure(SecurityException("No tienes permisos para crear encuestas en este chat."))
        }
        if (type in setOf(ChatMessageType.IMAGE, ChatMessageType.GIF, ChatMessageType.STICKER)) {
            ChatUrlValidator.validateMediaUrl(mediaUrl, allowGif = type != ChatMessageType.IMAGE)
                .onFailure { return Result.failure(it) }
        } else if (type in setOf(ChatMessageType.FILE, ChatMessageType.VIDEO, ChatMessageType.AUDIO)) {
            val videoLink = ChatVideoLinkParser.parseVideoUrl(mediaUrl)
            if (type != ChatMessageType.VIDEO || videoLink == null) {
                ChatUrlValidator.validateAttachmentUrl(mediaUrl, isFile = true)
                    .onFailure { return Result.failure(it) }
            }
        }
        val cleanText = text.trim()
        ChatPolicies.validateMessageTextLength(cleanText)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        if (type == ChatMessageType.TEXT && cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Escribe un mensaje."))
        }

        val detectedVideo = preResolvedVideoPreview ?: when {
            type == ChatMessageType.VIDEO && mediaUrl.startsWith("https://", ignoreCase = true) ->
                ChatVideoLinkParser.parseVideoUrl(mediaUrl)?.let { ChatMediaService.resolveOnlineVideoMetadata(it) }
            else -> ChatVideoLinkParser.detectFirstVideoInText(cleanText)?.let {
                ChatMediaService.resolveOnlineVideoMetadata(it)
            }
        }
        val detectedOnlineDoc = if (detectedVideo == null) {
            when {
                type in setOf(ChatMessageType.FILE, ChatMessageType.AUDIO) && mediaUrl.startsWith("https://", ignoreCase = true) ->
                    ChatMediaService.resolveOnlineLinkPreview(mediaUrl)
                        ?: ChatOnlineLinkParser.buildFallbackPreview(mediaUrl)
                type == ChatMessageType.TEXT ->
                    ChatOnlineLinkParser.detectFirstWebLink(cleanText)?.let {
                        ChatMediaService.resolveOnlineLinkPreview(it.url)
                    }
                else -> null
            }
        } else null

        val senderProfile = membersWithProfiles.second[uid]
        val senderName = senderProfile?.nombre?.ifBlank { member?.name.orEmpty() }
            ?: mainRepo.getUserName(uid).ifBlank { "Integrante" }
        val senderUsername = senderProfile?.username.orEmpty()

        val handles = membersWithProfiles.first.map { m ->
            m.uid to (membersWithProfiles.second[m.uid]?.username.orEmpty())
        }
        val allowAll = ChatPolicies.canUseAllMention(family, member, config, uid)
        val (mentionedIds, mentionAll) = ChatPolicies.resolveMentions(cleanText, handles, allowAll)

        val now = System.currentTimeMillis()
        val expiresAt = ChatPolicies.computeExpirationTimestamp(
            individualTtlSeconds = individualTtlSeconds,
            chatDefaultTtlSeconds = config.disappearingDurationSeconds,
            nowMillis = now
        )
        val msgId = explicitMessageId.ifBlank { messagesCol(family.familyId).document().id }
        val dateKey = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString()

        val previewReply = when (replyTo?.type) {
            ChatMessageType.GIF.name -> "GIF"
            ChatMessageType.STICKER.name -> "Sticker"
            ChatMessageType.IMAGE.name -> "Imagen"
            ChatMessageType.VIDEO.name -> "Video: ${replyTo.mediaTitle.ifBlank { "Video" }}"
            ChatMessageType.AUDIO.name -> "Audio: ${replyTo.mediaTitle.ifBlank { "Nota de audio" }}"
            ChatMessageType.FILE.name -> "Archivo: ${replyTo.mediaTitle.ifBlank { "Documento" }}"
            ChatMessageType.POLL.name -> "Encuesta: ${replyTo.poll?.question.orEmpty()}"
            else -> replyTo?.text.orEmpty()
        }.take(90)

        val recipientIds = membersWithProfiles.first
            .map { it.uid }
            .filter { it.isNotBlank() && it != uid }
            .distinct()

        val isImageLike = type in setOf(ChatMessageType.IMAGE, ChatMessageType.GIF, ChatMessageType.STICKER)
        val resolvedMediaTitle = mediaTitle.ifBlank {
            detectedVideo?.title ?: detectedOnlineDoc?.title.orEmpty()
        }
        val resolvedMediaThumb = when {
            mediaThumbnailUrl.isNotBlank() -> mediaThumbnailUrl
            detectedVideo?.thumbnailUrl?.isNotBlank() == true -> detectedVideo.thumbnailUrl
            detectedOnlineDoc?.thumbnailUrl?.isNotBlank() == true -> detectedOnlineDoc.thumbnailUrl
            isImageLike -> mediaUrl
            else -> ""
        }

        val msg = ChatMessage(
            messageId = msgId,
            familyId = family.familyId,
            senderId = uid,
            senderName = senderName,
            senderUsername = senderUsername,
            senderRole = member?.role ?: "cuidador",
            type = type.name,
            text = cleanText,
            mediaUrl = mediaUrl,
            mediaThumbnailUrl = resolvedMediaThumb,
            mediaTitle = resolvedMediaTitle,
            createdAt = now,
            dateKey = dateKey,
            temporary = expiresAt != null,
            ttlSeconds = if (individualTtlSeconds > 0L) individualTtlSeconds else config.disappearingDurationSeconds,
            expiresAt = expiresAt,
            replyToMessageId = replyTo?.messageId.orEmpty(),
            replyToSenderName = replyTo?.senderName.orEmpty(),
            replyToPreview = previewReply,
            replyToType = replyTo?.type.orEmpty(),
            mentionedUserIds = mentionedIds,
            mentionAll = mentionAll,
            poll = poll,
            recipientIds = recipientIds,
            deliveredTo = emptyMap(),
            readBy = emptyMap(),
            mentionReadBy = emptyMap(),
            forwarded = forwarded,
            forwardedFromFamilyId = forwardedFromFamilyId,
            linkPreviewUrl = detectedVideo?.canonicalUrl?.ifBlank { detectedVideo.originalUrl }
                ?: detectedOnlineDoc?.url.orEmpty(),
            linkPreviewTitle = detectedVideo?.title ?: detectedOnlineDoc?.title.orEmpty(),
            linkPreviewDescription = detectedOnlineDoc?.description.orEmpty(),
            linkPreviewThumbnailUrl = detectedVideo?.thumbnailUrl ?: detectedOnlineDoc?.thumbnailUrl.orEmpty(),
            linkPreviewPlatform = detectedVideo?.platform?.name ?: detectedOnlineDoc?.badgeLabel.orEmpty(),
            linkPreviewEmbedUrl = detectedVideo?.embedUrl.orEmpty(),
            scheduledSourceId = scheduledSourceId
        )

        return try {
            messagesCol(family.familyId).document(msgId).set(msg).await()
            val previewText = when (type) {
                ChatMessageType.GIF -> "Envió un GIF"
                ChatMessageType.STICKER -> "Envió un sticker"
                ChatMessageType.IMAGE -> "Compartió una imagen"
                ChatMessageType.VIDEO -> "Compartió un video"
                ChatMessageType.AUDIO -> "Envió un audio"
                ChatMessageType.FILE -> "Adjuntó archivo: ${mediaTitle.ifBlank { "Documento" }}"
                ChatMessageType.POLL -> "Encuesta: ${poll?.question.orEmpty()}"
                else -> cleanText
            }.take(100)
            val summaryUpdates = mapOf(
                "lastMessageText" to previewText,
                "lastMessageAt" to now,
                "lastMessageSenderName" to senderName,
                "updatedAt" to now
            )
            val updated = runCatching { chatDoc(family.familyId).update(summaryUpdates).await() }
            if (updated.isFailure) {
                val existing = runCatching { chatDoc(family.familyId).get().await() }.getOrNull()
                if (existing != null && !existing.exists()) {
                    val initial = FamilyChatConfig(
                        familyId = family.familyId,
                        familyName = family.name,
                        lastMessageText = previewText,
                        lastMessageAt = now,
                        lastMessageSenderName = senderName,
                        updatedAt = now
                    )
                    runCatching { chatDoc(family.familyId).set(initial).await() }
                } else {
                    Log.w("ChatRepo", "sendMessage summary update failed: ${updated.exceptionOrNull()?.message}")
                }
            }
            dispatchChatNotifications(
                family = family,
                msg = msg,
                previewText = previewText,
                members = membersWithProfiles.first
            )
            Result.success(msg)
        } catch (e: Exception) {
            Log.e("ChatRepo", "sendMessage failed", e)
            Result.failure(e)
        }
    }

    suspend fun editMessage(
        family: Family,
        messageId: String,
        newText: String,
        handles: List<Pair<String, String>>,
        allowAllMention: Boolean
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val clean = newText.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("El mensaje no puede quedar vacío."))
        ChatPolicies.validateMessageTextLength(clean)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        return try {
            val now = System.currentTimeMillis()
            val ref = messagesCol(family.familyId).document(messageId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(ChatMessage::class.java)?.copy(messageId = snap.id)
                    ?: throw IllegalStateException("Mensaje no encontrado.")
                if (!ChatPolicies.canEditMessage(current, uid, now)) {
                    throw IllegalStateException("Solo el autor puede editar este mensaje dentro de los primeros 10 minutos.")
                }
                val entry = ChatMessageEditEntry(
                    previousText = current.text,
                    editedAt = now,
                    editedByUid = uid
                )
                val (mentions, mentionAll) = ChatPolicies.resolveMentions(clean, handles, allowAllMention)
                tx.update(
                    ref,
                    mapOf(
                        "text" to clean,
                        "edited" to true,
                        "editedAt" to now,
                        "editHistory" to (current.editHistory + entry),
                        "mentionedUserIds" to mentions,
                        "mentionAll" to mentionAll
                    )
                )
            }.await()
            mainRepo.saveAuditLog(
                action = "edit_chat_message",
                entityType = "chat_message",
                entityId = messageId,
                entityName = family.name,
                familyId = family.familyId,
                details = "Mensaje editado por su autor dentro del plazo permitido."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(
        family: Family,
        member: FamilyMember?,
        actorName: String,
        messageId: String,
        reason: String = ""
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val now = System.currentTimeMillis()
            val ref = messagesCol(family.familyId).document(messageId)
            var deletedRole = "AUTHOR"
            var originalSenderId = ""
            val cleanActor = actorName.ifBlank { member?.name.orEmpty() }.ifBlank { "Un integrante" }
            val cleanReason = reason.trim()
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(ChatMessage::class.java)?.copy(messageId = snap.id)
                    ?: throw IllegalStateException("Mensaje no encontrado.")
                if (!ChatPolicies.canDeleteForEveryone(family, member, current, uid, now)) {
                    if (!ChatPolicies.isWithinEditDeleteWindow(current, now)) {
                        throw IllegalStateException("El plazo de 10 minutos para eliminar este mensaje para todos ha expirado.")
                    }
                    throw SecurityException("No tienes autorización para eliminar este mensaje para todos.")
                }
                originalSenderId = current.senderId
                deletedRole = if (current.senderId == uid) "AUTHOR" else "ADMIN"
                tx.update(
                    ref,
                    mapOf(
                        "deletedForAll" to true,
                        "deletedByUid" to uid,
                        "deletedByName" to cleanActor,
                        "deletedByRole" to deletedRole,
                        "deletedReason" to cleanReason,
                        "deletedAt" to now,
                        "text" to "",
                        "mediaUrl" to "",
                        "mediaThumbnailUrl" to "",
                        "mediaTitle" to "",
                        "linkPreviewUrl" to "",
                        "linkPreviewTitle" to "",
                        "linkPreviewDescription" to "",
                        "linkPreviewThumbnailUrl" to "",
                        "pinned" to false,
                        "starred" to false
                    )
                )
            }.await()
            mainRepo.saveAuditLog(
                action = if (deletedRole == "ADMIN") "admin_remove_chat_message" else "delete_chat_message_for_all",
                entityType = "chat_message",
                entityId = messageId,
                entityName = cleanActor,
                familyId = family.familyId,
                beforeState = "senderId=$originalSenderId; deletedForAll=false",
                afterState = "deletedForAll=true; deletedByRole=$deletedRole; deletedAt=$now",
                reason = cleanReason,
                details = if (deletedRole == "ADMIN") {
                    "Mensaje retirado por acción administrativa ($cleanActor)."
                } else {
                    "Mensaje eliminado para todos por su autor ($cleanActor)."
                }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setPinMessage(
        family: Family,
        member: FamilyMember?,
        actorName: String,
        config: FamilyChatConfig,
        messageId: String,
        pin: Boolean,
        mode: ChatPinMode = ChatPinMode.PERMANENT,
        durationSeconds: Long = 0L
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val ref = messagesCol(family.familyId).document(messageId)
            val snap = ref.get().await()
            val current = snap.toObject(ChatMessage::class.java)?.copy(messageId = snap.id)
                ?: throw IllegalStateException("Mensaje no encontrado.")
            val canProceed = if (pin) {
                ChatPolicies.canPinMessage(family, member, config, current, uid)
            } else {
                ChatPolicies.canUnpinMessage(family, member, config, current, uid)
            }
            if (!canProceed) {
                throw SecurityException(
                    if (pin) "No tienes autorización para fijar mensajes en este grupo."
                    else "No tienes autorización para desfijar mensajes en este grupo."
                )
            }
            if (pin && mode == ChatPinMode.TEMPORARY && durationSeconds <= 0L) {
                throw IllegalArgumentException("Selecciona una duración válida para el mensaje fijado temporal.")
            }
            val now = System.currentTimeMillis()
            if (ChatSystemEventPolicy.isPinNoOp(
                    currentPinned = current.pinned,
                    nextPinned = pin,
                    currentMode = current.pinMode,
                    nextMode = mode.name,
                    currentDurationSeconds = current.pinDurationSeconds,
                    nextDurationSeconds = if (pin && mode == ChatPinMode.TEMPORARY) durationSeconds else 0L
                )
            ) {
                return Result.success(Unit)
            }
            val effectivePinExpiresAt = if (pin) ChatPolicies.computePinExpiration(mode, durationSeconds, now) else null
            val isDurationUpdate = pin && current.pinned
            ref.update(
                mapOf(
                    "pinned" to pin,
                    "pinnedByUid" to if (pin) uid else "",
                    "pinnedByName" to if (pin) actorName else "",
                    "pinnedAt" to if (pin) (if (isDurationUpdate && current.pinnedAt > 0L) current.pinnedAt else now) else 0L,
                    "pinMode" to if (pin) mode.name else ChatPinMode.PERMANENT.name,
                    "pinDurationSeconds" to if (pin && mode == ChatPinMode.TEMPORARY) durationSeconds else 0L,
                    "pinExpiresAt" to effectivePinExpiresAt
                )
            ).await()
            val auditAction = when {
                !pin -> "unpin_chat_message"
                isDurationUpdate -> "update_pinned_message_duration"
                else -> "pin_chat_message"
            }
            val auditDetail = when {
                !pin -> "Mensaje fijado retirado por $actorName."
                isDurationUpdate -> "Duración de fijado actualizada por $actorName (${ChatPolicies.formatPinDurationLabel(if (mode == ChatPinMode.TEMPORARY) durationSeconds else 0L)})."
                mode == ChatPinMode.TEMPORARY -> "Mensaje fijado temporalmente por $actorName (${ChatPolicies.formatPinDurationLabel(durationSeconds)})."
                else -> "Mensaje fijado permanentemente por $actorName."
            }
            mainRepo.saveAuditLog(
                action = auditAction,
                entityType = "chat_message",
                entityId = messageId,
                entityName = current.text.take(40).ifBlank { current.type },
                familyId = family.familyId,
                details = auditDetail
            )
            val cleanActor = actorName.ifBlank { member?.name.orEmpty() }.ifBlank { "Un integrante" }
            if (pin && !current.pinned && !isDurationUpdate) {
                mainRepo.emitChatSystemEvent(
                    familyId = family.familyId,
                    actorUid = uid,
                    actorName = cleanActor,
                    actionType = ChatSystemEventPolicy.ACTION_PIN_MESSAGE,
                    text = "$cleanActor fijó un mensaje",
                    eventKey = ChatSystemEventPolicy.pinEventKey(messageId),
                    timestampMillis = now
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun togglePinMessage(
        family: Family,
        member: FamilyMember?,
        actorName: String,
        config: FamilyChatConfig,
        messageId: String,
        pin: Boolean
    ): Result<Unit> = setPinMessage(
        family = family,
        member = member,
        actorName = actorName,
        config = config,
        messageId = messageId,
        pin = pin,
        mode = ChatPinMode.PERMANENT,
        durationSeconds = 0L
    )

    suspend fun setStarMessage(
        family: Family,
        member: FamilyMember?,
        actorName: String,
        config: FamilyChatConfig,
        messageId: String,
        star: Boolean
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val ref = messagesCol(family.familyId).document(messageId)
            val snap = ref.get().await()
            val current = snap.toObject(ChatMessage::class.java)?.copy(messageId = snap.id)
                ?: throw IllegalStateException("Mensaje no encontrado.")
            if (!ChatPolicies.canManageStarredMessages(family, member, config, current, uid)) {
                throw SecurityException("No tienes autorización para administrar mensajes destacados en este grupo.")
            }
            if (ChatSystemEventPolicy.isStarNoOp(current.starred, star)) {
                return Result.success(Unit)
            }
            val now = System.currentTimeMillis()
            ref.update(
                mapOf(
                    "starred" to star,
                    "starredByUid" to if (star) uid else "",
                    "starredByName" to if (star) actorName else "",
                    "starredAt" to if (star) now else 0L
                )
            ).await()
            mainRepo.saveAuditLog(
                action = if (star) "star_chat_message" else "unstar_chat_message",
                entityType = "chat_message",
                entityId = messageId,
                entityName = current.text.take(40).ifBlank { current.type },
                familyId = family.familyId,
                details = if (star) "Mensaje destacado por $actorName." else "Mensaje quitado de destacados por $actorName."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadAllConversationMessagesForExport(
        familyId: String,
        hiddenMessageIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis(),
        clearedAt: Long = 0L,
        lastClearedMessageId: String = ""
    ): List<ChatMessage> {
        val all = mutableListOf<ChatMessage>()
        var lastDoc: com.google.firebase.firestore.DocumentSnapshot? = null
        while (true) {
            var q = messagesCol(familyId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(300L)
            if (clearedAt > 0L) {
                q = q.whereGreaterThan("createdAt", clearedAt)
            }
            if (lastDoc != null) {
                q = q.startAfter(lastDoc)
            }
            val snap = q.get().await()
            if (snap.isEmpty) break
            val chunk = snap.documents.mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
            }.filter { msg ->
                msg.messageId !in hiddenMessageIds &&
                    !ChatPolicies.isClearedForUser(msg, clearedAt, lastClearedMessageId) &&
                    !ChatPolicies.isMessageExpired(msg, nowMillis)
            }
            all.addAll(chunk)
            if (snap.documents.size < 300) break
            lastDoc = snap.documents.last()
        }
        return all.distinctBy { it.messageId }.sortedBy { it.createdAt }
    }

    suspend fun loadMessagesUntilTarget(
        familyId: String,
        targetMessageId: String,
        pageSize: Int = 60
    ): List<ChatMessage> {
        return try {
            val targetSnap = messagesCol(familyId).document(targetMessageId).get().await()
            val targetMsg = targetSnap.toObject(ChatMessage::class.java)?.copy(messageId = targetSnap.id)
                ?: return emptyList()
            val afterSnap = messagesCol(familyId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .whereGreaterThanOrEqualTo("createdAt", targetMsg.createdAt)
                .limit(200)
                .get()
                .await()
            val beforeSnap = messagesCol(familyId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .whereLessThan("createdAt", targetMsg.createdAt)
                .limit((pageSize / 2).toLong())
                .get()
                .await()
            val collected = (afterSnap.documents + beforeSnap.documents).mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java)?.copy(messageId = doc.id)
            } + targetMsg
            collected.distinctBy { it.messageId }.sortedBy { it.createdAt }
        } catch (e: Exception) {
            Log.e("ChatRepository", "loadMessagesUntilTarget failed", e)
            emptyList()
        }
    }

    suspend fun cleanupExpiredPins(familyId: String, messages: List<ChatMessage>) {
        val now = System.currentTimeMillis()
        val expiredPins = messages.filter { ChatPolicies.isPinExpired(it, now) }
        expiredPins.forEach { m ->
            runCatching {
                messagesCol(familyId).document(m.messageId).update(
                    mapOf(
                        "pinned" to false,
                        "pinnedByUid" to "",
                        "pinnedByName" to "",
                        "pinnedAt" to 0L,
                        "pinMode" to ChatPinMode.PERMANENT.name,
                        "pinDurationSeconds" to 0L,
                        "pinExpiresAt" to null
                    )
                ).await()
            }
        }
    }

    suspend fun toggleReaction(familyId: String, messageId: String, emoji: String): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val ref = messagesCol(familyId).document(messageId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(ChatMessage::class.java) ?: return@runTransaction
                val updated = current.reactions.toMutableMap()
                val alreadyOnThis = uid in updated[emoji].orEmpty()
                // Clean existing reaction from same user so each user has one active reaction or toggles it off
                updated.keys.toList().forEach { key ->
                    val list = updated[key].orEmpty().filter { it != uid }
                    if (list.isEmpty()) updated.remove(key) else updated[key] = list
                }
                if (!alreadyOnThis) {
                    updated[emoji] = updated[emoji].orEmpty() + uid
                }
                tx.update(ref, "reactions", updated)
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeMyReaction(familyId: String, messageId: String): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val ref = messagesCol(familyId).document(messageId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(ChatMessage::class.java) ?: return@runTransaction
                val updated = current.reactions.toMutableMap()
                var changed = false
                updated.keys.toList().forEach { key ->
                    val existing = updated[key].orEmpty()
                    val filtered = existing.filter { it != uid }
                    if (filtered.size != existing.size) {
                        changed = true
                    }
                    if (filtered.isEmpty()) {
                        if (updated.remove(key) != null) changed = true
                    } else if (filtered.size != existing.size) {
                        updated[key] = filtered
                    }
                }
                if (changed) {
                    tx.update(ref, "reactions", updated)
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun votePoll(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        messageId: String,
        optionId: String
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val now = System.currentTimeMillis()
            val ref = messagesCol(family.familyId).document(messageId)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val msg = snap.toObject(ChatMessage::class.java) ?: throw IllegalStateException("Encuesta no encontrada")
                val poll = msg.poll ?: throw IllegalStateException("Encuesta inválida")
                if (!ChatPolicies.canVotePoll(family, member, config, poll, msg, uid, now)) {
                    throw IllegalStateException("La encuesta ya cerró o no está disponible.")
                }
                val newOptions = poll.options.map { opt ->
                    val votedAlready = uid in opt.voterUids
                    when {
                        poll.allowMultiple -> {
                            if (opt.optionId == optionId) {
                                opt.copy(voterUids = if (votedAlready) opt.voterUids - uid else (opt.voterUids + uid).distinct())
                            } else opt
                        }
                        else -> {
                            val clean = opt.voterUids - uid
                            if (opt.optionId == optionId && !votedAlready) opt.copy(voterUids = clean + uid)
                            else opt.copy(voterUids = clean)
                        }
                    }
                }
                tx.update(ref, "poll", poll.copy(options = newOptions))
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Registra únicamente entrega (`deliveredTo`) sin marcar como leído (`readBy` / `lastReadAt`),
     * para no marcar como vistos los mensajes mientras el usuario está desplazado arriba.
     */
    suspend fun acknowledgeDeliveryOnly(
        familyId: String,
        uid: String,
        messages: List<ChatMessage>
    ) {
        if (familyId.isBlank() || uid.isBlank() || messages.isEmpty()) return
        val now = System.currentTimeMillis()
        for (m in messages) {
            if (m.senderId == uid || m.deletedForAll || ChatPolicies.isSystemEvent(m)) continue
            if (uid in m.deliveredTo) continue
            runCatching {
                messagesCol(familyId).document(m.messageId)
                    .update("deliveredTo.$uid", now)
                    .await()
            }
        }
    }

    suspend fun acknowledgeDeliveryAndRead(
        familyId: String,
        uid: String,
        messages: List<ChatMessage>,
        readReceiptsEnabled: Boolean
    ) {
        val now = System.currentTimeMillis()
        val latestMsgTs = messages.maxOfOrNull { it.createdAt } ?: 0L
        markConversationRead(familyId, uid, maxOf(now, latestMsgTs))
        if (messages.isEmpty()) return
        for (m in messages) {
            if (m.senderId == uid || m.deletedForAll || ChatPolicies.isSystemEvent(m)) continue
            val alreadyDelivered = uid in m.deliveredTo
            val alreadyRead = uid in m.readBy
            val needsRead = readReceiptsEnabled && !alreadyRead
            // Si el usuario lee el mensaje o aun no se registró entrega, garantizar deliveredTo
            val needsDelivery = !alreadyDelivered || needsRead
            if (!needsDelivery && !needsRead) continue
            val updates = mutableMapOf<String, Any>()
            if (!alreadyDelivered) updates["deliveredTo.$uid"] = now
            if (needsRead) updates["readBy.$uid"] = now
            if (updates.isNotEmpty()) {
                runCatching { messagesCol(familyId).document(m.messageId).update(updates).await() }
            }
        }
    }

    /**
     * Marks @ / @all mentions read for the current user ONLY after the specific message(s)
     * have actually been viewed in the chat timeline. Completely independent from readBy.
     */
    suspend fun acknowledgeMentionsViewed(
        familyId: String,
        uid: String,
        messages: List<ChatMessage>
    ) {
        if (familyId.isBlank() || uid.isBlank() || messages.isEmpty()) return
        val now = System.currentTimeMillis()
        for (m in messages) {
            if (!ChatPolicies.isMentionUnreadForUser(m, uid)) continue
            runCatching {
                messagesCol(familyId).document(m.messageId)
                    .update("mentionReadBy.$uid", now)
                    .await()
            }
        }
    }

    suspend fun updateConversationWallpaper(
        familyId: String,
        wallpaperType: ChatWallpaperType,
        wallpaperValue: String,
        selectedOption: ChatWallpaperOption? = null
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (familyId.isBlank()) return Result.failure(IllegalArgumentException("Familia inválida"))
        val cleanValue = wallpaperValue.trim()
        if (wallpaperType == ChatWallpaperType.REMOTE_IMAGE && !ChatOnlineLinkParser.isSafeWebUrl(cleanValue)) {
            return Result.failure(IllegalArgumentException("El enlace de imagen no es seguro o no es HTTPS válido."))
        }
        val remoteMeta = if (wallpaperType == ChatWallpaperType.REMOTE_IMAGE) selectedOption else null
        return try {
            prefsDoc(familyId, uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to familyId,
                    "wallpaperType" to wallpaperType.name,
                    "wallpaperValue" to cleanValue,
                    "wallpaperThumbnailUrl" to (remoteMeta?.remoteThumbnailUrl.orEmpty()),
                    "wallpaperTitle" to (remoteMeta?.title.orEmpty()),
                    "wallpaperAuthor" to (remoteMeta?.author.orEmpty()),
                    "wallpaperLicense" to (remoteMeta?.licenseLabel.orEmpty()),
                    "wallpaperSource" to (remoteMeta?.sourcePlatform.orEmpty()),
                    "wallpaperLandingUrl" to (remoteMeta?.sourceLandingUrl.orEmpty())
                ),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun userMediaPrefsDoc(uid: String) =
        db.collection("users").document(uid).collection("chat_prefs").document("media_library")

    suspend fun loadUserMediaPrefs(): ChatMediaPreferences {
        val uid = mainRepo.getCurrentUserId() ?: return ChatMediaPreferences()
        return runCatching {
            userMediaPrefsDoc(uid).get().await().toObject(ChatMediaPreferences::class.java)
                ?: ChatMediaPreferences()
        }.getOrDefault(ChatMediaPreferences())
    }

    suspend fun saveUserMediaPrefs(prefs: ChatMediaPreferences): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            userMediaPrefsDoc(uid).set(prefs, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun forwardMessageToFamilies(
        sourceMessage: ChatMessage,
        targetFamilies: List<Family>,
        sourceFamilyId: String
    ): Result<List<Pair<String, Result<ChatMessage>>>> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (sourceMessage.deletedForAll || ChatPolicies.isSystemEvent(sourceMessage)) {
            return Result.failure(IllegalArgumentException("Este mensaje no puede reenviarse."))
        }
        val uniqueTargets = targetFamilies.distinctBy { it.familyId }
        if (uniqueTargets.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecciona al menos una familia destino."))
        }
        if (uniqueTargets.size > ChatPolicies.MAX_FORWARD_RECIPIENTS) {
            return Result.failure(
                IllegalArgumentException("Puedes reenviar como máximo a ${ChatPolicies.MAX_FORWARD_RECIPIENTS} grupos a la vez.")
            )
        }
        val forwardType = runCatching { ChatMessageType.valueOf(sourceMessage.type) }.getOrDefault(ChatMessageType.TEXT)
        if (forwardType == ChatMessageType.POLL) {
            return Result.failure(IllegalArgumentException("Las encuestas no pueden reenviarse a otros grupos."))
        }
        val resolvedVideo = if (sourceMessage.linkPreviewUrl.isNotBlank()) {
            ChatVideoLinkParser.parseVideoUrl(sourceMessage.linkPreviewUrl)?.copy(
                title = sourceMessage.linkPreviewTitle,
                thumbnailUrl = sourceMessage.linkPreviewThumbnailUrl,
                embedUrl = sourceMessage.linkPreviewEmbedUrl
            )
        } else null

        val outcomes = mutableListOf<Pair<String, Result<ChatMessage>>>()
        for (targetFam in uniqueTargets) {
            val res = runCatching {
                val targetCfg = getChatConfig(targetFam)
                val targetMembers = mainRepo.getFamilyMembers(targetFam.familyId)
                val myMember = targetMembers.firstOrNull { it.uid == uid }
                val profileMap = targetMembers.mapNotNull { m ->
                    runCatching { mainRepo.getUser(m.uid) }.getOrNull()?.let { m.uid to it }
                }.toMap()
                sendMessage(
                    family = targetFam,
                    member = myMember,
                    config = targetCfg,
                    type = forwardType,
                    text = sourceMessage.text,
                    mediaUrl = sourceMessage.mediaUrl,
                    mediaThumbnailUrl = sourceMessage.mediaThumbnailUrl,
                    mediaTitle = sourceMessage.mediaTitle,
                    replyTo = null,
                    individualTtlSeconds = 0L,
                    poll = null,
                    membersWithProfiles = targetMembers to profileMap,
                    forwarded = true,
                    forwardedFromFamilyId = sourceFamilyId,
                    preResolvedVideoPreview = resolvedVideo
                ).getOrThrow()
            }
            outcomes += targetFam.name to res
        }
        return Result.success(outcomes)
    }

    suspend fun forwardMessagesToFamilies(
        sourceMessages: List<ChatMessage>,
        targetFamilies: List<Family>,
        sourceFamilyId: String
    ): Result<List<Pair<String, Triple<Int, Int, String?>>>> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val validMessages = sourceMessages
            .filter {
                !it.deletedForAll &&
                    !ChatPolicies.isSystemEvent(it) &&
                    it.type != ChatMessageType.POLL.name
            }
            .distinctBy { it.messageId }
            .sortedWith(
                compareBy<ChatMessage> { ChatPolicies.effectiveMessageOriginMillis(it) }
                    .thenBy { it.messageId }
            )
        if (validMessages.isEmpty()) {
            return Result.failure(IllegalArgumentException("No hay mensajes válidos para reenviar."))
        }
        val uniqueTargets = targetFamilies.distinctBy { it.familyId }
        if (uniqueTargets.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selecciona al menos una familia destino."))
        }
        if (uniqueTargets.size > ChatPolicies.MAX_FORWARD_RECIPIENTS) {
            return Result.failure(
                IllegalArgumentException("Puedes reenviar como máximo a ${ChatPolicies.MAX_FORWARD_RECIPIENTS} grupos a la vez.")
            )
        }
        val outcomes = mutableListOf<Pair<String, Triple<Int, Int, String?>>>()
        for (targetFam in uniqueTargets) {
            var okCount = 0
            var firstErr: String? = null
            try {
                val targetCfg = getChatConfig(targetFam)
                val targetMembers = mainRepo.getFamilyMembers(targetFam.familyId)
                val myMember = targetMembers.firstOrNull { it.uid == uid }
                val profileMap = targetMembers.mapNotNull { m ->
                    runCatching { mainRepo.getUser(m.uid) }.getOrNull()?.let { m.uid to it }
                }.toMap()
                for (src in validMessages) {
                    val forwardType = runCatching { ChatMessageType.valueOf(src.type) }.getOrDefault(ChatMessageType.TEXT)
                    val resolvedVideo = if (src.linkPreviewUrl.isNotBlank()) {
                        ChatVideoLinkParser.parseVideoUrl(src.linkPreviewUrl)?.copy(
                            title = src.linkPreviewTitle,
                            thumbnailUrl = src.linkPreviewThumbnailUrl,
                            embedUrl = src.linkPreviewEmbedUrl
                        )
                    } else null
                    val sendRes = sendMessage(
                        family = targetFam,
                        member = myMember,
                        config = targetCfg,
                        type = forwardType,
                        text = src.text,
                        mediaUrl = src.mediaUrl,
                        mediaThumbnailUrl = src.mediaThumbnailUrl,
                        mediaTitle = src.mediaTitle,
                        replyTo = null,
                        individualTtlSeconds = 0L,
                        poll = null,
                        membersWithProfiles = targetMembers to profileMap,
                        forwarded = true,
                        forwardedFromFamilyId = sourceFamilyId,
                        preResolvedVideoPreview = resolvedVideo
                    )
                    if (sendRes.isSuccess) {
                        okCount++
                    } else if (firstErr == null) {
                        firstErr = sendRes.exceptionOrNull()?.message
                    }
                }
            } catch (e: Exception) {
                firstErr = e.message ?: "Error al reenviar en ${targetFam.name}."
            }
            outcomes += targetFam.name to Triple(okCount, validMessages.size, firstErr)
        }
        return Result.success(outcomes)
    }

    suspend fun cleanupExpiredMessages(familyId: String, messages: List<ChatMessage>) {
        val now = System.currentTimeMillis()
        val expired = messages.filter { it.temporary && ChatPolicies.isMessageExpired(it, now) }
        expired.forEach { m ->
            runCatching { messagesCol(familyId).document(m.messageId).delete().await() }
        }
        cleanupExpiredPins(familyId, messages)
    }

    suspend fun updateChatConfig(
        family: Family,
        member: FamilyMember?,
        updates: Map<String, Any>,
        auditDetails: String,
        config: FamilyChatConfig? = null
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val resolvedCfg = runCatching { getChatConfig(family) }.getOrElse { config ?: getChatConfig(family) }
        val keys = updates.keys
        val isPhotoOnly = keys.isNotEmpty() && keys.all { it in setOf("photoUrl", "updatedAt") }
        val isGroupDescOnly = keys.isNotEmpty() && keys.all { it in setOf("groupDescription", "updatedAt") }
        val isAdmin = ChatPolicies.canConfigureChat(family, member, uid)
        val authorized = when {
            isAdmin -> true
            isPhotoOnly -> ChatPolicies.canChangeGroupPhoto(family, member, resolvedCfg, uid)
            isGroupDescOnly -> ChatPolicies.canEditGroupInfo(family, member, resolvedCfg, uid)
            else -> false
        }
        if (!authorized) {
            return Result.failure(SecurityException("No tienes autorización para modificar esta configuración del grupo."))
        }
        val sanitizedUpdates = updates.toMutableMap()
        if (sanitizedUpdates.containsKey("photoUrl")) {
            val rawPhoto = (sanitizedUpdates["photoUrl"] as? String)?.trim()
                ?: return Result.failure(IllegalArgumentException("La fotografía del grupo debe ser una URL válida o vacía."))
            if (rawPhoto.isNotEmpty()) {
                val validated = com.feliz.medfamilia.util.ChatUrlValidator.validateMediaUrl(rawPhoto, allowGif = false)
                if (validated.isFailure) {
                    return Result.failure(
                        validated.exceptionOrNull()
                            ?: IllegalArgumentException("El enlace de la fotografía del grupo no es válido.")
                    )
                }
                sanitizedUpdates["photoUrl"] = validated.getOrThrow()
            } else {
                sanitizedUpdates["photoUrl"] = ""
            }
            if (isPhotoOnly && sanitizedUpdates["photoUrl"] == resolvedCfg.photoUrl.trim()) {
                return Result.success(Unit)
            }
        }
        if (sanitizedUpdates.containsKey("familyName")) {
            val cleanName = (sanitizedUpdates["familyName"] as? String)?.trim().orEmpty()
            com.feliz.medfamilia.util.FamilyGovernancePolicy.validateFamilyName(cleanName)
                ?.let { return Result.failure(IllegalArgumentException(it)) }
            sanitizedUpdates["familyName"] = cleanName
        }
        if (sanitizedUpdates.containsKey("groupDescription")) {
            val cleanDesc = (sanitizedUpdates["groupDescription"] as? String)?.trim().orEmpty()
            com.feliz.medfamilia.util.FamilyGovernancePolicy.validateFamilyDescription(cleanDesc)
                ?.let { return Result.failure(IllegalArgumentException(it)) }
            sanitizedUpdates["groupDescription"] = cleanDesc
        }
        return try {
            val payload = sanitizedUpdates.toMutableMap()
            payload["updatedAt"] = System.currentTimeMillis()
            if (isAdmin) {
                payload["familyId"] = family.familyId
                if (!payload.containsKey("familyName")) {
                    payload["familyName"] = resolvedCfg.familyName.ifBlank { family.name }
                }
                chatDoc(family.familyId).set(payload, SetOptions.merge()).await()
            } else {
                chatDoc(family.familyId).update(payload).await()
            }
            mainRepo.saveAuditLog(
                action = "update_chat_config",
                entityType = "family_chat",
                entityId = family.familyId,
                entityName = family.name,
                familyId = family.familyId,
                details = auditDetails
            )
            val nowEv = System.currentTimeMillis()
            val actorName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                candidateName = member?.name,
                knownUid = uid,
                resolvedProfiles = mapOf(uid to runCatching { mainRepo.getUserName(uid) }.getOrDefault(""))
            ).let {
                if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) "El administrador" else it
            }
            val systemEvents = ChatSystemEventPolicy.buildConfigChangeEvents(
                previous = resolvedCfg,
                updates = sanitizedUpdates,
                actorName = actorName,
                nowMillis = nowEv
            )
            systemEvents.forEach { ev ->
                mainRepo.emitChatSystemEvent(
                    familyId = family.familyId,
                    actorUid = uid,
                    actorName = actorName,
                    actionType = ev.actionType,
                    text = ev.text,
                    eventKey = ev.eventKey,
                    timestampMillis = nowEv + ev.timestampOffsetMillis
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateGroupInfo(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        newName: String,
        newDescription: String,
        newPhotoUrl: String? = null
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val resolvedCfg = runCatching { getChatConfig(family) }.getOrElse { config }
        // families.name es la referencia principal; descripción y foto del chat son totalmente independientes.
        val currentName = family.name.ifBlank { resolvedCfg.familyName }.trim()
        val currentDesc = resolvedCfg.groupDescription.trim()
        val currentPhoto = resolvedCfg.photoUrl.trim()

        val cleanName = newName.trim()
        val cleanDesc = newDescription.trim()
        val nameChanged = cleanName != currentName
        val descChanged = cleanDesc != currentDesc

        val validatedPhoto: String? = if (newPhotoUrl != null) {
            val trimmed = newPhotoUrl.trim()
            if (trimmed.isEmpty()) {
                ""
            } else {
                val res = com.feliz.medfamilia.util.ChatUrlValidator.validateMediaUrl(trimmed, allowGif = false)
                if (res.isFailure) {
                    return Result.failure(
                        res.exceptionOrNull()
                            ?: IllegalArgumentException("El enlace de la fotografía del grupo no es válido.")
                    )
                }
                res.getOrThrow()
            }
        } else null
        val photoChanged = validatedPhoto != null && validatedPhoto != currentPhoto

        if (!nameChanged && !descChanged && !photoChanged) {
            return Result.success(Unit)
        }
        if (nameChanged && !ChatPolicies.canEditFamilyName(family, member, uid)) {
            return Result.failure(SecurityException("Solo el creador o un administrador designado puede modificar el nombre de la familia."))
        }
        if (descChanged && !ChatPolicies.canEditGroupInfo(family, member, resolvedCfg, uid)) {
            return Result.failure(SecurityException("No tienes autorización para modificar la descripción del chat."))
        }
        if (photoChanged && !ChatPolicies.canChangeGroupPhoto(family, member, resolvedCfg, uid)) {
            return Result.failure(SecurityException("No tienes autorización para modificar la fotografía del chat."))
        }
        if (nameChanged) {
            com.feliz.medfamilia.util.FamilyGovernancePolicy.validateFamilyName(cleanName)
                ?.let { return Result.failure(IllegalArgumentException(it)) }
        }
        if (descChanged) {
            com.feliz.medfamilia.util.FamilyGovernancePolicy.validateFamilyDescription(cleanDesc)
                ?.let { return Result.failure(IllegalArgumentException(it)) }
        }

        val now = System.currentTimeMillis()
        val isAdmin = ChatPolicies.canConfigureChat(family, member, uid)
        return try {
            // El nombre tiene como fuente principal families.name y se refleja en family_chats.familyName.
            if (nameChanged) {
                db.collection("families").document(family.familyId).update(
                    mapOf(
                        "name" to cleanName,
                        "updatedAt" to now
                    )
                ).await()
                val chatNamePayload = mapOf(
                    "familyName" to cleanName,
                    "updatedAt" to now
                )
                if (isAdmin) {
                    chatDoc(family.familyId).set(
                        chatNamePayload + mapOf("familyId" to family.familyId),
                        SetOptions.merge()
                    ).await()
                } else {
                    chatDoc(family.familyId).update(chatNamePayload).await()
                }
            }
            // La descripción del chat vive EXCLUSIVAMENTE en family_chats.groupDescription.
            if (descChanged) {
                val chatDescPayload = mapOf(
                    "groupDescription" to cleanDesc,
                    "updatedAt" to now
                )
                if (isAdmin) {
                    chatDoc(family.familyId).set(
                        chatDescPayload + mapOf(
                            "familyId" to family.familyId,
                            "familyName" to if (nameChanged) cleanName else currentName
                        ),
                        SetOptions.merge()
                    ).await()
                } else {
                    chatDoc(family.familyId).update(chatDescPayload).await()
                }
            }
            // La fotografía del chat vive EXCLUSIVAMENTE en family_chats.photoUrl.
            if (photoChanged && validatedPhoto != null) {
                val photoPayload = mapOf(
                    "photoUrl" to validatedPhoto,
                    "updatedAt" to now
                )
                if (isAdmin) {
                    chatDoc(family.familyId).set(
                        photoPayload + mapOf(
                            "familyId" to family.familyId,
                            "familyName" to if (nameChanged) cleanName else currentName
                        ),
                        SetOptions.merge()
                    ).await()
                } else {
                    chatDoc(family.familyId).update(photoPayload).await()
                }
            }
            val infoChanged = nameChanged || descChanged
            val actorName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                candidateName = member?.name,
                knownUid = uid,
                resolvedProfiles = mapOf(uid to runCatching { mainRepo.getUserName(uid) }.getOrDefault(""))
            ).let {
                if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) "Un integrante" else it
            }
            if (infoChanged) {
                mainRepo.saveAuditLog(
                    action = "update_group_info",
                    entityType = "family",
                    entityId = family.familyId,
                    entityName = cleanName,
                    familyId = family.familyId,
                    details = "Actualizó información del grupo desde el chat: $cleanName"
                )
                mainRepo.emitChatSystemEvent(
                    familyId = family.familyId,
                    actorUid = uid,
                    actorName = actorName,
                    actionType = "GROUP_INFO_CHANGED",
                    text = "$actorName modificó la información del grupo ($cleanName)",
                    eventKey = "grp_info_${now / 1000L}",
                    timestampMillis = now
                )
            }
            if (photoChanged && validatedPhoto != null) {
                mainRepo.saveAuditLog(
                    action = "update_chat_config",
                    entityType = "family_chat",
                    entityId = family.familyId,
                    entityName = if (infoChanged) cleanName else currentName,
                    familyId = family.familyId,
                    details = if (validatedPhoto.isBlank()) "Restableció la fotografía del chat" else "Actualizó fotografía del chat"
                )
                val photoEvents = ChatSystemEventPolicy.buildConfigChangeEvents(
                    previous = resolvedCfg,
                    updates = mapOf("photoUrl" to validatedPhoto),
                    actorName = actorName,
                    nowMillis = now + 1L
                )
                photoEvents.forEach { ev ->
                    mainRepo.emitChatSystemEvent(
                        familyId = family.familyId,
                        actorUid = uid,
                        actorName = actorName,
                        actionType = ev.actionType,
                        text = ev.text,
                        eventKey = ev.eventKey,
                        timestampMillis = now + 1L + ev.timestampOffsetMillis
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createGroupInviteFromChat(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        expiryDays: Int = 30
    ): Result<com.feliz.medfamilia.data.model.FamilyInvitation> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canManageParticipants(family, member, config, uid)) {
            return Result.failure(SecurityException("No tienes autorización para invitar o administrar participantes."))
        }
        val actorName = runCatching { mainRepo.getUserName(uid) }.getOrDefault("").ifBlank { "Integrante" }
        return try {
            val now = System.currentTimeMillis()
            val expiresAt = expiryDays.takeIf { it > 0 }?.let { now + it * 86_400_000L }
            val newCode = com.feliz.medfamilia.util.FamilyGovernancePolicy.generateInviteCode()
            val newToken = com.feliz.medfamilia.util.FamilyGovernancePolicy.generateInviteToken()
            val newLink = com.feliz.medfamilia.util.FamilyGovernancePolicy.buildInviteLink(newToken)
            val famRef = db.collection("families").document(family.familyId)
            val invRef = db.collection("family_invites").document(newToken)
            val codeRef = db.collection("family_invite_codes").document(newCode)

            val invitation = com.feliz.medfamilia.data.model.FamilyInvitation(
                inviteId = newToken,
                familyId = family.familyId,
                familyPublicId = family.publicId,
                familyName = family.name,
                code = newCode,
                token = newToken,
                link = newLink,
                createdByUid = uid,
                createdByName = actorName,
                createdAt = now,
                expiresAt = expiresAt,
                revoked = false,
                maxUses = 0,
                usedCount = 0,
                status = "ACTIVE"
            )
            db.runTransaction { tx ->
                tx.set(invRef, invitation)
                tx.set(
                    codeRef,
                    mapOf(
                        "code" to newCode,
                        "inviteId" to newToken,
                        "token" to newToken,
                        "familyId" to family.familyId,
                        "createdByUid" to uid,
                        "revoked" to false,
                        "createdAt" to now,
                        "expiresAt" to expiresAt
                    )
                )
                tx.update(
                    famRef,
                    mapOf(
                        "inviteCode" to newCode,
                        "inviteToken" to newToken,
                        "inviteLink" to newLink,
                        "inviteExpiresAt" to expiresAt,
                        "inviteRevoked" to false,
                        "updatedAt" to now
                    )
                )
            }.await()
            mainRepo.saveAuditLog(
                action = "create_invite_from_chat",
                entityType = "family_invite",
                entityId = newToken,
                entityName = family.name,
                familyId = family.familyId,
                details = "Invitación generada desde administración de participantes del chat por $actorName."
            )
            Result.success(invitation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeParticipantFromChat(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig,
        target: FamilyMember
    ): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canManageParticipants(family, member, config, uid)) {
            return Result.failure(SecurityException("No tienes autorización para administrar participantes."))
        }
        if (target.uid == uid) {
            return Result.failure(IllegalArgumentException("Para salir tú mismo del grupo usa el módulo Familia."))
        }
        if (target.uid == family.createdBy || target.uid == family.ownerId) {
            return Result.failure(SecurityException("No es posible expulsar al creador o propietario del grupo."))
        }
        if (target.role == "admin" && !com.feliz.medfamilia.util.FamilySuccessionPolicy.isOwner(family, uid)) {
            return Result.failure(SecurityException("Solo el propietario del grupo puede expulsar a otro administrador."))
        }
        return try {
            val famRef = db.collection("families").document(family.familyId)
            val memCol = famRef.collection("members")
            val allMems = mainRepo.getFamilyMembers(family.familyId)
            val now = System.currentTimeMillis()
            db.runTransaction { tx ->
                tx.delete(memCol.document(target.uid))
                tx.update(
                    famRef,
                    mapOf(
                        "activeMemberCount" to (allMems.size - 1).coerceAtLeast(1),
                        "updatedAt" to now
                    )
                )
            }.await()
            mainRepo.saveAuditLog(
                action = "remove_participant_from_chat",
                entityType = "family_member",
                entityId = target.uid,
                entityName = target.name,
                familyId = family.familyId,
                details = "Participante retirado desde administración de participantes del chat."
            )
            val actorName = runCatching { mainRepo.getUserName(uid) }.getOrDefault(member?.name.orEmpty()).ifBlank { "Un administrador" }
            mainRepo.emitChatSystemEvent(
                familyId = family.familyId,
                actorUid = uid,
                actorName = actorName,
                actionType = "MEMBER_REMOVED",
                text = "$actorName retiró a ${target.name.ifBlank { "un integrante" }} de la familia",
                eventKey = "remove_part_${target.uid}_${now / 1000L}",
                timestampMillis = now
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserPrefs(familyId: String, prefs: ChatUserPrefs): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            prefsDoc(familyId, uid).set(prefs.copy(uid = uid, familyId = familyId), SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveScheduledMessage(
        family: Family,
        member: FamilyMember?,
        senderName: String,
        scheduled: ScheduledChatMessage
    ): Result<ScheduledChatMessage> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canConfigureChat(family, member, uid)) {
            return Result.failure(SecurityException("Solo los administradores pueden programar mensajes en el chat."))
        }
        return try {
            val ref = if (scheduled.scheduledId.isNotBlank()) scheduledCol(family.familyId).document(scheduled.scheduledId)
            else scheduledCol(family.familyId).document()
            val toSave = scheduled.copy(
                scheduledId = ref.id,
                familyId = family.familyId,
                familyName = family.name,
                senderId = uid,
                senderName = senderName,
                status = if (scheduled.status.isBlank()) "PENDIENTE" else scheduled.status
            )
            ref.set(toSave).await()
            Result.success(toSave)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelScheduledMessage(family: Family, member: FamilyMember?, scheduledId: String): Result<Unit> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canConfigureChat(family, member, uid)) {
            return Result.failure(SecurityException("Solo los administradores pueden cancelar mensajes programados."))
        }
        return try {
            val docRef = scheduledCol(family.familyId).document(scheduledId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val status = snap.getString("status").orEmpty()
                if (!snap.exists()) {
                    throw IllegalStateException("El mensaje programado no existe.")
                }
                if (status == "CANCELADO") return@runTransaction
                if (status != "PENDIENTE") {
                    throw IllegalStateException("Este mensaje ya no está pendiente de envío.")
                }
                tx.update(docRef, "status", "CANCELADO")
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getChatConfig(family: Family): FamilyChatConfig {
        val snap = runCatching { chatDoc(family.familyId).get().await() }.getOrNull()
        return snap?.toObject(FamilyChatConfig::class.java)
            ?.copy(
                familyId = family.familyId,
                familyName = snap.getString("familyName")?.ifBlank { family.name } ?: family.name
            )
            ?: FamilyChatConfig(familyId = family.familyId, familyName = family.name)
    }

    suspend fun updateChatScheduleConfig(
        family: Family,
        member: FamilyMember?,
        currentConfig: FamilyChatConfig,
        autoScheduleEnabled: Boolean,
        autoSchedulePaused: Boolean,
        scheduleTimeZone: String,
        closedWritePolicy: ChatClosedWritePolicy,
        daySchedules: Map<String, ChatDayScheduleConfig>
    ): Result<FamilyChatConfig> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canConfigureChat(family, member, uid)) {
            return Result.failure(SecurityException("Solo los administradores pueden configurar el horario del chat."))
        }
        val now = System.currentTimeMillis()
        val previousCfg = runCatching { getChatConfig(family) }.getOrDefault(currentConfig)
        val zoneId = ChatScheduleEvaluator.resolveZoneId(scheduleTimeZone, previousCfg.scheduleTimezoneOffsetMinutes)
        val offsetMin = ChatScheduleEvaluator.currentOffsetMinutes(zoneId, now)
        val normalizedDays = ChatScheduleEvaluator.normalizedDaySchedules(daySchedules)
        val updatedCfg = currentConfig.copy(
            familyId = family.familyId,
            familyName = family.name,
            autoScheduleEnabled = autoScheduleEnabled,
            autoSchedulePaused = autoSchedulePaused,
            scheduleTimeZone = zoneId.id,
            scheduleTimezoneOffsetMinutes = offsetMin,
            closedWritePolicy = closedWritePolicy.name,
            daySchedules = normalizedDays,
            updatedAt = now
        )
        val eval = ChatScheduleEvaluator.evaluate(updatedCfg, now)
        val finalCfg = updatedCfg.copy(
            effectiveChatOpen = eval.isOpen,
            lastTransitionEventKey = eval.transitionEventKey,
            lastTransitionType = if (eval.isOpen) "SCHEDULE_CONFIG_OPEN" else "SCHEDULE_CONFIG_CLOSED",
            lastTransitionAtMillis = now
        )

        val serializedDays = normalizedDays.mapValues { (_, v) ->
            mapOf(
                "enabled" to v.enabled,
                "openMinute" to v.openMinute,
                "closeMinute" to v.closeMinute
            )
        }
        val payload = mapOf(
            "familyId" to family.familyId,
            "familyName" to family.name,
            "autoScheduleEnabled" to finalCfg.autoScheduleEnabled,
            "autoSchedulePaused" to finalCfg.autoSchedulePaused,
            "scheduleTimeZone" to finalCfg.scheduleTimeZone,
            "scheduleTimezoneOffsetMinutes" to finalCfg.scheduleTimezoneOffsetMinutes,
            "closedWritePolicy" to finalCfg.closedWritePolicy,
            "daySchedules" to serializedDays,
            "effectiveChatOpen" to finalCfg.effectiveChatOpen,
            "lastTransitionEventKey" to finalCfg.lastTransitionEventKey,
            "lastTransitionType" to finalCfg.lastTransitionType,
            "lastTransitionAtMillis" to finalCfg.lastTransitionAtMillis,
            "updatedAt" to now
        )

        return try {
            chatDoc(family.familyId).set(payload, SetOptions.merge()).await()
            val summary = ChatScheduleEvaluator.orderedDays.joinToString("; ") { (k, label) ->
                val d = normalizedDays[k] ?: ChatDayScheduleConfig()
                if (!d.enabled) "$label: cerrado"
                else "$label: ${ChatScheduleEvaluator.formatMinuteOfDay24h(d.openMinute)}-${ChatScheduleEvaluator.formatMinuteOfDay24h(d.closeMinute)}"
            }
            mainRepo.saveAuditLog(
                action = "update_chat_schedule",
                entityType = "family_chat",
                entityId = family.familyId,
                entityName = family.name,
                familyId = family.familyId,
                details = "Horario del chat=${autoScheduleEnabled}, pausa=${autoSchedulePaused}, zona=${zoneId.id}, políticaCierre=${closedWritePolicy.name}. $summary"
            )
            dispatchScheduleEventNotifications(
                family = family,
                members = mainRepo.getFamilyMembers(family.familyId),
                eventType = "chat_schedule_change",
                eventKey = "sched_cfg_$now",
                message = "Se actualizó el horario del chat familiar de ${family.name} (${if (autoScheduleEnabled) "activo" else "desactivado"}, ${zoneId.id}).",
                excludeUid = uid
            )
            val actorName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                candidateName = member?.name,
                knownUid = uid,
                resolvedProfiles = mapOf(uid to runCatching { mainRepo.getUserName(uid) }.getOrDefault(""))
            ).let {
                if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) "El administrador" else it
            }
            val scheduleEvents = ChatSystemEventPolicy.buildScheduleConfigEvents(
                previous = previousCfg,
                next = finalCfg,
                actorName = actorName,
                nowMillis = now
            )
            scheduleEvents.forEach { ev ->
                mainRepo.emitChatSystemEvent(
                    familyId = family.familyId,
                    actorUid = uid,
                    actorName = actorName,
                    actionType = ev.actionType,
                    text = ev.text,
                    eventKey = ev.eventKey,
                    timestampMillis = now + ev.timestampOffsetMillis
                )
            }
            Result.success(finalCfg)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun applyManualChatControl(
        family: Family,
        member: FamilyMember?,
        actorName: String,
        currentConfig: FamilyChatConfig,
        action: ManualChatControlAction,
        untilMillis: Long? = null,
        reason: String = ""
    ): Result<FamilyChatConfig> {
        val uid = mainRepo.getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        if (!ChatPolicies.canConfigureChat(family, member, uid)) {
            return Result.failure(SecurityException("Solo los administradores pueden cambiar manualmente el estado del chat."))
        }
        val now = System.currentTimeMillis()
        val cleanActor = actorName.ifBlank { member?.name.orEmpty() }.ifBlank { "Administrador" }
        val cleanReason = reason.trim().take(180)

        var newPaused = currentConfig.autoSchedulePaused
        var newMode = ChatScheduleEvaluator.parseManualOverrideMode(currentConfig.manualOverrideMode)
        var newUntil = untilMillis

        when (action) {
            ManualChatControlAction.OPEN_MANUAL -> {
                newMode = ChatManualOverrideMode.MANUAL_OPEN
                if (newUntil == null && currentConfig.autoScheduleEnabled && !currentConfig.autoSchedulePaused) {
                    newUntil = ChatScheduleEvaluator.nextOppositeBoundary(currentConfig, openingNow = true, nowMillis = now)
                }
            }
            ManualChatControlAction.CLOSE_MANUAL -> {
                newMode = ChatManualOverrideMode.MANUAL_CLOSED
                if (newUntil == null && currentConfig.autoScheduleEnabled && !currentConfig.autoSchedulePaused) {
                    newUntil = ChatScheduleEvaluator.nextOppositeBoundary(currentConfig, openingNow = false, nowMillis = now)
                }
            }
            ManualChatControlAction.EXTRAORDINARY_OPEN -> {
                newMode = ChatManualOverrideMode.OPEN_EXTRA
            }
            ManualChatControlAction.EXTRAORDINARY_CLOSE -> {
                newMode = ChatManualOverrideMode.CLOSED_EXTRA
            }
            ManualChatControlAction.PAUSE_SCHEDULE -> {
                newPaused = true
            }
            ManualChatControlAction.RESUME_SCHEDULE -> {
                newPaused = false
                newMode = ChatManualOverrideMode.NONE
                newUntil = null
            }
            ManualChatControlAction.RETURN_TO_AUTO -> {
                newMode = ChatManualOverrideMode.NONE
                newUntil = null
            }
        }

        val candidate = currentConfig.copy(
            familyId = family.familyId,
            familyName = family.name,
            autoSchedulePaused = newPaused,
            manualOverrideMode = newMode.name,
            manualOverrideUntilMillis = newUntil,
            manualOverrideReason = if (newMode == ChatManualOverrideMode.NONE) "" else cleanReason,
            manualOverrideByUid = uid,
            manualOverrideByName = cleanActor,
            manualOverrideAtMillis = now,
            updatedAt = now
        )
        val eval = ChatScheduleEvaluator.evaluate(candidate, now)
        val eventKey = "CTRL_${action.name}_$now"
        val finalCfg = candidate.copy(
            effectiveChatOpen = eval.isOpen,
            lastTransitionEventKey = eventKey,
            lastTransitionType = action.name,
            lastTransitionAtMillis = now
        )

        val payload = hashMapOf<String, Any?>(
            "familyId" to family.familyId,
            "familyName" to family.name,
            "autoSchedulePaused" to finalCfg.autoSchedulePaused,
            "manualOverrideMode" to finalCfg.manualOverrideMode,
            "manualOverrideUntilMillis" to finalCfg.manualOverrideUntilMillis,
            "manualOverrideReason" to finalCfg.manualOverrideReason,
            "manualOverrideByUid" to finalCfg.manualOverrideByUid,
            "manualOverrideByName" to finalCfg.manualOverrideByName,
            "manualOverrideAtMillis" to finalCfg.manualOverrideAtMillis,
            "effectiveChatOpen" to finalCfg.effectiveChatOpen,
            "lastTransitionEventKey" to finalCfg.lastTransitionEventKey,
            "lastTransitionType" to finalCfg.lastTransitionType,
            "lastTransitionAtMillis" to finalCfg.lastTransitionAtMillis,
            "updatedAt" to now
        )

        return try {
            chatDoc(family.familyId).set(payload, SetOptions.merge()).await()
            val auditAction = when (action) {
                ManualChatControlAction.OPEN_MANUAL -> "chat_manual_open"
                ManualChatControlAction.CLOSE_MANUAL -> "chat_manual_close"
                ManualChatControlAction.EXTRAORDINARY_OPEN -> "chat_extraordinary_open"
                ManualChatControlAction.EXTRAORDINARY_CLOSE -> "chat_extraordinary_close"
                ManualChatControlAction.PAUSE_SCHEDULE -> "chat_schedule_paused"
                ManualChatControlAction.RESUME_SCHEDULE -> "chat_schedule_resumed"
                ManualChatControlAction.RETURN_TO_AUTO -> "chat_return_auto_schedule"
            }
            val auditDetails = buildString {
                append("$cleanActor ejecutó «${action.name}» en el chat de ${family.name}.")
                if (cleanReason.isNotBlank()) append(" Motivo: $cleanReason.")
            }
            mainRepo.saveAuditLog(
                action = auditAction,
                entityType = "family_chat",
                entityId = family.familyId,
                entityName = family.name,
                familyId = family.familyId,
                details = auditDetails
            )
            val (notifType, notifMessage) = when (action) {
                ManualChatControlAction.OPEN_MANUAL ->
                    "chat_open" to "$cleanActor abrió manualmente el chat familiar de ${family.name}."
                ManualChatControlAction.CLOSE_MANUAL ->
                    "chat_close" to "$cleanActor cerró manualmente el chat familiar de ${family.name}."
                ManualChatControlAction.EXTRAORDINARY_OPEN ->
                    "chat_extraordinary_open" to "$cleanActor realizó una apertura extraordinaria del chat de ${family.name}${if (cleanReason.isNotBlank()) ": $cleanReason" else "."}"
                ManualChatControlAction.EXTRAORDINARY_CLOSE ->
                    "chat_extraordinary_close" to "$cleanActor realizó un cierre extraordinario del chat de ${family.name}${if (cleanReason.isNotBlank()) ": $cleanReason" else "."}"
                ManualChatControlAction.PAUSE_SCHEDULE ->
                    "chat_schedule_change" to "$cleanActor suspendió temporalmente la programación automática del chat de ${family.name}."
                ManualChatControlAction.RESUME_SCHEDULE ->
                    "chat_schedule_change" to "$cleanActor reactivó la programación automática del chat de ${family.name}."
                ManualChatControlAction.RETURN_TO_AUTO ->
                    "chat_schedule_change" to "$cleanActor restableció el horario automático en el chat de ${family.name}."
            }
            dispatchScheduleEventNotifications(
                family = family,
                members = mainRepo.getFamilyMembers(family.familyId),
                eventType = notifType,
                eventKey = eventKey,
                message = notifMessage,
                excludeUid = uid
            )
            if (eval.isOpen || eval.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY) {
                deliverDueScheduledMessagesForCurrentUser(family, member, finalCfg)
            }
            Result.success(finalCfg)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markScheduledMessageDeferred(
        familyId: String,
        scheduledId: String,
        originalScheduledAtMillis: Long
    ) {
        runCatching {
            scheduledCol(familyId).document(scheduledId).update(
                mapOf(
                    "deferredByClosure" to true,
                    "originalScheduledAtMillis" to originalScheduledAtMillis
                )
            ).await()
        }
    }

    suspend fun deliverDueScheduledMessagesForCurrentUser(
        family: Family,
        member: FamilyMember?,
        config: FamilyChatConfig
    ): Int {
        val uid = mainRepo.getCurrentUserId() ?: return 0
        val pending = getPendingScheduledMessages(family.familyId)
        val now = System.currentTimeMillis()
        val due = pending.filter { it.senderId == uid && it.scheduledAtMillis <= now }
        if (due.isEmpty()) return 0

        var delivered = 0
        val displayFmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val membersWithProfiles by lazy { emptyList<FamilyMember>() to emptyMap<String, User>() }
        var loadedPair: Pair<List<FamilyMember>, Map<String, User>>? = null

        for (sched in due) {
            if (!ChatPolicies.canSendMessage(family, member, config, uid, now)) {
                if (!sched.deferredByClosure) {
                    markScheduledMessageDeferred(
                        familyId = family.familyId,
                        scheduledId = sched.scheduledId,
                        originalScheduledAtMillis = sched.originalScheduledAtMillis.takeIf { it > 0L } ?: sched.scheduledAtMillis
                    )
                }
                continue
            }
            val claimed = markScheduledAsExecuted(
                familyId = family.familyId,
                scheduledId = sched.scheduledId,
                executedAtMillis = now,
                display = displayFmt.format(Date(now))
            )
            if (!claimed) continue

            val pair = loadedPair ?: run {
                val p = runCatching { getMembersWithProfiles(family.familyId) }.getOrDefault(membersWithProfiles)
                loadedPair = p
                p
            }
            val res = sendMessage(
                family = family,
                member = member,
                config = config,
                type = ChatMessageType.TEXT,
                text = sched.text,
                membersWithProfiles = pair,
                explicitMessageId = "sched_${sched.scheduledId}",
                scheduledSourceId = sched.scheduledId
            )
            if (res.isSuccess) delivered++
        }
        return delivered
    }

    suspend fun syncScheduleTransitionIfNeeded(
        context: Context?,
        family: Family,
        member: FamilyMember?
    ): FamilyChatConfig {
        val uid = mainRepo.getCurrentUserId() ?: return getChatConfig(family)
        val now = System.currentTimeMillis()
        val currentCfg = getChatConfig(family)
        val eval = ChatScheduleEvaluator.evaluate(currentCfg, now)
        val isAdmin = ChatPolicies.isAdmin(family, member, uid)

        val rawMode = ChatScheduleEvaluator.parseManualOverrideMode(currentCfg.manualOverrideMode)
        val overrideExpired = rawMode != ChatManualOverrideMode.NONE && !eval.manualOverrideActive
        val stateChanged = currentCfg.effectiveChatOpen != eval.isOpen ||
            (eval.transitionEventKey.isNotBlank() && currentCfg.lastTransitionEventKey != eval.transitionEventKey)
        val offsetChanged = currentCfg.scheduleTimezoneOffsetMinutes != eval.timezoneOffsetMinutes

        var effectiveCfg = currentCfg
        var claimedRemoteTransition = false

        if (isAdmin && (overrideExpired || stateChanged || offsetChanged)) {
            val chatRef = chatDoc(family.familyId)
            val txResult = runCatching {
                db.runTransaction { tx ->
                    val snap = tx.get(chatRef)
                    if (!snap.exists()) return@runTransaction false
                    val fresh = snap.toObject(FamilyChatConfig::class.java)
                        ?.copy(familyId = family.familyId, familyName = family.name)
                        ?: return@runTransaction false
                    val freshEval = ChatScheduleEvaluator.evaluate(fresh, now)
                    val freshMode = ChatScheduleEvaluator.parseManualOverrideMode(fresh.manualOverrideMode)
                    val freshExpired = freshMode != ChatManualOverrideMode.NONE && !freshEval.manualOverrideActive
                    val sameEvent = freshEval.transitionEventKey.isNotBlank() &&
                        fresh.lastTransitionEventKey == freshEval.transitionEventKey
                    val shouldTransition = freshEval.autoScheduleEnabled && !freshEval.autoSchedulePaused &&
                        freshEval.transitionEventKey.isNotBlank() &&
                        fresh.effectiveChatOpen != freshEval.isOpen && !sameEvent

                    val updates = hashMapOf<String, Any?>()
                    if (freshExpired) {
                        updates["manualOverrideMode"] = ChatManualOverrideMode.NONE.name
                        updates["manualOverrideUntilMillis"] = null
                        updates["manualOverrideReason"] = ""
                    }
                    if (fresh.scheduleTimezoneOffsetMinutes != freshEval.timezoneOffsetMinutes) {
                        updates["scheduleTimezoneOffsetMinutes"] = freshEval.timezoneOffsetMinutes
                    }
                    if (fresh.effectiveChatOpen != freshEval.isOpen) {
                        updates["effectiveChatOpen"] = freshEval.isOpen
                    }
                    if (shouldTransition) {
                        updates["lastTransitionEventKey"] = freshEval.transitionEventKey
                        updates["lastTransitionType"] = if (freshEval.isOpen) "AUTO_OPEN" else "AUTO_CLOSE"
                        updates["lastTransitionAtMillis"] = now
                        updates["updatedAt"] = now
                    }
                    if (updates.isNotEmpty()) {
                        tx.update(chatRef, updates)
                    }
                    shouldTransition
                }.await()
            }.getOrDefault(false)
            claimedRemoteTransition = txResult
            effectiveCfg = getChatConfig(family)
        }

        if (claimedRemoteTransition) {
            val transitionEval = ChatScheduleEvaluator.evaluate(effectiveCfg, now)
            val msg = if (transitionEval.isOpen) {
                "El chat familiar de ${family.name} se abrió automáticamente según su horario."
            } else {
                "El chat familiar de ${family.name} se cerró automáticamente según su horario."
            }
            mainRepo.saveAuditLog(
                action = if (transitionEval.isOpen) "chat_auto_open" else "chat_auto_close",
                entityType = "family_chat",
                entityId = family.familyId,
                entityName = family.name,
                familyId = family.familyId,
                details = msg
            )
            dispatchScheduleEventNotifications(
                family = family,
                members = mainRepo.getFamilyMembers(family.familyId),
                eventType = if (transitionEval.isOpen) "chat_open" else "chat_close",
                eventKey = transitionEval.transitionEventKey,
                message = msg,
                excludeUid = ""
            )
            ChatSystemEventPolicy.buildAutoTransitionEvent(
                isOpen = transitionEval.isOpen,
                transitionEventKey = transitionEval.transitionEventKey
            )?.let { autoEv ->
                mainRepo.emitChatSystemEvent(
                    familyId = family.familyId,
                    actorUid = uid,
                    actorName = "Sistema",
                    actionType = autoEv.actionType,
                    text = autoEv.text,
                    eventKey = autoEv.eventKey,
                    timestampMillis = now
                )
            }
        }

        // Notificacion local en el dispositivo (deduplicada por ventana horaria)
        if (context != null && eval.autoScheduleEnabled && !eval.autoSchedulePaused && eval.transitionEventKey.isNotBlank()) {
            val prefsStore = context.getSharedPreferences("chat_sched_dedup", Context.MODE_PRIVATE)
            val prefKey = "last_evt_${family.familyId}"
            val lastSeen = prefsStore.getString(prefKey, "").orEmpty()
            if (lastSeen != eval.transitionEventKey) {
                if (lastSeen.isNotBlank() || claimedRemoteTransition) {
                    val userPrefs = runCatching {
                        prefsDoc(family.familyId, uid).get().await().toObject(ChatUserPrefs::class.java)
                    }.getOrNull() ?: ChatUserPrefs(uid = uid, familyId = family.familyId)
                    val wantsNotify = if (eval.isOpen) userPrefs.notifyOnChatOpen else userPrefs.notifyOnChatClose
                    if (wantsNotify && !ChatPolicies.isMuted(userPrefs, now)) {
                        val lctx = AppLocaleManager.localizedContext(context)
                        val title = if (eval.isOpen) {
                            lctx.getString(R.string.notif_chat_sched_open_title_fmt, family.name)
                        } else {
                            lctx.getString(R.string.notif_chat_sched_closed_title_fmt, family.name)
                        }
                        val body = if (eval.isOpen) {
                            lctx.getString(R.string.notif_chat_sched_open_body)
                        } else {
                            ChatScheduleEvaluator.closedNoticeText(context)
                        }
                        NotificationHelper.showChatScheduleNotification(
                            context = context,
                            familyId = family.familyId,
                            familyName = family.name,
                            title = title,
                            message = body,
                            eventType = if (eval.isOpen) "chat_open" else "chat_close",
                            dedupKey = "local_${family.familyId}_${eval.transitionEventKey}"
                        )
                    }
                }
                prefsStore.edit().putString(prefKey, eval.transitionEventKey).apply()
            }
        }

        if (eval.isOpen || eval.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY) {
            deliverDueScheduledMessagesForCurrentUser(family, member, effectiveCfg)
        }
        return effectiveCfg
    }

    private suspend fun dispatchScheduleEventNotifications(
        family: Family,
        members: List<FamilyMember>,
        eventType: String,
        eventKey: String,
        message: String,
        excludeUid: String = ""
    ) {
        val now = System.currentTimeMillis()
        val dateStr = DateTimeUtils.getTodayString()
        val timeStr = DateTimeUtils.getCurrentTimeString()
        val seen = mutableSetOf<String>()

        for (m in members) {
            if (m.uid.isBlank() || m.uid == excludeUid || !seen.add(m.uid)) continue
            val prefs = runCatching {
                prefsDoc(family.familyId, m.uid).get().await().toObject(ChatUserPrefs::class.java)
            }.getOrNull() ?: ChatUserPrefs(uid = m.uid, familyId = family.familyId)

            if (ChatPolicies.isMuted(prefs, now)) continue
            val allowed = when (eventType) {
                "chat_open" -> prefs.notifyOnChatOpen
                "chat_close" -> prefs.notifyOnChatClose
                "chat_schedule_change" -> prefs.notifyOnScheduleChange
                "chat_extraordinary_open" -> prefs.notifyOnExtraordinaryOpen
                "chat_extraordinary_close" -> prefs.notifyOnExtraordinaryClose
                else -> true
            }
            if (!allowed) continue

            val notifId = "chat_evt_${family.familyId}_${eventKey}_${m.uid}"
            runCatching {
                mainRepo.saveNotification(
                    AppNotification(
                        id = notifId,
                        userId = m.uid,
                        familyId = family.familyId,
                        logId = "",
                        type = eventType,
                        targetRoute = "family_chat/${family.familyId}",
                        mensaje = message,
                        fecha = dateStr,
                        hora = timeStr,
                        leido = false,
                        createdAt = now
                    )
                )
            }
        }
    }

    suspend fun getPendingScheduledMessages(familyId: String): List<ScheduledChatMessage> {
        val uid = mainRepo.getCurrentUserId() ?: return emptyList()
        return try {
            scheduledCol(familyId)
                .whereEqualTo("status", "PENDIENTE")
                .whereEqualTo("senderId", uid)
                .get()
                .await()
                .toObjects(ScheduledChatMessage::class.java)
        } catch (e: Exception) {
            Log.w("ChatRepo", "getPendingScheduledMessages failed for $familyId: ${e.message}")
            emptyList()
        }
    }

    suspend fun markScheduledAsExecuted(
        familyId: String,
        scheduledId: String,
        executedAtMillis: Long,
        display: String
    ): Boolean {
        val ref = scheduledCol(familyId).document(scheduledId)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(ScheduledChatMessage::class.java)
                    ?: throw IllegalStateException("No encontrado")
                if (current.status != "PENDIENTE") {
                    throw IllegalStateException("Ya ejecutado")
                }
                tx.update(
                    ref,
                    mapOf(
                        "status" to "ENVIADO",
                        "executedAtMillis" to executedAtMillis,
                        "executedDateTimeDisplay" to display
                    )
                )
            }.await()
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun dispatchChatNotifications(
        family: Family,
        msg: ChatMessage,
        previewText: String,
        members: List<FamilyMember>
    ) {
        val now = System.currentTimeMillis()
        val dateStr = DateTimeUtils.getTodayString()
        val timeStr = DateTimeUtils.getCurrentTimeString()
        val notifiedUids = mutableSetOf<String>()

        for (member in members) {
            if (member.uid.isBlank() || member.uid == msg.senderId) continue
            if (!notifiedUids.add(member.uid)) continue

            val prefsSnap = runCatching { prefsDoc(family.familyId, member.uid).get().await() }.getOrNull()
            val prefs = prefsSnap?.toObject(ChatUserPrefs::class.java)
            if (prefs != null && ChatPolicies.isMuted(prefs, now)) {
                continue
            }

            val isMentioned = msg.mentionAll || member.uid in msg.mentionedUserIds
            val prefix = when {
                msg.mentionAll -> "${msg.senderName} mencionó a @all en ${family.name}: "
                isMentioned -> "${msg.senderName} te mencionó en ${family.name}: "
                else -> "${msg.senderName} (${family.name}): "
            }
            val notifId = "chat_${msg.messageId}_${member.uid}"
            runCatching {
                mainRepo.saveNotification(
                    AppNotification(
                        id = notifId,
                        userId = member.uid,
                        familyId = family.familyId,
                        logId = msg.messageId,
                        type = if (isMentioned) "chat_mention" else "chat_message",
                        targetRoute = "family_chat/${family.familyId}/${msg.messageId}",
                        mensaje = "$prefix$previewText",
                        fecha = dateStr,
                        hora = timeStr,
                        leido = false,
                        createdAt = now
                    )
                )
            }
        }
    }
}
