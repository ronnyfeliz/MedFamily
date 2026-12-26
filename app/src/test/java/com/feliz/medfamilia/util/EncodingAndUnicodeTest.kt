package com.feliz.medfamilia.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

class EncodingAndUnicodeTest {

    @Test
    fun `unescapeHtmlEntities decodes spanish accents typography and supplementary emojis`() {
        val raw = "&iexcl;Hola &aacute;&eacute;&iacute;&oacute;&uacute;&uuml;&ntilde; &amp; &iquest;Dr. Mu&ntilde;oz &mdash; &#128138; &#x1FA7A;&hellip;!"
        val clean = ChatOnlineLinkParser.unescapeHtmlEntities(raw)
        assertEquals("¡Hola áéíóúüñ & ¿Dr. Muñoz — 💊 🩺…!", clean)
        assertFalse(clean.contains('\uFFFD'))
    }

    @Test
    fun `unescapeHtmlEntities keeps single-pass escaping and drops surrogate codepoints`() {
        val raw = "&amp;lt;tag&amp;gt; &#55296; &#xDFFF; <b>Texto &oacute;ptimo</b>"
        val keptTags = ChatOnlineLinkParser.unescapeHtmlEntities(raw, stripTags = false)
        assertEquals("&lt;tag&gt; <b>Texto óptimo</b>", keptTags)

        val stripped = ChatOnlineLinkParser.unescapeHtmlEntities(raw, stripTags = true)
        assertEquals("&lt;tag&gt; Texto óptimo", stripped)
    }

    @Test
    fun `html charset detection and byte decoding handle utf8 windows1252 iso88591 and partial tails`() {
        val htmlText = "<html><head><meta charset=\"windows-1252\"><title>¿Información médica: “Niño”?</title></head></html>"
        val win1252 = Charset.forName("windows-1252")
        val rawWinBytes = htmlText.toByteArray(win1252)

        assertEquals(win1252, ChatOnlineLinkParser.detectHtmlCharset(rawWinBytes, rawWinBytes.size, "text/html"))
        val decodedWin = ChatOnlineLinkParser.decodeHttpBytes(rawWinBytes, rawWinBytes.size, "text/html", isHtml = true)
        assertEquals(htmlText, decodedWin)
        assertFalse(decodedWin.contains('\uFFFD'))

        val headerIso = "Content-Type: text/html; charset=ISO-8859-1"
        assertEquals(Charsets.ISO_8859_1, ChatOnlineLinkParser.resolveCharsetFromContentType(headerIso))
        val isoBytes = "Receta pediátrica".toByteArray(Charsets.ISO_8859_1)
        val decodedIso = ChatOnlineLinkParser.decodeHttpBytes(isoBytes, isoBytes.size, "text/html; charset=ISO-8859-1", isHtml = true)
        assertEquals("Receta pediátrica", decodedIso)

        val utf8WithBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "Español · Português · 日本語 · 中文 · 한국어 · Русский".toByteArray(Charsets.UTF_8)
        assertEquals(
            "Español · Português · 日本語 · 中文 · 한국어 · Русский",
            ChatOnlineLinkParser.decodeHttpBytes(utf8WithBom, utf8WithBom.size, "text/html", isHtml = true)
        )

        val sample = "Salud 💊".toByteArray(Charsets.UTF_8)
        // Truncate inside the 4-byte 💊 sequence (drop last byte)
        val truncatedLen = sample.size - 1
        val partialDecoded = ChatOnlineLinkParser.decodeHttpBytes(
            sample,
            truncatedLen,
            contentType = "text/html; charset=UTF-8",
            isHtml = true,
            allowPartialTailTrim = true
        )
        assertEquals("Salud ", partialDecoded)
        assertFalse(partialDecoded.contains('\uFFFD'))
    }

    @Test
    fun `content disposition filename decodes rfc5987 utf8 filenames with plus and accents`() {
        val disp = "attachment; filename*=UTF-8''Hist%C3%B3rico%20m%C3%A9dico%20%2B%20receta.pdf"
        assertEquals("Histórico médico + receta.pdf", ChatOnlineLinkParser.extractContentDispositionFileName(disp))

        val quoted = "inline; filename=\"reporte_familiar.pdf\""
        assertEquals("reporte_familiar.pdf", ChatOnlineLinkParser.extractContentDispositionFileName(quoted))
    }

