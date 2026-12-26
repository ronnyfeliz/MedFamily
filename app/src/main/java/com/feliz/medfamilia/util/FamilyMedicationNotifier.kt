package com.feliz.medfamilia.util

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.feliz.medfamilia.MainActivity
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Monitor en tiempo real de eventos de medicamentos, tratamientos y stock compartidos
 * para integrantes autorizados de cada familia (similar a [ChatMessageNotifier]).
 *
 * Limitación de arquitectura (plan Spark, sin FCM/Cloud Functions):
 * - Entrega notificaciones locales en tiempo real mientras la aplicación o su servicio
 *   en primer plano permanecen vivos.
 * - No puede garantizar push si el sistema operativo cierra por completo el proceso.
 */
object FamilyMedicationNotifier {

    private const val TAG = "FamilyMedNotifier"
    private const val PREFS_SEEN = "medfamilia_med_notif_seen"
    private const val MAX_SEEN_IDS = 600
    private const val MAX_LOCAL_HANDLED = 300

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val monitorMutex = Mutex()
    private val seenLock = Any()

    @Volatile private var monitorUid: String = ""
    @Volatile private var baselineLoaded: Boolean = false
    @Volatile private var authorizedFamilyIds: Set<String> = emptySet()

    private val seenIds: LinkedHashSet<String> = linkedSetOf()
    private val locallyHandledIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val locallyHandledOrder: ArrayDeque<String> = ArrayDeque()
    private var registration: ListenerRegistration? = null

    private val repository by lazy { FirebaseRepository() }

    /**
     * Marca un ID de notificación emitido por este dispositivo para no duplicarlo
     * como alerta entrante cuando regrese por el listener de Firestore.
     */
    fun markLocallyHandled(notificationId: String) {
        val clean = notificationId.trim()
        if (clean.isBlank()) return
        synchronized(seenLock) {
            if (locallyHandledIds.add(clean)) {
                locallyHandledOrder.addLast(clean)
                while (locallyHandledOrder.size > MAX_LOCAL_HANDLED) {
                    val oldest = locallyHandledOrder.removeFirst()
                    locallyHandledIds.remove(oldest)
                }
            }
            markSeenLocked(clean)
        }
    }

