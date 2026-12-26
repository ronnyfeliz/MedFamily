package com.feliz.medfamilia.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.ChatRepository
import com.feliz.medfamilia.receiver.ChatNotificationActionReceiver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections

/**
 * Gestiona el canal, sonido dentro del chat, notificaciones emergentes estilo WhatsApp
 * (MessagingStyle con avatar, grupo, agrupación por chat, respuesta rápida, marcar como leído
 * y silenciar), privacidad en pantalla bloqueada y escucha en vivo mientras la app está viva.
 *
 * Nota sobre app completamente cerrada (killed): el listener de Firestore requiere proceso vivo;
 * para entregas push con la app cerrada hace falta registrar token FCM + Cloud Function trigger.
 */
object ChatMessageNotifier {

    private const val TAG = "ChatMessageNotifier"

    // Canal NUEVO e independiente: Android no permite cambiar el sonido de un canal existente.
    const val CHANNEL_CHAT_MESSAGES_ID = "med_familia_chat_messages_v1"
    const val CHANNEL_CHAT_MESSAGES_ID_NO_VIB = "${CHANNEL_CHAT_MESSAGES_ID}${NotificationHelper.NO_VIB_SUFFIX}"
    const val CHANNEL_CHAT_MESSAGES_NAME = "Mensajes del chat familiar"

    const val KEY_REPLY_TEXT = "key_chat_reply_text"
    const val ACTION_REPLY = "com.feliz.medfamilia.action.CHAT_REPLY"
    const val ACTION_MARK_READ = "com.feliz.medfamilia.action.CHAT_MARK_READ"
    const val ACTION_MUTE = "com.feliz.medfamilia.action.CHAT_MUTE"

    const val EXTRA_FAMILY_ID = "chat_notif_family_id"
    const val EXTRA_FAMILY_NAME = "chat_notif_family_name"
    const val EXTRA_MESSAGE_ID = "chat_notif_message_id"

    private const val PREFS_SEEN = "medfamilia_chat_notif_seen"
    private const val MAX_SEEN_IDS = 500
    private const val AVATAR_PX = 96

    data class ConversationLine(
        val messageId: String,
        val senderUid: String,
        val senderName: String,
        val text: String,
        val timestamp: Long,
        val isSelf: Boolean = false
    )

    private val notifierScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val monitorMutex = Mutex()

    @Volatile private var isAppForeground: Boolean = false
    @Volatile private var activeOpenFamilyId: String? = null
    @Volatile private var monitorUid: String = ""

    private val seenIdsLock = Any()
    private val seenMessageIds: LinkedHashSet<String> = linkedSetOf()
    private val baselineLoadedFamilies: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val pendingLinesByFamily: MutableMap<String, MutableList<ConversationLine>> = mutableMapOf()
    private val latestPrefsByFamily: MutableMap<String, ChatUserPrefs> = mutableMapOf()
    private val familyById: MutableMap<String, Family> = mutableMapOf()
    private val profilesCache: MutableMap<String, User> = mutableMapOf()
    private val activeRegistrations: MutableList<ListenerRegistration> = mutableListOf()

    private val chatRepo by lazy { ChatRepository() }

    fun createChatChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val needBase = manager.getNotificationChannel(CHANNEL_CHAT_MESSAGES_ID) == null
            val needNoVib = manager.getNotificationChannel(CHANNEL_CHAT_MESSAGES_ID_NO_VIB) == null
            if (!needBase && !needNoVib) return

