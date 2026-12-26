package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.PresenceSessionEntry
import com.feliz.medfamilia.data.model.PresenceStatus
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresenceEvaluatorTest {

    @Test
    fun `multiple active sessions for the same user count once and prefer ONLINE over AWAY`() {
        val now = 1_700_000_000_000L
        val members = listOf(
            FamilyMember(uid = "u1", name = "Ronny", role = "admin"),
            FamilyMember(uid = "u2", name = "Ana", role = "cuidador"),
            FamilyMember(uid = "u2", name = "Ana", role = "cuidador") // duplicate member list entry guard
        )
        val profiles = mapOf(
            "u1" to User(userId = "u1", nombre = "Ronny Feliz", username = "ronnyf"),
            "u2" to User(userId = "u2", nombre = "Ana Pérez", username = "anap")
        )
        val docs = mapOf(
            "u1" to FamilyMemberPresenceDoc(
                uid = "u1",
                familyId = "fam1",
                visibilityMode = PresenceVisibilityMode.ALL_FAMILIES.name,
                awayThresholdMillis = 5 * 60_000L,
                sessions = mapOf(
                    "android_1" to PresenceSessionEntry(
                        sessionId = "android_1",
                        platform = "ANDROID",
                        lastHeartbeatMillis = now - 5_000L,
                        lastInteractionMillis = now - 10 * 60_000L, // idle on phone
                        expiresAtMillis = now + 30_000L
                    ),
                    "web_2" to PresenceSessionEntry(
                        sessionId = "web_2",
                        platform = "WEB",
                        lastHeartbeatMillis = now - 3_000L,
                        lastInteractionMillis = now - 2_000L, // actively interacting on web
                        expiresAtMillis = now + 35_000L
                    )
                )
            ),
            "u2" to FamilyMemberPresenceDoc(
                uid = "u2",
                familyId = "fam1",
                visibilityMode = PresenceVisibilityMode.ALL_FAMILIES.name,
                awayThresholdMillis = 5 * 60_000L,
                sessions = mapOf(
                    "android_u2" to PresenceSessionEntry(
                        sessionId = "android_u2",
                        lastHeartbeatMillis = now - 5_000L,
                        lastInteractionMillis = now - 6 * 60_000L, // away >= 5m even with fresh heartbeat
                        expiresAtMillis = now + 40_000L
                    )
                )
            )
        )

        val summary = PresenceEvaluator.buildFamilyPresenceSummary(
            familyId = "fam1",
            members = members,
            memberProfiles = profiles,
            presenceByUid = docs,
            nowMillis = now
        )

        assertEquals(2, summary.totalMembersCount)
        assertEquals(2, summary.onlineCount) // u1 counted once + u2 counted once
        assertEquals(1, summary.activeOnlineCount)
        assertEquals(listOf("u1", "u2"), summary.connectedMembers.map { it.uid })
        assertEquals(PresenceStatus.ONLINE, summary.connectedMembers[0].status)
        assertEquals(PresenceStatus.AWAY, summary.connectedMembers[1].status)
    }

    @Test
    fun `expired lease prevents ghost connections and classifies recently active vs offline`() {
        val now = 1_700_000_000_000L
        val members = listOf(
            FamilyMember(uid = "u_recent", name = "Carlos"),
            FamilyMember(uid = "u_old", name = "María")
        )
        val docs = mapOf(
            "u_recent" to FamilyMemberPresenceDoc(
                uid = "u_recent",
                familyId = "fam1",
                sessions = mapOf(
                    "s1" to PresenceSessionEntry(
                        sessionId = "s1",
                        lastHeartbeatMillis = now - 4 * 60_000L,
                        lastInteractionMillis = now - 4 * 60_000L,
                        expiresAtMillis = now - 10_000L // expired lease
                    )
                ),
                lastDisconnectedAtMillis = now - 3 * 60_000L // 3 min ago => RECENTLY_ACTIVE
            ),
            "u_old" to FamilyMemberPresenceDoc(
                uid = "u_old",
                familyId = "fam1",
                lastDisconnectedAtMillis = now - 45 * 60_000L // 45 min ago => OFFLINE
            )
        )

        val summary = PresenceEvaluator.buildFamilyPresenceSummary(
            familyId = "fam1",
            members = members,
            memberProfiles = emptyMap(),
            presenceByUid = docs,
            nowMillis = now
        )

        assertEquals(0, summary.onlineCount)
        assertEquals(2, summary.disconnectedMembers.size)
        assertEquals(PresenceStatus.RECENTLY_ACTIVE, summary.disconnectedMembers[0].status)
        assertEquals("Última conexión: hace 3 min", summary.disconnectedMembers[0].lastSeenDisplay)
        assertEquals(PresenceStatus.OFFLINE, summary.disconnectedMembers[1].status)
        assertEquals("Última conexión: hace 45 min", summary.disconnectedMembers[1].lastSeenDisplay)
    }

    @Test
    fun `chat-only mode and hidden privacy strictly hide presence and prevent indirect leaks`() {
        val now = 1_700_000_000_000L
        val members = listOf(
            FamilyMember(uid = "u_hidden", name = "Elena"),
            FamilyMember(uid = "u_chat", name = "Luis")
        )
        val docs = mapOf(
            "u_hidden" to FamilyMemberPresenceDoc(
                uid = "u_hidden",
                familyId = "fam1",
                visibilityMode = PresenceVisibilityMode.HIDDEN.name,
                sessions = mapOf(
                    "s1" to PresenceSessionEntry(
                        sessionId = "s1",
                        lastHeartbeatMillis = now - 1000L,
                        lastInteractionMillis = now - 1000L,
                        expiresAtMillis = now + 30_000L
                    )
                ),
                lastDisconnectedAtMillis = now - 60_000L
            ),
            "u_chat" to FamilyMemberPresenceDoc(
                uid = "u_chat",
                familyId = "fam1",
                visibilityMode = PresenceVisibilityMode.CHAT_ONLY.name,
                sessions = mapOf(
                    "s2" to PresenceSessionEntry(
                        sessionId = "s2",
                        inChat = true,
                        activeFamilyId = "fam1",
                        lastHeartbeatMillis = now - 2_000L,
                        lastInteractionMillis = now - 2_000L,
                        expiresAtMillis = now + 40_000L
                    )
                )
            )
        )

        val fam1Summary = PresenceEvaluator.buildFamilyPresenceSummary(
            familyId = "fam1",
            members = members,
            memberProfiles = emptyMap(),
            presenceByUid = docs,
            nowMillis = now
        )
        assertEquals(1, fam1Summary.onlineCount)
        assertEquals(listOf("u_chat"), fam1Summary.connectedMembers.map { it.uid })

        val hidden = fam1Summary.disconnectedMembers.first()
        assertEquals("u_hidden", hidden.uid)
        assertTrue(hidden.isHiddenByPrivacy)
        assertEquals(PresenceStatus.OFFLINE, hidden.status)
        assertEquals(0L, hidden.lastSeenAtMillis)
        assertEquals("", hidden.lastSeenDisplay)

        // When Luis's session is open in fam1, fam2 MUST NOT count Luis as online in CHAT_ONLY mode
        val fam2Summary = PresenceEvaluator.buildFamilyPresenceSummary(
            familyId = "fam2",
            members = listOf(FamilyMember(uid = "u_chat", name = "Luis")),
            memberProfiles = emptyMap(),
            presenceByUid = docs,
            nowMillis = now
        )
        assertEquals(0, fam2Summary.onlineCount)
        assertFalse(fam2Summary.connectedMembers.any())
    }

    @Test
    fun `formatOnlineAndMemberLabels use correct singular and plural forms`() {
        assertEquals("0 en línea", PresenceEvaluator.formatOnlineCountLabel(0))
        assertEquals("0 en línea", PresenceEvaluator.formatOnlineCountLabel(-2))
        assertEquals("1 en línea", PresenceEvaluator.formatOnlineCountLabel(1))
        assertEquals("4 en línea", PresenceEvaluator.formatOnlineCountLabel(4))

        assertEquals("0 integrantes", PresenceEvaluator.formatMemberCountLabel(0))
        assertEquals("1 integrante", PresenceEvaluator.formatMemberCountLabel(1))
        assertEquals("4 integrantes", PresenceEvaluator.formatMemberCountLabel(4))

        assertEquals("1 en línea de 1 integrante", PresenceEvaluator.formatOnlineOfTotalLabel(1, 1))
        assertEquals("1 en línea de 4 integrantes", PresenceEvaluator.formatOnlineOfTotalLabel(1, 4))
        assertEquals("0 en línea de 2 integrantes", PresenceEvaluator.formatOnlineOfTotalLabel(0, 2))
    }

    @Test
    fun `formatGroupMemberPresenceLabel shows online, today, yesterday, date, and hides when private`() {
        val zone = java.time.ZoneId.of("America/Santo_Domingo")
        val now = java.time.ZonedDateTime.of(2026, 12, 23, 16, 0, 0, 0, zone).toInstant().toEpochMilli()
        val today243Pm = java.time.ZonedDateTime.of(2026, 12, 23, 14, 43, 0, 0, zone).toInstant().toEpochMilli()
        val yesterday915Am = java.time.ZonedDateTime.of(2026, 12, 22, 9, 15, 0, 0, zone).toInstant().toEpochMilli()
        val olderDate = java.time.ZonedDateTime.of(2026, 12, 10, 18, 5, 0, 0, zone).toInstant().toEpochMilli()

        val online = PresenceEvaluator.resolveMemberPresence(
            uid = "u1", displayName = "Ana",
            presenceDoc = FamilyMemberPresenceDoc(
                uid = "u1", familyId = "f1",
                visibilityMode = PresenceVisibilityMode.ALL_FAMILIES.name,
                sessions = mapOf("s1" to PresenceSessionEntry("s1", lastHeartbeatMillis = now - 2000L, lastInteractionMillis = now - 2000L, expiresAtMillis = now + 30000L))
            ),
            familyId = "f1", nowMillis = now, zoneId = zone
        )
        assertEquals("En línea", PresenceEvaluator.formatGroupMemberPresenceLabel(online, now, zone))

        val hidden = PresenceEvaluator.resolveMemberPresence(
            uid = "u2", displayName = "Luis",
            presenceDoc = FamilyMemberPresenceDoc(
                uid = "u2", familyId = "f1",
                visibilityMode = PresenceVisibilityMode.HIDDEN.name,
                lastDisconnectedAtMillis = today243Pm
            ),
            familyId = "f1", nowMillis = now, zoneId = zone
        )
        assertEquals("", PresenceEvaluator.formatGroupMemberPresenceLabel(hidden, now, zone))

        val todayLabel = PresenceEvaluator.formatLastSeenCompact(today243Pm, now, zone)
        assertTrue("Expected today label, got: $todayLabel", todayLabel.startsWith("Última vez: hoy, 2:43"))
        val yestLabel = PresenceEvaluator.formatLastSeenCompact(yesterday915Am, now, zone)
        assertTrue("Expected yesterday label, got: $yestLabel", yestLabel.startsWith("Última vez: ayer, 9:15"))
        val dateLabel = PresenceEvaluator.formatLastSeenCompact(olderDate, now, zone)
        assertTrue("Expected date label, got: $dateLabel", dateLabel.startsWith("Última vez: 10/12/2026, 6:05"))
        assertEquals("", PresenceEvaluator.formatLastSeenCompact(0L, now, zone))
    }
}