    @Test
    fun `rich preview parses spanish and emoji entities cleanly from html`() {
        val base = ChatOnlineLinkParser.detectFirstWebLink("https://salud.example.org/guia")!!
        val html = """
            <html><head>
            <meta property="og:title" content="Gu&iacute;a cl&iacute;nica &mdash; Pediatría &#x1F48A;" />
            <meta property="og:description" content="&iquest;C&oacute;mo administrar la dosis? Revisi&oacute;n m&eacute;dica." />
            <meta property="og:site_name" content="Cl&iacute;nica San Jos&eacute;" />
            </head></html>
        """.trimIndent()
        val preview = ChatOnlineLinkParser.buildRichPreviewFromHttp(
            base = base,
            responseCode = 200,
            contentType = "text/html; charset=UTF-8",
            htmlBody = html
        )
        assertNotNull(preview)
        assertEquals("Guía clínica — Pediatría 💊", preview!!.title)
        assertEquals("¿Cómo administrar la dosis? Revisión médica.", preview.description)
        assertEquals("Clínica San José", preview.badgeLabel)
        assertEquals(base.kind, preview.kind)
    }

    @Test
    fun `medication catalog and validators keep clean spanish accents without question mark loss`() {
        MedicationCatalog.presentations.forEach { p ->
            listOf(p.form, p.category, p.purchaseUnit, p.inventoryUnit, p.dispenseUnit).forEach { field ->
                assertFalse("Corrupted '?' in $p", field.contains('?'))
                assertFalse("Replacement char in $p", field.contains('\uFFFD'))
            }
        }
        assertEquals("cápsula", MedicationCatalog.byForm("capsula").inventoryUnit)
        assertEquals("Sólidos orales", MedicationCatalog.byForm("tableta").category)
        assertEquals("Líquidos orales", MedicationCatalog.byForm("jarabe").category)
        assertEquals("Óticos", MedicationCatalog.byForm("gotas_oticas").category)
        assertEquals("óvulo", MedicationCatalog.byForm("ovulo").inventoryUnit)
        assertEquals("Transdérmicos", MedicationCatalog.byForm("parche").category)

        val phoneErr = DirectoryValidators.validatePhone("abc", required = true)
        assertNotNull(phoneErr)
        assertTrue(phoneErr!!.contains("Teléfono"))
        assertTrue(phoneErr.contains("válido"))
        assertFalse(phoneErr.contains('?'))
    }

