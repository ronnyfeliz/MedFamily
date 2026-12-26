package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.FamilyPresenceSummary
import com.feliz.medfamilia.data.model.PresenceSessionEntry
import com.feliz.medfamilia.data.model.PresenceStatus
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.ResolvedMemberPresence
import com.feliz.medfamilia.data.model.User
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object PresenceEvaluator {

    const val HEARTBEAT_INTERVAL_MS = 20_000L
    const val SESSION_LEASE_TTL_MS = 50_000L
    const val RECENTLY_ACTIVE_WINDOW_MS = 15L * 60_000L
    const val DEFAULT_AWAY_THRESHOLD_MS = 5L * 60_000L
    const val INTERACTION_THROTTLE_MS = 5_000L

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-ES"))
    private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("es-ES"))

    fun parseVisibilityMode(raw: String): PresenceVisibilityMode =
        PresenceVisibilityMode.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            ?: PresenceVisibilityMode.ALL_FAMILIES

    fun isSessionLive(
        entry: PresenceSessionEntry,
        visibility: PresenceVisibilityMode,
        familyId: String,
        nowMillis: Long
    ): Boolean {
        if (visibility == PresenceVisibilityMode.HIDDEN) return false
        if (entry.expiresAtMillis <= 0L || nowMillis > entry.expiresAtMillis) return false
        if (entry.lastHeartbeatMillis <= 0L) return false
        return when (visibility) {
            PresenceVisibilityMode.ALL_FAMILIES -> true
            PresenceVisibilityMode.CHAT_ONLY ->
                entry.inChat && (entry.activeFamilyId.isBlank() || entry.activeFamilyId == familyId)
            PresenceVisibilityMode.HIDDEN -> false
        }
    }

    fun resolveMemberPresence(
        uid: String,
        displayName: String,
        username: String = "",
        userForAvatar: User? = null,
        memberRole: String = "cuidador",
        presenceDoc: FamilyMemberPresenceDoc?,
        familyId: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ResolvedMemberPresence {
        val visibility = parseVisibilityMode(presenceDoc?.visibilityMode.orEmpty())
        if (visibility == PresenceVisibilityMode.HIDDEN) {
            // Nunca exponer ni timestamps ni indicadores que permitan inferir conexion cuando esta oculto.
            return ResolvedMemberPresence(
                uid = uid,
                displayName = displayName,
                username = username,
                userForAvatar = userForAvatar,
                memberRole = memberRole,
                status = PresenceStatus.OFFLINE,
                lastSeenAtMillis = 0L,
                lastSeenDisplay = "",
                activeSessionCount = 0,
                isHiddenByPrivacy = true
            )
        }

        val liveSessions = presenceDoc?.sessions?.values
            ?.filter { isSessionLive(it, visibility, familyId, nowMillis) }
            .orEmpty()

        if (liveSessions.isNotEmpty()) {
            val awayThreshold = (presenceDoc?.awayThresholdMillis ?: DEFAULT_AWAY_THRESHOLD_MS)
                .coerceIn(60_000L, 60L * 60_000L)
            val isAnySessionActive = liveSessions.any { session ->
                val refTs = if (session.lastInteractionMillis > 0L) {
                    session.lastInteractionMillis
                } else {
                    session.lastHeartbeatMillis
                }
                (nowMillis - refTs) < awayThreshold
            }
            return ResolvedMemberPresence(
                uid = uid,
                displayName = displayName,
                username = username,
                userForAvatar = userForAvatar,
                memberRole = memberRole,
                status = if (isAnySessionActive) PresenceStatus.ONLINE else PresenceStatus.AWAY,
                lastSeenAtMillis = 0L,
                lastSeenDisplay = "",
                activeSessionCount = liveSessions.size,
                isHiddenByPrivacy = false
            )
        }

        val sessionHeartbeatFallback = if (visibility == PresenceVisibilityMode.ALL_FAMILIES) {
            presenceDoc?.sessions?.values?.maxOfOrNull { it.lastHeartbeatMillis } ?: 0L
        } else {
            0L
        }
        val lastSeen = maxOf(
            presenceDoc?.lastDisconnectedAtMillis ?: 0L,
            sessionHeartbeatFallback
        ).coerceAtMost(nowMillis)

        val status = if (lastSeen > 0L && (nowMillis - lastSeen) in 0L..RECENTLY_ACTIVE_WINDOW_MS) {
            PresenceStatus.RECENTLY_ACTIVE
        } else {
            PresenceStatus.OFFLINE
        }

        return ResolvedMemberPresence(
            uid = uid,
            displayName = displayName,
            username = username,
            userForAvatar = userForAvatar,
            memberRole = memberRole,
            status = status,
            lastSeenAtMillis = lastSeen,
            lastSeenDisplay = formatLastSeen(lastSeen, nowMillis, zoneId),
            activeSessionCount = 0,
            isHiddenByPrivacy = false
        )
    }

    fun buildFamilyPresenceSummary(
        familyId: String,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        presenceByUid: Map<String, FamilyMemberPresenceDoc>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): FamilyPresenceSummary {
        val uniqueMembers = members
            .filter { it.uid.isNotBlank() }
            .distinctBy { it.uid }

        val resolved = uniqueMembers.map { member ->
            val user = memberProfiles[member.uid]?.let { parsed ->
                parsed.copy(userId = parsed.userId.ifBlank { member.uid })
            }
            val cleanName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = member.name,
                knownUid = member.uid,
                resolvedProfiles = if (user != null) mapOf(member.uid to user.nombre) else emptyMap()
            )
            val username = user?.username.orEmpty()
            val safeUserForAvatar = user ?: User(
                userId = member.uid,
                nombre = if (UserDisplayNameResolver.isValidDisplayName(cleanName, member.uid)) cleanName else "",
                username = username
            )
            resolveMemberPresence(
                uid = member.uid,
                displayName = cleanName,
                username = username,
                userForAvatar = safeUserForAvatar,
                memberRole = member.role,
                presenceDoc = presenceByUid[member.uid],
                familyId = familyId,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        }

        val connected = resolved
            .filter { it.status == PresenceStatus.ONLINE || it.status == PresenceStatus.AWAY }
            .sortedWith(compareBy<ResolvedMemberPresence> { it.status.priority }.thenBy { it.displayName.lowercase() })

        val disconnected = resolved
            .filter { it.status == PresenceStatus.RECENTLY_ACTIVE || it.status == PresenceStatus.OFFLINE }
            .sortedWith(
                compareBy<ResolvedMemberPresence> { it.status.priority }
                    .thenByDescending { it.lastSeenAtMillis }
                    .thenBy { it.displayName.lowercase() }
            )

        return FamilyPresenceSummary(
            familyId = familyId,
            onlineCount = connected.size,
            activeOnlineCount = connected.count { it.status == PresenceStatus.ONLINE },
            totalMembersCount = resolved.size,
            connectedMembers = connected,
            disconnectedMembers = disconnected
        )
    }

    fun formatOnlineCountLabel(onlineCount: Int): String =
        "${onlineCount.coerceAtLeast(0)} en línea"

    fun formatMemberCountLabel(count: Int): String {
        val safe = count.coerceAtLeast(0)
        return if (safe == 1) "1 integrante" else "$safe integrantes"
    }

    fun formatOnlineOfTotalLabel(onlineCount: Int, totalCount: Int): String =
        "${formatOnlineCountLabel(onlineCount)} de ${formatMemberCountLabel(totalCount)}"

    fun formatLastSeen(
        lastSeenMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (lastSeenMillis <= 0L) return ""
        val elapsedMs = (nowMillis - lastSeenMillis).coerceAtLeast(0L)
        val minutes = elapsedMs / 60_000L
        if (minutes < 1L) return "Última conexión: hace unos momentos"
        if (minutes < 60L) return "Última conexión: hace $minutes min"
        val zdt = Instant.ofEpochMilli(lastSeenMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val timeStr = zdt.toLocalTime().format(timeFormatter)
        return when (val date = zdt.toLocalDate()) {
            today -> "Última conexión: hoy a las $timeStr"
            today.minusDays(1) -> "Última conexión: ayer a las $timeStr"
            else -> "Última conexión: ${date.format(dateFormatter)} $timeStr"
        }
    }

    /**
     * Etiqueta compacta para las tarjetas de integrantes en "Información del grupo":
     * "En línea", "Ausente", "Última vez: hoy, 2:43 p. m.", "Última vez: ayer, ..." o fecha.
     * Devuelve cadena vacía cuando la privacidad oculta el estado o no hay registro.
     */
    fun formatGroupMemberPresenceLabel(
        presence: ResolvedMemberPresence,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (presence.isHiddenByPrivacy) return ""
        return when (presence.status) {
            PresenceStatus.ONLINE -> "En línea"
            PresenceStatus.AWAY -> "Ausente"
            PresenceStatus.RECENTLY_ACTIVE,
            PresenceStatus.OFFLINE -> formatLastSeenCompact(presence.lastSeenAtMillis, nowMillis, zoneId)
        }
    }

    fun formatLastSeenCompact(
        lastSeenMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (lastSeenMillis <= 0L) return ""
        val zdt = Instant.ofEpochMilli(lastSeenMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val rawTime = zdt.toLocalTime().format(timeFormatter)
            .replace("\u00A0", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val timeStr = rawTime
            .replace(Regex("(?i)\\bam\\b"), "a. m.")
            .replace(Regex("(?i)\\bpm\\b"), "p. m.")
        return when (val date = zdt.toLocalDate()) {
            today -> "Última vez: hoy, $timeStr"
            today.minusDays(1) -> "Última vez: ayer, $timeStr"
            else -> "Última vez: ${date.format(dateFormatter)}, $timeStr"
        }
    }

    fun localizedStatusLabel(context: Context, status: PresenceStatus): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return when (status) {
            PresenceStatus.ONLINE -> ctx.getString(R.string.pres_status_online)
            PresenceStatus.AWAY -> ctx.getString(R.string.pres_status_away)
            PresenceStatus.RECENTLY_ACTIVE -> ctx.getString(R.string.pres_status_recent)
            PresenceStatus.OFFLINE -> ctx.getString(R.string.pres_status_offline)
        }
    }

    fun formatOnlineCountLabel(context: Context, onlineCount: Int): String {
        val safe = onlineCount.coerceAtLeast(0)
        return AppLocaleManager.localizedContext(context).resources
            .getQuantityString(R.plurals.pres_online_count, safe, safe)
    }

    fun formatMemberCountLabel(context: Context, count: Int): String {
        val safe = count.coerceAtLeast(0)
        return AppLocaleManager.localizedContext(context).resources
            .getQuantityString(R.plurals.pres_member_count, safe, safe)
    }

    fun formatOnlineOfTotalLabel(context: Context, onlineCount: Int, totalCount: Int): String {
        val ctx = AppLocaleManager.localizedContext(context)
        return ctx.getString(
            R.string.pres_online_of_total_fmt,
            formatOnlineCountLabel(ctx, onlineCount),
            formatMemberCountLabel(ctx, totalCount)
        )
    }

    fun formatLastSeen(
        context: Context,
        lastSeenMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (lastSeenMillis <= 0L) return ""
        val ctx = AppLocaleManager.localizedContext(context)
        val elapsedMs = (nowMillis - lastSeenMillis).coerceAtLeast(0L)
        val minutes = elapsedMs / 60_000L
        if (minutes < 1L) return ctx.getString(R.string.pres_last_conn_moments)
        if (minutes < 60L) return ctx.getString(R.string.pres_last_conn_min_fmt, minutes.toInt())
        val locale = AppLocaleManager.activeLocale()
        val zdt = Instant.ofEpochMilli(lastSeenMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val timeStr = zdt.toLocalTime().format(DateTimeFormatter.ofPattern("h:mm a", locale))
        val dateStr = zdt.toLocalDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy", locale))
        return when (zdt.toLocalDate()) {
            today -> ctx.getString(R.string.pres_last_conn_today_fmt, timeStr)
            today.minusDays(1) -> ctx.getString(R.string.pres_last_conn_yesterday_fmt, timeStr)
            else -> ctx.getString(R.string.pres_last_conn_date_fmt, dateStr, timeStr)
        }
    }

    fun formatGroupMemberPresenceLabel(
        context: Context,
        presence: ResolvedMemberPresence,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (presence.isHiddenByPrivacy) return ""
        val ctx = AppLocaleManager.localizedContext(context)
        return when (presence.status) {
            PresenceStatus.ONLINE -> ctx.getString(R.string.pres_status_online)
            PresenceStatus.AWAY -> ctx.getString(R.string.pres_status_away)
            PresenceStatus.RECENTLY_ACTIVE,
            PresenceStatus.OFFLINE -> formatLastSeenCompact(ctx, presence.lastSeenAtMillis, nowMillis, zoneId)
        }
    }

    fun formatLastSeenCompact(
        context: Context,
        lastSeenMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (lastSeenMillis <= 0L) return ""
        val ctx = AppLocaleManager.localizedContext(context)
        val locale = AppLocaleManager.activeLocale()
        val zdt = Instant.ofEpochMilli(lastSeenMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val rawTime = zdt.toLocalTime().format(DateTimeFormatter.ofPattern("h:mm a", locale))
            .replace("\u00A0", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val timeStr = if (locale.language == AppLocaleManager.LANG_ES) {
            rawTime
                .replace(Regex("(?i)\\bam\\b"), "a. m.")
                .replace(Regex("(?i)\\bpm\\b"), "p. m.")
        } else {
            rawTime
        }
        val dateStr = zdt.toLocalDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy", locale))
        return when (zdt.toLocalDate()) {
            today -> ctx.getString(R.string.pres_last_compact_today_fmt, timeStr)
            today.minusDays(1) -> ctx.getString(R.string.pres_last_compact_yesterday_fmt, timeStr)
            else -> ctx.getString(R.string.pres_last_compact_date_fmt, dateStr, timeStr)
        }
    }
}
