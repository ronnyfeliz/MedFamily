package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AuditLogParserTest {

    @Test
    fun `reproduces_two_auto_miss_docs_without_auditId_and_generates_unique_keys`() {
        // Exact production shape captured from Firestore audit_logs (missing auditId, result, userName; uses logId)
        val doc1 = mapOf<String, Any?>(
            "logId" to "auto_miss_35b6d1f4_e3c12cc6_2026-12-25",
            "action" to "auto_close_missed_24h",
            "entityType" to "medication_log",
            "entityId" to "35b6d1f4_e3c12cc6_2026-12-25",
            "entityName" to "LA VERDE",
            "familyId" to "fam1",
            "userId" to "uid1",
            "beforeState" to "estado=pendiente",
            "afterState" to "estado=olvidado; missedSource=AUTO_24H; stockDeducted=0",
            "reason" to "Automático: no se registró en 24 h",
            "details" to "Cierre automático tras 24 h sin registro (sin descuento de stock).",
            "timestamp" to 1798260000000L
        )
        val doc2 = doc1 + mapOf(
            "logId" to "auto_miss_621b4f96_e27dadaf_2026-12-25",
            "entityId" to "621b4f96_e27dadaf_2026-12-25",
            "timestamp" to 1798263600000L
        )

        val parsed1 = AuditLogParser.parseMap("auto_miss_35b6d1f4_e3c12cc6_2026-12-25", doc1)
        val parsed2 = AuditLogParser.parseMap("auto_miss_621b4f96_e27dadaf_2026-12-25", doc2)
        assertNotNull(parsed1)
        assertNotNull(parsed2)
        assertEquals("auto_miss_35b6d1f4_e3c12cc6_2026-12-25", parsed1!!.auditId)
        assertEquals("auto_miss_621b4f96_e27dadaf_2026-12-25", parsed2!!.auditId)
        assertEquals("ok", parsed1.result)

        val list = AuditLogParser.normalizeAndSort(listOf(parsed1, parsed2))
        assertEquals(parsed2.auditId, list.first().auditId)
        val keys = list.mapIndexed { idx, log -> AuditLogParser.uniqueListKey(log, idx) }
        assertEquals(2, keys.toSet().size)
    }

    @Test
    fun `handles_blank_duplicate_auditIds_and_malformed_field_types_without_throwing`() {
        val dupA = AuditLogParser.parseMap("", mapOf("auditId" to "", "timestamp" to "1798260000000", "entityName" to 123))
        val dupB = AuditLogParser.parseMap("", mapOf("auditId" to null, "timestamp" to "not_a_number", "details" to listOf("x")))
        val dateTs = AuditLogParser.parseMap("d3", mapOf("timestamp" to Date(1700000000000L), "action" to "restore"))
        val mapTs = AuditLogParser.parseMap("d4", mapOf("timestamp" to mapOf("seconds" to 1700000100L), "result" to null))
        val negTs = AuditLogParser.parseMap("d5", mapOf("timestamp" to -50L))
        val sameIdA = AuditLogParser.parseMap("same", mapOf("auditId" to "dup_id", "timestamp" to 10L))
        val sameIdB = AuditLogParser.parseMap("same", mapOf("auditId" to "dup_id", "timestamp" to 20L))

        val items = listOfNotNull(dupA, dupB, dateTs, mapTs, negTs, sameIdA, sameIdB)
        assertEquals(7, items.size)
        assertEquals(1798260000000L, dupA!!.timestamp)
        assertEquals("123", dupA.entityName)
        assertEquals(0L, dupB!!.timestamp)
        assertEquals(1700000000000L, dateTs!!.timestamp)
        assertEquals(1700000100000L, mapTs!!.timestamp)
        assertEquals("ok", mapTs.result)
        assertEquals(0L, negTs!!.timestamp)

        val keys = items.mapIndexed { idx, log -> AuditLogParser.uniqueListKey(log, idx) }
        assertEquals(items.size, keys.toSet().size)
        assertTrue(keys.none { it.isBlank() })
    }
}