    @Test
    fun `report exports preserve multilingual unicode emojis and punctuation across txt csv json xml and xlsx`() {
        val multilingual = "Español · Português · Français · 日本語 · 中文 · 한국어 · Русский 💊🩺"
        val data = ReportExportData(
            title = "Auditoría Médica — $multilingual",
            period = "01 dic 2026 → 15 dic 2026",
            generatedAt = "15/12/2026 10:30:00",
            scope = "Paciente: José Ángel Núñez | Tratamiento: Rehabilitación «Avanzada»",
            filters = "Estado: Todos",
            totalScheduled = 2,
            completed = 2,
            pending = 0,
            missed = 0,
            outOfSchedule = 0,
            compliancePercent = 100,
            notes = "¿Sin novedades? — Óptimo",
            startDate = "2026-12-01",
            endDate = "2026-12-15",
            periodModality = "Personalizado",
            module = "Tratamientos",
            generatedBy = "Dra. Sofía Peña",
            rows = listOf(
                ReportExportRow(
                    date = "15 dic 2026",
                    time = "08:00",
                    patient = "José Ángel Núñez",
                    treatment = "Rehabilitación «Avanzada»",
                    medication = "Vitamina B12 · Cápsula 💊",
                    status = "Tomado",
                    responsible = "Dra. Sofía Peña",
                    observation = multilingual
                )
            )
        )

        val txt = ReportExporter.buildTxtContent(data)
        val csv = ReportExporter.buildCsvContent(data)
        val json = ReportExporter.buildJsonContent(data)
        val xml = ReportExporter.buildExcelXmlContent(data)
        val xlsxBytes = ReportExporter.buildExcelXlsxBytes(data)

        listOf(txt, csv, json, xml).forEach { content ->
            assertTrue(content.contains("José Ángel Núñez"))
            assertTrue(content.contains(multilingual))
            assertFalse(content.contains('\uFFFD'))
        }

        val xlsxText = buildString {
            ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    append(zis.bufferedReader(Charsets.UTF_8).readText())
                    zis.closeEntry()
                }
            }
        }
        assertTrue(xlsxText.contains("José Ángel Núñez"))
        assertTrue(xlsxText.contains(multilingual))
        assertFalse(xlsxText.contains('\uFFFD'))
    }

    @Test
    fun `source tree maintains strict utf8 without bom replacement chars c1 controls or mojibake`() {
        val root = resolveProjectRoot() ?: return
        val targets = mutableListOf<File>()
        listOf("app/src/main", "app/src/test").forEach { rel ->
            val dir = File(root, rel)
            if (dir.exists()) {
                dir.walkTopDown()
                    .filter { it.isFile && it.extension.lowercase() in setOf("kt", "kts", "xml") }
                    .forEach { targets.add(it) }
            }
        }
        listOf("app/build.gradle.kts", "firestore.rules").forEach { rel ->
            val f = File(root, rel)
            if (f.isFile) targets.add(f)
        }
        assertTrue("Expected source files under $root", targets.isNotEmpty())

        // Built via escapes so this test file never embeds literal mojibake bytes itself.
        val mojibakeMarkers = listOf(
            "\u00C3\u00A1", "\u00C3\u00A9", "\u00C3\u00AD", "\u00C3\u00B3", "\u00C3\u00BA",
            "\u00C3\u00BC", "\u00C3\u00B1", "\u00C3\u2018", "\u00C3\u2030",
            "\u00C2\u00BF", "\u00C2\u00A1",
            "\u00E2\u20AC\u0153", "\u00E2\u20AC\u009D", "\u00E2\u20AC\u00A6", "\u00E2\u20AC\u201D",
            "\u00E2\u2020"
        )
        val c1ControlRegex = Regex("[\\u0080-\\u009F]")
        val urlOrRegexStrip = Regex("(https?|ftp|geo|mailto|tel|medfamily):[^\"\\s]*|Regex\\([^)]*\\)|\\?[A-Za-z_][A-Za-z0-9_]*=" )
        val xmlAttrRefStrip = Regex("\"\\?(?:[A-Za-z0-9_.]+:)?attr/[A-Za-z0-9_.]+\"")
        val inWordQmarkRegex = Regex("[A-Za-zÁÉÍÓÚáéíóúñÑ]\\?[A-Za-zÁÉÍÓÚáéíóúñÑ]|\\?\\?[\\?A-Za-z]|\"\\?[A-Za-z]")
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        val violations = mutableListOf<String>()
        for (file in targets) {
            val raw = file.readBytes()
            if (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) {
                violations.add("UTF-8 BOM in ${file.relativeTo(root)}")
            }
            val text = try {
                utf8Decoder.reset()
                utf8Decoder.decode(ByteBuffer.wrap(raw)).toString()
            } catch (e: Exception) {
                violations.add("Invalid UTF-8 in ${file.relativeTo(root)}: ${e.message}")
                continue
            }
            text.lineSequence().forEachIndexed { idx, line ->
                val lineNo = idx + 1
                if (line.contains('\uFFFD')) {
                    violations.add("U+FFFD in ${file.relativeTo(root)}:$lineNo")
                }
                if (c1ControlRegex.containsMatchIn(line)) {
                    violations.add("C1 control in ${file.relativeTo(root)}:$lineNo")
                }
                for (marker in mojibakeMarkers) {
                    if (line.contains(marker)) {
                        violations.add("Mojibake ($marker) in ${file.relativeTo(root)}:$lineNo")
                    }
                }
                val sanitizedLine = urlOrRegexStrip.replace(line, "").let {
                    if (file.extension.equals("xml", ignoreCase = true)) {
                        xmlAttrRefStrip.replace(it, "\"\"")
                    } else {
                        it
                    }
                }
                if (inWordQmarkRegex.containsMatchIn(sanitizedLine)) {
                    violations.add("Suspect '?' in ${file.relativeTo(root)}:$lineNo -> ${line.trim()}")
                }
            }
        }
        assertTrue("Encoding hygiene violations:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    private fun resolveProjectRoot(): File? {
        var current: File? = File(System.getProperty("user.dir") ?: return null).canonicalFile
        repeat(4) {
            if (current != null && File(current, "app/src/main").isDirectory && File(current, "firestore.rules").isFile) {
                return current
            }
            current = current?.parentFile
        }
        return null
    }
}