    fun startMonitor(context: Context, forceRefreshFamilies: Boolean = false) {
        val appCtx = context.applicationContext
        NotificationHelper.ensureChannelsCreated(appCtx)
        val user = FirebaseAuth.getInstance().currentUser ?: run {
            stopAndClear(appCtx)
            return
        }
        if (!user.isEmailVerified) return
        val uid = user.uid

        scope.launch {
            monitorMutex.withLock {
                val allowedFamilies = resolveAuthorizedFamilyIds(uid)
                if (monitorUid == uid && registration != null) {
                    if (forceRefreshFamilies || allowedFamilies != authorizedFamilyIds) {
                        authorizedFamilyIds = allowedFamilies
                    }
                    if (allowedFamilies.isEmpty()) {
                        detachListenerLocked()
                        baselineLoaded = false
                    }
                    return@withLock
                }
                detachListenerLocked()
                monitorUid = uid
                baselineLoaded = false
                authorizedFamilyIds = allowedFamilies
                hydrateSeenIds(appCtx, uid)
                if (allowedFamilies.isEmpty()) return@withLock

                val db = FirebaseFirestore.getInstance()
                registration = db.collection("notifications")
                    .whereEqualTo("userId", uid)
                    .limit(120)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Medication notifications listener error: ${error.message}")
                            return@addSnapshotListener
                        }
                        val docs = snapshot?.documents.orEmpty()
                        val list = docs.mapNotNull { doc ->
                            runCatching {
                                doc.toObject(AppNotification::class.java)
                                    ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                            }.getOrNull()
                        }
                        handleSnapshot(appCtx, uid, list)
                    }
            }
        }
    }

    fun refreshAuthorizedFamilies(context: Context) {
        val appCtx = context.applicationContext
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        scope.launch {
            monitorMutex.withLock {
                if (monitorUid != uid) return@withLock
                val allowed = resolveAuthorizedFamilyIds(uid)
                authorizedFamilyIds = allowed
                if (allowed.isEmpty()) {
                    detachListenerLocked()
                    baselineLoaded = false
                } else if (registration == null) {
                    monitorUid = ""
                    startMonitor(appCtx, forceRefreshFamilies = true)
                }
            }
        }
    }

    fun stopAndClear(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            monitorMutex.withLock {
                detachListenerLocked()
                monitorUid = ""
                baselineLoaded = false
                authorizedFamilyIds = emptySet()
                synchronized(seenLock) {
                    seenIds.clear()
                    locallyHandledIds.clear()
                    locallyHandledOrder.clear()
                }
                runCatching {
                    val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.activeNotifications
                        .filter { it.tag == TAG }
                        .forEach { nm.cancel(it.tag, it.id) }
                }
            }
        }
    }

    private suspend fun resolveAuthorizedFamilyIds(uid: String): Set<String> {
        if (uid.isBlank()) return emptySet()
        return runCatching {
            val permsMap = repository.getAllMyFamilyPermissions()
            permsMap.filterValues { ctx ->
                !ctx.isSuspended && (
                    ctx.isPrimaryAdmin ||
                        ctx.permissions.treatView ||
                        ctx.permissions.medView ||
                        ctx.permissions.medScheduleReminders ||
                        ctx.permissions.stockView
                    )
            }.keys.filter { it.isNotBlank() }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun handleSnapshot(
        context: Context,
        currentUid: String,
        items: List<AppNotification>
    ) {
        val activeUid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (activeUid != currentUid) return

        val isInitial = !baselineLoaded
        if (isInitial) {
            baselineLoaded = true
            synchronized(seenLock) {
                items.forEach { if (it.id.isNotBlank()) markSeenLocked(it.id) }
            }
            persistSeenIds(context, currentUid)
            return
        }

        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        val allowedFamilies = authorizedFamilyIds
        val now = System.currentTimeMillis()
        val toShow = mutableListOf<AppNotification>()
        var seenChanged = false

        synchronized(seenLock) {
            val seenSnap = seenIds.toSet()
            val localSnap = locallyHandledIds.toSet()
            for (item in items.sortedBy { it.createdAt }) {
                val show = MedicationNotificationPolicy.shouldDisplayRealtimeFamilyEvent(
                    notification = item,
                    currentUid = currentUid,
                    authorizedFamilyIds = allowedFamilies,
                    isInitialBaselineLoad = false,
                    seenIds = seenSnap,
                    locallyHandledIds = localSnap,
                    prefs = prefs,
                    nowMillis = now
                )
                if (item.id.isNotBlank() && item.id !in seenIds) {
                    markSeenLocked(item.id)
                    seenChanged = true
                }
                if (show) {
                    toShow += item
                }
            }
        }

        if (seenChanged) {
            persistSeenIds(context, currentUid)
        }

        // Mantener sincronizada la campana in-app con los nuevos eventos de familias autorizadas.
        val authorizedItems = items.filter { it.familyId.isBlank() || it.familyId in allowedFamilies }
        if (authorizedItems.isNotEmpty()) {
            NotificationHistory.mergeRemote(authorizedItems)
        }

        if (toShow.isEmpty()) return
        if (!hasPostNotificationsPermission(context)) return

        toShow.forEach { notif ->
            postLocalFamilyNotification(context, notif)
        }
    }

    private fun postLocalFamilyNotification(context: Context, notif: AppNotification) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val lctx = AppLocaleManager.localizedContext(context)
        val prefs = MedicationNotificationPolicy.currentPreferencesSnapshot()
        val isQuietNow = MedicationNotificationPolicy.shouldSilenceForQuietHours(prefs, notif.type)
        val channelId = MedicationNotificationPolicy.channelIdForType(notif.type, prefs)

        val title = when (notif.type.trim().lowercase()) {
            "dose_taken" -> lctx.getString(R.string.notif_taken_title)
            "dose_missed" -> lctx.getString(R.string.notif_not_taken_title)
            "dose_reversal" -> lctx.getString(R.string.notif_rev_title)
            "stock", "shopping" -> lctx.getString(R.string.notif_stock_title)
            else -> lctx.getString(R.string.notif_fam_med_title_fallback)
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        NotificationNavigation.putExtras(tapIntent, notif)
        val reqCode = "fam_med_tap_${notif.id}".hashCode()
        val pi = PendingIntent.getActivity(
            context,
            reqCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MedFamily")
            .setContentText(lctx.getString(R.string.notif_fam_med_lockscreen_body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val built = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(notif.mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notif.mensaje))
            .setPriority(if (isQuietNow) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setSilent(isQuietNow)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .also { NotificationHelper.applyVibrationPreference(it, prefs.vibrationEnabled && !isQuietNow) }
            .build()

        runCatching {
            manager.notify(TAG, "fam_med_${notif.id}".hashCode(), built)
        }.onFailure { err ->
            Log.w(TAG, "Unable to post family medication notification ${notif.id}: ${err.message}")
        }
    }

    private fun detachListenerLocked() {
        runCatching { registration?.remove() }
        registration = null
    }

    private fun hasPostNotificationsPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun markSeenLocked(id: String) {
        seenIds.add(id)
        while (seenIds.size > MAX_SEEN_IDS) {
            val it = seenIds.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
    }

    private fun hydrateSeenIds(context: Context, uid: String) {
        val prefs = context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("seen_$uid", emptySet()).orEmpty()
        synchronized(seenLock) {
            seenIds.clear()
            seenIds.addAll(saved.take(MAX_SEEN_IDS))
        }
    }

    private fun persistSeenIds(context: Context, uid: String) {
        val snap = synchronized(seenLock) {
            seenIds.toList().takeLast(MAX_SEEN_IDS).toSet()
        }
        context.getSharedPreferences(PREFS_SEEN, Context.MODE_PRIVATE)
            .edit()
            .putStringSet("seen_$uid", snap)
            .apply()
    }
}
