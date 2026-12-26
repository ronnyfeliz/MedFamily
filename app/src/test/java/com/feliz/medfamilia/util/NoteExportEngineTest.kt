package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteExportFormat
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteLinkAttachment
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteRevision
import com.feliz.medfamilia.data.model.NoteRevisionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class NoteExportEngineTest {

    @Test
    fun `sanitizeFileName removes path traversal and invalid filesystem characters`() {
        assertEquals("Control_de_presion_12", NoteExportEngine.sanitizeFileName("../Control de presión: *12?<>|"))
        assertEquals("Nota", NoteExportEngine.sanitizeFileName("...///   "))
    }

    @Test
    fun `filterAuthorizedNotes strips another user's private chat note even from family admin`() {
        val fam = Family(familyId = "fam1", name = "Orquídea", ownerId = "admin1", createdBy = "admin1", chatActive = true)
        val adminMem = FamilyMember(uid = "admin1", role = "admin", name = "Admin")
        val memberMem = FamilyMember(uid = "mem2", role = "cuidador", name = "María")

        val myNote = MedicalOrPersonalNote(
            noteId = "n_pub",
            title = "Indicaciones generales",
            content = "Tomar con agua",
            contextType = NoteContextType.FAMILY_CHAT.name,
            familyId = "fam1",
            familyName = "Orquídea",
            creatorUid = "mem2",
            privacyMode = NotePrivacyMode.FAMILY_PUBLIC.name
        )
        val otherPrivate = MedicalOrPersonalNote(
            noteId = "n_priv",
            title = "Diario confidencial de María",
            content = "SECRETO_NO_EXPORTAR",
            contextType = NoteContextType.FAMILY_CHAT.name,
            familyId = "fam1",
            familyName = "Orquídea",
            creatorUid = "mem2",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name
        )
        val genMine = MedicalOrPersonalNote(
            noteId = "n_gen",
            title = "Pendiente propio",
            content = "Comprar receta",
            contextType = NoteContextType.GENERAL.name,
            creatorUid = "admin1",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name
        )

        val res = NoteExportEngine.filterAuthorizedNotes(
            notes = listOf(myNote, otherPrivate, genMine),
            uid = "admin1",
            familiesMap = mapOf("fam1" to fam),
            membersByFamily = mapOf("fam1" to adminMem)
        )
        assertEquals(listOf("n_pub", "n_gen"), res.authorizedNotes.map { it.noteId })
        assertEquals(1, res.skippedUnauthorizedCount)

        // Meanwhile creator mem2 CAN export their own private note
        val memRes = NoteExportEngine.filterAuthorizedNotes(
            notes = listOf(otherPrivate),
            uid = "mem2",
            familiesMap = mapOf("fam1" to fam),
            membersByFamily = mapOf("fam1" to memberMem)
        )
        assertEquals(listOf("n_priv"), memRes.authorizedNotes.map { it.noteId })
    }

    @Test
    fun `txt and json formatters include metadata, escaped content, https links, and revisions`() {
        val note = MedicalOrPersonalNote(
            noteId = "n_100",
            title = "Notas \"Control\" Marzo",
            content = "Línea 1\nLínea 2 \"con comillas\"",
            contextType = NoteContextType.GENERAL.name,
            creatorUid = "u1",
            creatorName = "Ana",
            lastModifiedByName = "Ana",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name,
            colorKey = "MINT",
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_500_000L,
            version = 2,
            attachedLinks = listOf(
                NoteLinkAttachment(id = "l1", url = "https://medlineplus.gov/guia.pdf", title = "Guía oficial")
            )
        )
        val rev = NoteRevision(
            revisionId = "r1",
            noteId = "n_100",
            versionNumber = 2,
            revisionType = NoteRevisionType.CONTENT_EDITED.name,
            actorUid = "u1",
            actorName = "Ana",
            timestampMillis = 1_700_000_500_000L,
            summary = "Se ampliaron indicaciones"
        )

        val txt = NoteExportEngine.formatNoteAsTxt(note, "Cuidados", listOf(rev), 1_700_001_000_000L)
        assertTrue(txt.contains("Notas \"Control\" Marzo"))
        assertTrue(txt.contains("https://medlineplus.gov/guia.pdf"))
        assertTrue(txt.contains("Cuidados"))
        assertTrue(txt.contains("Se ampliaron indicaciones"))

        val json = NoteExportEngine.formatNoteAsJson(note, "Cuidados", listOf(rev), 1_700_001_000_000L)
        assertTrue(json.contains("\"schema\": \"medfamily.note.export.v1\""))
        assertTrue(json.contains("Línea 1\\nLínea 2 \\\"con comillas\\\""))
        assertTrue(json.contains("\"url\": \"https://medlineplus.gov/guia.pdf\""))
    }

    @Test
    fun `writeGroupsZipToStream organizes notes into group folders, handles collisions, and includes index`() {
        val grpA = NoteGroup(groupId = "g1", name = "Consultas: Abril")
        val grpB = NoteGroup(groupId = "g2", name = "Laboratorio")
        val n1 = MedicalOrPersonalNote(noteId = "id_aaa111", title = "Resumen", content = "Primero", groupId = "g1")
        val n2 = MedicalOrPersonalNote(noteId = "id_bbb222", title = "Resumen", content = "Segundo", groupId = "g1")
        val n3 = MedicalOrPersonalNote(noteId = "id_ccc333", title = "Sin clasificar", content = "Tercero", groupId = "")
        val nExcluded = MedicalOrPersonalNote(noteId = "id_ddd444", title = "Otro grupo", content = "No pedido", groupId = "g2")

        val baos = ByteArrayOutputStream()
        var lastProgress = 0 to 0
        val count = NoteExportEngine.writeGroupsZipToStream(
            outputStream = baos,
            notes = listOf(n1, n2, n3, nExcluded),
            groupsById = mapOf("g1" to grpA, "g2" to grpB),
            selectedGroupIds = setOf("g1"),
            includeUngrouped = true,
            internalFormat = NoteExportFormat.JSON,
            exportedAtMillis = 1_700_001_000_000L,
            noteBytesProvider = { n, grpLabel, revs ->
                NoteExportEngine.formatNoteAsJson(n, grpLabel, revs, 1_700_001_000_000L).toByteArray(Charsets.UTF_8)
            },
            onProgress = { d, t -> lastProgress = d to t }
        )

        assertEquals(3, count)
        assertEquals(3 to 3, lastProgress)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("Indice.json"))
        assertTrue(entries.keys.any { it.startsWith("Consultas_Abril/") && it.endsWith(".json") })
        assertTrue(entries.keys.any { it.startsWith("Sin_grupo/") && it.endsWith(".json") })
        assertEquals(2, entries.keys.count { it.startsWith("Consultas_Abril/") })
        assertFalse(entries.keys.any { it.startsWith("Laboratorio/") })
        assertTrue(entries["Indice.json"]!!.contains("\"totalNotes\": 3"))
    }
}
