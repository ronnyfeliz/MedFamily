package com.feliz.medfamilia.util

import android.util.Log
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Gestor central de presencia multi-sesión y en tiempo real.
 * Sincroniza latidos periódicos con TTL, ciclo de vida, red y privacidad individual.
 */
object PresenceManager {

    private const val TAG = "PresenceManager"

    private val db by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val mainRepo by lazy { FirebaseRepository() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var isAppForeground: Boolean = false
    @Volatile private var inChat: Boolean = false
    @Volatile private var activeChatFamilyId: String = ""
    @Volatile private var lastInteractionMillis: Long = System.currentTimeMillis()
    @Volatile private var lastSyncedInteractionMillis: Long = 0L
    @Volatile private var cachedFamilyIds: List<String> = emptyList()
    @Volatile private var cachedFamiliesAtMillis: Long = 0L

    private var heartbeatJob: Job? = null

    fun currentVisibility(): PresenceVisibilityMode =
        PresenceEvaluator.parseVisibilityMode(SettingsManager.getPresenceVisibilityMode())

    fun currentAwayMinutes(): Int = SettingsManager.getPresenceAwayMinutes()

    fun onAppForeground() {
        isAppForeground = true
        lastInteractionMillis = System.currentTimeMillis()
        startHeartbeatIfNeeded()
        scope.launch {
            syncRemoteUserPrivacyOnStart()
            syncPresenceNow(forceRefreshFamilies = true)
        }
    }

    fun onAppBackground() {
        isAppForeground = false
        heartbeatJob?.cancel()
        heartbeatJob = null
        scope.launch(NonCancellable) {
            disconnectCurrentSessionAcrossFamilies()
        }
    }

    fun onNetworkRestored() {
        if (isAppForeground && auth.currentUser != null) {
            scope.launch { syncPresenceNow(forceRefreshFamilies = false) }
        }
    }

    fun onNetworkLost() {
        // Sin conectividad evitamos colas pendientes con timestamps viejos; el TTL en backend cerrará la sesión tras expirar.
        Log.d(TAG, "Network lost while foreground=$isAppForeground")
    }

    fun recordUserInteraction() {
        val now = System.currentTimeMillis()
        val prev = lastInteractionMillis
        lastInteractionMillis = now
        val awayMs = currentAwayMinutes() * 60_000L
        val wasAway = (now - prev) >= awayMs
        val throttleElapsed = (now - lastSyncedInteractionMillis) >= PresenceEvaluator.INTERACTION_THROTTLE_MS
        if (isAppForeground && NetworkUtils.isConnected.value && (wasAway || (now - lastSyncedInteractionMillis) >= 15_000L) && throttleElapsed) {
            scope.launch { syncPresenceNow(forceRefreshFamilies = false) }
        }
    }

    fun setChatContext(inChatNow: Boolean, familyId: String) {
        inChat = inChatNow
        activeChatFamilyId = familyId
        lastInteractionMillis = System.currentTimeMillis()
        if (auth.currentUser != null) {
            scope.launch { syncPresenceNow(forceRefreshFamilies = true) }
        }
    }

    suspend fun saveUserPresencePrivacy(
        visibility: PresenceVisibilityMode,
        awayMinutes: Int
    ): Result<Unit> {
        val cleanAway = awayMinutes.coerceIn(1, 60)
        SettingsManager.setPresenceVisibilityMode(visibility.name)
        SettingsManager.setPresenceAwayMinutes(cleanAway)
        val uid = auth.currentUser?.uid
            ?: return Result.success(Unit)
        return runCatching {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "presenceVisibility" to visibility.name,
                        "presenceAwayMinutes" to cleanAway
                    )
                )
                .await()
            syncPresenceNow(forceRefreshFamilies = true)
            Unit
        }
    }

    suspend fun disconnectBeforeSignOut() {
        isAppForeground = false
        inChat = false
        activeChatFamilyId = ""
        heartbeatJob?.cancel()
        heartbeatJob = null
        withContext(NonCancellable + Dispatchers.IO) {
            disconnectCurrentSessionAcrossFamilies()
            cachedFamilyIds = emptyList()
            cachedFamiliesAtMillis = 0L
        }
    }

    private fun startHeartbeatIfNeeded() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive && isAppForeground) {
                delay(PresenceEvaluator.HEARTBEAT_INTERVAL_MS)
                if (!isActive || !isAppForeground) break
                if (NetworkUtils.isConnected.value && auth.currentUser != null) {
                    syncPresenceNow(forceRefreshFamilies = false)
                }
            }
        }
    }

    private suspend fun syncRemoteUserPrivacyOnStart() {
        val uid = auth.currentUser?.uid ?: return
        val remoteUser = runCatching { mainRepo.getUser(uid) }.getOrNull() ?: return
        if (remoteUser.presenceVisibility.isNotBlank()) {
            SettingsManager.setPresenceVisibilityMode(
                PresenceEvaluator.parseVisibilityMode(remoteUser.presenceVisibility).name
            )
        }
        if (remoteUser.presenceAwayMinutes in 1..60) {
            SettingsManager.setPresenceAwayMinutes(remoteUser.presenceAwayMinutes)
        }
    }

    private suspend fun resolveFamilyIds(forceRefresh: Boolean): List<String> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedFamilyIds.isNotEmpty() && (now - cachedFamiliesAtMillis) < 60_000L) {
            return cachedFamilyIds
        }
        val fams = runCatching { mainRepo.getAuthorizedFamiliesForChat().map { it.familyId } }
            .getOrDefault(cachedFamilyIds)
        if (fams.isNotEmpty()) {
            cachedFamilyIds = fams
            cachedFamiliesAtMillis = now
        }
        return cachedFamilyIds
    }

    suspend fun syncPresenceNow(forceRefreshFamilies: Boolean = false) {
        val currentUser = auth.currentUser ?: return
        if (!currentUser.isEmailVerified) return
        if (!NetworkUtils.isConnected.value) return
        val uid = currentUser.uid
        val familyIds = resolveFamilyIds(forceRefreshFamilies)
        if (familyIds.isEmpty()) return

        val now = System.currentTimeMillis()
        lastSyncedInteractionMillis = lastInteractionMillis
        val sessionId = SettingsManager.getOrCreateDeviceSessionId()
        val visibility = currentVisibility()
        val awayMs = currentAwayMinutes() * 60_000L

        // Opcional: si Firebase Realtime Database URL esta configurada en google-services, limpiar al cerrar socket.
        runCatching {
            val dbUrl = FirebaseApp.getInstance().options.databaseUrl
            if (!dbUrl.isNullOrBlank()) {
                Log.v(TAG, "RTDB databaseUrl detected: $dbUrl")
            }
        }

        for (fid in familyIds) {
            val docRef = db.collection("family_chats").document(fid)
                .collection("presence").document(uid)

            if (visibility == PresenceVisibilityMode.HIDDEN) {
                // Cuando esta oculto: borrar cualquier sesion, indicador de escritura y ultima conexion.
                runCatching {
                    docRef.set(
                        mapOf(
                            "uid" to uid,
                            "familyId" to fid,
                            "visibilityMode" to PresenceVisibilityMode.HIDDEN.name,
                            "awayThresholdMillis" to awayMs,
                            "sessions" to emptyMap<String, Any>(),
                            "lastDisconnectedAtMillis" to 0L,
                            "isTyping" to false,
                            "typingUpdatedAtMillis" to now,
                            "typingExpiresAtMillis" to 0L,
                            "updatedAtMillis" to now
                        )
                    ).await()
                }.onFailure { Log.w(TAG, "Hidden presence sync failed for $fid: ${it.message}") }
                continue
            }

            val shouldShowSessionOnline = isAppForeground && when (visibility) {
                PresenceVisibilityMode.ALL_FAMILIES -> true
                PresenceVisibilityMode.CHAT_ONLY ->
                    inChat && (activeChatFamilyId.isBlank() || activeChatFamilyId == fid)
                PresenceVisibilityMode.HIDDEN -> false
            }

            if (shouldShowSessionOnline) {
                val sessionPayload = mapOf(
                    "sessionId" to sessionId,
                    "platform" to "ANDROID",
                    "inChat" to (inChat && (activeChatFamilyId.isBlank() || activeChatFamilyId == fid)),
                    "activeFamilyId" to if (inChat) activeChatFamilyId else "",
                    "lastHeartbeatMillis" to now,
                    "lastInteractionMillis" to lastInteractionMillis,
                    "expiresAtMillis" to (now + PresenceEvaluator.SESSION_LEASE_TTL_MS)
                )
                val updated = runCatching {
                    docRef.update(
                        mapOf(
                            "uid" to uid,
                            "familyId" to fid,
                            "visibilityMode" to visibility.name,
                            "awayThresholdMillis" to awayMs,
                            "sessions.$sessionId" to sessionPayload,
                            "updatedAtMillis" to now
                        )
                    ).await()
                }
                if (updated.isFailure) {
                    runCatching {
                        docRef.set(
                            mapOf(
                                "uid" to uid,
                                "familyId" to fid,
                                "visibilityMode" to visibility.name,
                                "awayThresholdMillis" to awayMs,
                                "sessions" to mapOf(sessionId to sessionPayload),
                                "lastDisconnectedAtMillis" to 0L,
                                "updatedAtMillis" to now
                            ),
                            SetOptions.merge()
                        ).await()
                    }.onFailure { Log.w(TAG, "Presence upsert failed for $fid: ${it.message}") }
                }
            } else {
                // No debe figurar conectado aqui (e.g. modo CHAT_ONLY fuera del chat o en otra familia)
                runCatching {
                    val snap = docRef.get().await()
                    if (snap.exists()) {
                        val existingSessions = (snap.get("sessions") as? Map<*, *>).orEmpty()
                        if (existingSessions.containsKey(sessionId)) {
                            docRef.update(
                                mapOf(
                                    "visibilityMode" to visibility.name,
                                    "awayThresholdMillis" to awayMs,
                                    "sessions.$sessionId" to FieldValue.delete(),
                                    "lastDisconnectedAtMillis" to now,
                                    "updatedAtMillis" to now
                                )
                            ).await()
                        }
                    }
                }.onFailure { Log.w(TAG, "Chat-only presence cleanup failed for $fid: ${it.message}") }
            }
        }
    }

    private suspend fun disconnectCurrentSessionAcrossFamilies() {
        val uid = auth.currentUser?.uid ?: return
        val familyIds = resolveFamilyIds(forceRefresh = false)
        if (familyIds.isEmpty()) return
        val sessionId = SettingsManager.getOrCreateDeviceSessionId()
        val now = System.currentTimeMillis()
        val visibility = currentVisibility()

        for (fid in familyIds) {
            val docRef = db.collection("family_chats").document(fid)
                .collection("presence").document(uid)
            runCatching {
                if (visibility == PresenceVisibilityMode.HIDDEN) {
                    docRef.set(
                        mapOf(
                            "uid" to uid,
                            "familyId" to fid,
                            "visibilityMode" to PresenceVisibilityMode.HIDDEN.name,
                            "sessions" to emptyMap<String, Any>(),
                            "lastDisconnectedAtMillis" to 0L,
                            "isTyping" to false,
                            "typingUpdatedAtMillis" to now,
                            "typingExpiresAtMillis" to 0L,
                            "updatedAtMillis" to now
                        )
                    ).await()
                } else {
                    val snap = docRef.get().await()
                    if (snap.exists()) {
                        docRef.update(
                            mapOf(
                                "sessions.$sessionId" to FieldValue.delete(),
                                "lastDisconnectedAtMillis" to now,
                                "isTyping" to false,
                                "typingUpdatedAtMillis" to now,
                                "typingExpiresAtMillis" to 0L,
                                "updatedAtMillis" to now
                            )
                        ).await()
                    }
                }
            }.onFailure { Log.w(TAG, "Disconnect cleanup failed for $fid: ${it.message}") }
        }
    }

    /**
     * Limpia el indicador de escritura en un scope sobreviviente al cierre del ViewModel.
     */
    fun clearTypingAsync(familyId: String) {
        if (familyId.isBlank()) return
        val uid = auth.currentUser?.uid ?: return
        val now = System.currentTimeMillis()
        scope.launch(NonCancellable) {
            runCatching {
                val docRef = db.collection("family_chats").document(familyId)
                    .collection("presence").document(uid)
                val snap = docRef.get().await()
                if (snap.exists() && snap.getBoolean("isTyping") == true) {
                    docRef.update(
                        mapOf(
                            "isTyping" to false,
                            "typingUpdatedAtMillis" to now,
                            "typingExpiresAtMillis" to 0L,
                            "updatedAtMillis" to now
                        )
                    ).await()
                }
            }.onFailure { Log.w(TAG, "clearTypingAsync failed for $familyId: ${it.message}") }
        }
    }
}