            val soundUri = NotificationHelper.getResourceUri(context, R.raw.chat_message_notification)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val lctx = AppLocaleManager.localizedContext(context)
            if (needBase) {
                val channel = NotificationChannel(
                    CHANNEL_CHAT_MESSAGES_ID,
                    lctx.getString(R.string.notif_channel_chat_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = lctx.getString(R.string.notif_chat_channel_desc)
                    setSound(soundUri, audioAttributes)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 180, 100, 180)
                    setShowBadge(true)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(channel)
            }
            if (needNoVib) {
                val noVibChannel = NotificationChannel(
                    CHANNEL_CHAT_MESSAGES_ID_NO_VIB,
                    lctx.getString(R.string.notif_channel_chat_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = lctx.getString(R.string.notif_chat_channel_desc)
                    setSound(soundUri, audioAttributes)
                    enableVibration(false)
                    vibrationPattern = null
                    setShowBadge(true)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                manager.createNotificationChannel(noVibChannel)
            }
        }
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
    }

    fun setActiveChat(context: Context?, familyId: String?) {
        val clean = familyId?.takeIf { it.isNotBlank() }
        activeOpenFamilyId = clean
        if (clean != null && context != null) {
            clearChatNotification(context, clean)
        }
    }

    fun isRingerAndDndAllowingSound(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerNormal = audioManager?.ringerMode == AudioManager.RINGER_MODE_NORMAL
        val notifManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndAllows = notifManager?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL
        return ChatNotificationPolicy.canPlayManualSound(
            soundSettingAllowed = SettingsManager.canPlaySound(SettingsManager.SoundCategory.NOTIFICATIONS),
            isRingerNormal = ringerNormal,
            isDndAllAllowed = dndAllows
        )
    }

    fun hasPostNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notificationIdForFamily(familyId: String): Int =
        "chat_msg_group_$familyId".hashCode()

    fun clearChatNotification(context: Context, familyId: String) {
        synchronized(seenIdsLock) {
            pendingLinesByFamily.remove(familyId)
        }
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForFamily(familyId))
        }
    }

    fun startMonitor(context: Context) {
        val appCtx = context.applicationContext
        createChatChannel(appCtx)
        val user = FirebaseAuth.getInstance().currentUser ?: return
        if (!user.isEmailVerified) return
        val uid = user.uid

        notifierScope.launch {
            monitorMutex.withLock {
                if (monitorUid == uid && activeRegistrations.isNotEmpty()) return@withLock
                detachListenersLocked()
                monitorUid = uid
                hydrateSeenIds(appCtx, uid)

                val families = runCatching { chatRepo.getAuthorizedFamilies() }.getOrDefault(emptyList())
                if (families.isEmpty()) return@withLock

                families.forEach { fam ->
                    val fid = fam.familyId
                    familyById[fid] = fam

                    runCatching {
                        val (_, profs) = chatRepo.getMembersWithProfiles(fid)
                        profilesCache.putAll(profs)
                    }

                    activeRegistrations += chatRepo.listenUserPrefs(fid, uid) { prefs ->
                        latestPrefsByFamily[fid] = prefs
                        if (ChatPolicies.isMuted(prefs)) {
                            clearChatNotification(appCtx, fid)
                        }
                    }

                    activeRegistrations += chatRepo.listenLatestMessages(
                        familyId = fid,
                        pageSize = 15,
                        onMessages = { messages ->
                            handleSnapshot(appCtx, fam, uid, messages)
                        },
                        onError = { err ->
                            Log.w(TAG, "Chat listener error for $fid: $err")
                        }
                    )
                }
            }
        }
    }

    fun stopAndClear(context: Context) {
        val appCtx = context.applicationContext
        activeOpenFamilyId = null
        notifierScope.launch {
            monitorMutex.withLock {
                val prevFamilies = familyById.keys.toList()
                detachListenersLocked()
                prevFamilies.forEach { clearChatNotification(appCtx, it) }
                monitorUid = ""
                latestPrefsByFamily.clear()
                familyById.clear()
                profilesCache.clear()
                synchronized(seenIdsLock) {
                    seenMessageIds.clear()
                    baselineLoadedFamilies.clear()
                    pendingLinesByFamily.clear()
                }
            }
        }
    }

    private fun detachListenersLocked() {
        activeRegistrations.forEach { runCatching { it.remove() } }
        activeRegistrations.clear()
    }

    private fun hydrateSeenIds(context: Context, uid: String) {
        val prefs = context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("seen_$uid", emptySet()).orEmpty()
        synchronized(seenIdsLock) {
            seenMessageIds.clear()
            seenMessageIds.addAll(saved.take(MAX_SEEN_IDS))
        }
    }

    private fun persistSeenIds(context: Context, uid: String) {
        val snapshot = synchronized(seenIdsLock) {
            seenMessageIds.toList().takeLast(MAX_SEEN_IDS).toSet()
        }
        context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
            .edit()
            .putStringSet("seen_$uid", snapshot)
            .apply()
    }

    private fun handleSnapshot(
        context: Context,
        family: Family,
        currentUid: String,
        messages: List<ChatMessage>
    ) {
        val fid = family.familyId
        val isInitialLoad = baselineLoadedFamilies.add(fid)
        if (isInitialLoad) {
            // Carga inicial de historial: registrar IDs existentes sin sonar ni mostrar pop-up.
            synchronized(seenIdsLock) {
                messages.forEach { if (it.messageId.isNotBlank()) markSeenLocked(it.messageId) }
            }
            persistSeenIds(context, currentUid)
            return
        }

        val prefs = latestPrefsByFamily[fid] ?: ChatUserPrefs(uid = currentUid, familyId = fid)
        val now = System.currentTimeMillis()
        var shouldPlayInChatSound = false
        val toNotify = mutableListOf<ChatMessage>()
        var seenChanged = false

        synchronized(seenIdsLock) {
            val seenSnapshot = seenMessageIds.toSet()
            for (msg in messages.sortedBy { it.createdAt }) {
                val mode = ChatNotificationPolicy.resolveAlertMode(
                    message = msg,
                    familyId = fid,
                    currentUid = currentUid,
                    isInitialHistoryLoad = false,
                    alreadyNotifiedIds = seenSnapshot,
                    userPrefs = prefs,
                    notificationsEnabled = SettingsManager.areNotificationsEnabled(),
                    familyNotificationsEnabled = SettingsManager.isNotifFamilyEnabled(),
                    isAppForeground = isAppForeground,
                    activeOpenFamilyId = activeOpenFamilyId,
                    nowMillis = now
                )
                if (msg.messageId.isNotBlank() && msg.messageId !in seenMessageIds) {
                    markSeenLocked(msg.messageId)
                    seenChanged = true
                }
                when (mode) {
                    ChatAlertMode.IN_CHAT_SOUND_ONLY -> shouldPlayInChatSound = true
                    ChatAlertMode.OUTSIDE_CHAT_NOTIFICATION -> toNotify += msg
                    ChatAlertMode.NONE -> Unit
                }
            }
        }

        if (seenChanged) {
            persistSeenIds(context, currentUid)
        }

        if (shouldPlayInChatSound) {
            SoundManager.playChatMessage(context)
        }

        if (toNotify.isNotEmpty()) {
            notifierScope.launch {
                postOutsideChatNotification(context, family, currentUid, toNotify, alertOnce = false)
            }
        }
    }

    private fun markSeenLocked(messageId: String) {
        seenMessageIds.add(messageId)
        while (seenMessageIds.size > MAX_SEEN_IDS) {
            val it = seenMessageIds.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
    }

    suspend fun appendSelfReplyAndRefresh(
        context: Context,
        familyId: String,
        familyName: String,
        messageId: String,
        replyText: String,
        currentUid: String
    ) {
        synchronized(seenIdsLock) {
            markSeenLocked(messageId)
            val list = pendingLinesByFamily.getOrPut(familyId) { mutableListOf() }
            val lctx = AppLocaleManager.localizedContext(context)
            list += ConversationLine(
                messageId = messageId,
                senderUid = currentUid,
                senderName = lctx.getString(R.string.notif_chat_self_name),
                text = replyText,
                timestamp = System.currentTimeMillis(),
                isSelf = true
            )
            while (list.size > ChatNotificationPolicy.MAX_RECENT_LINES_PER_CHAT) {
                list.removeAt(0)
            }
        }
        val fam = familyById[familyId] ?: Family(familyId = familyId, name = familyName)
        postOutsideChatNotification(context, fam, currentUid, emptyList(), alertOnce = true)
    }

    private suspend fun postOutsideChatNotification(
        context: Context,
        family: Family,
        currentUid: String,
        newMessages: List<ChatMessage>,
        alertOnce: Boolean
    ) {
        if (!hasPostNotificationsPermission(context)) return
        createChatChannel(context)
        val fid = family.familyId
        val lines = synchronized(seenIdsLock) {
            val list = pendingLinesByFamily.getOrPut(fid) { mutableListOf() }
            newMessages.forEach { msg ->
                if (list.none { it.messageId == msg.messageId }) {
                    val senderName = resolveSenderName(msg.senderId, msg.senderName)
                    list += ConversationLine(
                        messageId = msg.messageId,
                        senderUid = msg.senderId,
                        senderName = senderName,
                        text = ChatNotificationPolicy.formatMessagePreview(context, msg),
                        timestamp = msg.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        isSelf = false
                    )
                }
            }
            while (list.size > ChatNotificationPolicy.MAX_RECENT_LINES_PER_CHAT) {
                list.removeAt(0)
            }
            list.toList()
        }
        if (lines.isEmpty()) return

        val lctx = AppLocaleManager.localizedContext(context)
        val latestLine = lines.last()
        val mePerson = Person.Builder()
            .setKey(currentUid)
            .setName(lctx.getString(R.string.notif_chat_self_name))
            .build()

        val personsByUid = mutableMapOf<String, Person>()
        for (line in lines) {
            if (line.isSelf || line.senderUid in personsByUid) continue
            val icon = loadSenderAvatarIcon(context, line.senderUid, line.senderName)
            personsByUid[line.senderUid] = Person.Builder()
                .setKey(line.senderUid)
                .setName(line.senderName)
                .apply { if (icon != null) setIcon(icon) }
                .build()
        }

        val groupTitle = family.name.ifBlank { lctx.getString(R.string.notif_chat_group_fallback) }
        val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
            .setConversationTitle(groupTitle)
            .setGroupConversation(true)

        for (line in lines) {
            val person = if (line.isSelf) mePerson else personsByUid[line.senderUid]
            messagingStyle.addMessage(line.text, line.timestamp, person)
        }

        val unreadIncomingCount = lines.count { !it.isSelf }.coerceAtLeast(1)
        val navAppNotif = AppNotification(
            id = "chat_msg_${fid}_${latestLine.messageId}",
            familyId = fid,
            logId = latestLine.messageId,
            type = "chat_message",
            targetRoute = "family_chat/$fid/${latestLine.messageId}",
            mensaje = latestLine.text
        )
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        NotificationNavigation.putExtras(tapIntent, navAppNotif)
        val tapPi = PendingIntent.getActivity(
            context,
            "chat_tap_$fid".hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Acción 1: Responder desde la notificación (RemoteInput)
        val remoteInput = RemoteInput.Builder(KEY_REPLY_TEXT)
            .setLabel(lctx.getString(R.string.notif_chat_reply_hint))
            .build()
        val replyIntent = Intent(context, ChatNotificationActionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_FAMILY_ID, fid)
            putExtra(EXTRA_FAMILY_NAME, groupTitle)
            putExtra(EXTRA_MESSAGE_ID, latestLine.messageId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(
            context,
            "chat_reply_$fid".hashCode(),
            replyIntent,
            replyFlags
        )
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            lctx.getString(R.string.notif_chat_action_reply),
            replyPi
        ).addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        // Acción 2: Marcar como leído
        val readIntent = Intent(context, ChatNotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_FAMILY_ID, fid)
            putExtra(EXTRA_MESSAGE_ID, latestLine.messageId)
        }
        val readPi = PendingIntent.getBroadcast(
            context,
            "chat_read_$fid".hashCode(),
            readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val readAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view,
            lctx.getString(R.string.notif_chat_action_mark_read),
            readPi
        ).build()

        // Acción 3: Silenciar chat
        val muteIntent = Intent(context, ChatNotificationActionReceiver::class.java).apply {
            action = ACTION_MUTE
            putExtra(EXTRA_FAMILY_ID, fid)
        }
        val mutePi = PendingIntent.getBroadcast(
            context,
            "chat_mute_$fid".hashCode(),
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val muteAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_lock_silent_mode,
            lctx.getString(R.string.notif_chat_action_mute),
            mutePi
        ).build()

        val prefsSnapshot = MedicationNotificationPolicy.currentPreferencesSnapshot()
        val quietChat = MedicationNotificationPolicy.shouldSilenceForQuietHours(prefsSnapshot, "chat_message")
        val effectiveChatChannel = if (quietChat) {
            NotificationHelper.CHANNEL_INFO_QUIET_ID
        } else {
            NotificationHelper.resolveChannelId(CHANNEL_CHAT_MESSAGES_ID, prefsSnapshot.vibrationEnabled)
        }

        // Versión pública segura para pantalla bloqueada (oculta remitente, grupo y texto)
        val publicNotification = NotificationCompat.Builder(context, effectiveChatChannel)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(ChatNotificationPolicy.buildSafeLockScreenTitle())
            .setContentText(ChatNotificationPolicy.buildSafeLockScreenBody(lctx, unreadIncomingCount))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val notificationBuilder = NotificationCompat.Builder(context, effectiveChatChannel)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (quietChat) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setSilent(quietChat)
            .setGroup("medfamily_chat_group_$fid")
            .setNumber(unreadIncomingCount)
            .setContentIntent(tapPi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(alertOnce || quietChat)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .addAction(replyAction)
            .addAction(readAction)
            .addAction(muteAction)
        NotificationHelper.applyVibrationPreference(notificationBuilder, prefsSnapshot.vibrationEnabled && !quietChat)
        val notification = notificationBuilder.build()

        try {
            NotificationManagerCompat.from(context).notify(notificationIdForFamily(fid), notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS denied while notifying chat $fid: ${se.message}")
        }
    }

    private fun resolveSenderName(uid: String, candidate: String): String {
        val profMap = profilesCache.mapValues { it.value.nombre }
        return UserDisplayNameResolver.resolveDisplayName(
            candidateName = candidate,
            knownUid = uid,
            resolvedProfiles = profMap
        )
    }

    private suspend fun loadSenderAvatarIcon(
        context: Context,
        uid: String,
        displayName: String
    ): IconCompat? {
        val user = profilesCache[uid]
        val identity = UserAvatarIdentity.resolveAvatarIdentity(
            user = user,
            fallbackUid = uid,
            fallbackName = displayName
        )
        val rawBitmap: Bitmap? = runCatching {
            when {
                identity.mode == UserAvatarMode.PRESET && identity.presetAvatarId.isNotBlank() -> {
                    val resId = context.resources.getIdentifier(identity.presetAvatarId, "drawable", context.packageName)
                    if (resId != 0) {
                        val req = ImageRequest.Builder(context)
                            .data(resId)
                            .size(AVATAR_PX)
                            .allowHardware(false)
                            .build()
                        val res = ChatMediaService.getImageLoader(context).execute(req)
                        ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    } else null
                }
                identity.mode == UserAvatarMode.PHOTO && identity.photoUrl.isNotBlank() -> {
                    val req = ImageRequest.Builder(context)
                        .data(identity.photoUrl)
                        .size(AVATAR_PX)
                        .allowHardware(false)
                        .build()
                    val res = ChatMediaService.getImageLoader(context).execute(req)
                    ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                }
                else -> null
            }
        }.getOrNull()

        val circular = if (rawBitmap != null) {
            cropToCircle(rawBitmap, AVATAR_PX)
        } else {
            createInitialsBitmap(identity.initials.ifBlank { "?" }, AVATAR_PX)
        }
        return IconCompat.createWithBitmap(circular)
    }

    private fun cropToCircle(source: Bitmap, sizePx: Int): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        return output
    }

    private fun createInitialsBitmap(initials: String, sizePx: Int): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#008FE8")
        }
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, bgPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = radius - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initials.take(2), radius, baseline, textPaint)
        return output
    }
}
