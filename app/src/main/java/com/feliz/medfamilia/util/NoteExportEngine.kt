package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteExportFormat
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteRevision
import com.feliz.medfamilia.data.model.Treatment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class NoteExportResult(
    val fileName: String,
    val mimeType: String,
    val downloadLocation: String,
    val shareFile: File,
    val exportedCount: Int,
    val skippedUnauthorizedCount: Int = 0,
    val formatLabel: String = ""
)

data class NoteAuthorizedFilterResult(
    val authorizedNotes: List<MedicalOrPersonalNote>,
    val skippedUnauthorizedCount: Int
)

object NoteExportEngine {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 40f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 44f
    private const val MAX_LINE_CHARS = 86
    private val TIMESTAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val FILE_TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "Sin fecha"
        return runCatching {
            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIMESTAMP_FMT)
        }.getOrDefault("Sin fecha")
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 48): String {
        val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val cleaned = normalized
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_")
            .replace(Regex("\\.{2,}"), ".")
            .replace(Regex("[\\s_]+"), "_")
            .trim('_', '.', ' ')
            .take(maxLen)
        return if (cleaned.isBlank()) "Nota" else cleaned
    }

    fun filterAuthorizedNotes(
        notes: List<MedicalOrPersonalNote>,
        uid: String,
        treatmentsMap: Map<String, Treatment> = emptyMap(),
        treatmentPermsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
        familiesMap: Map<String, Family> = emptyMap(),
        membersByFamily: Map<String, FamilyMember?> = emptyMap()
    ): NoteAuthorizedFilterResult {
        val allowed = mutableListOf<MedicalOrPersonalNote>()
        var skipped = 0
        notes.forEach { note ->
            val tr = note.treatmentId.takeIf { it.isNotBlank() }?.let { treatmentsMap[it] }
            val trPerm = tr?.familyId?.takeIf { it.isNotBlank() }?.let { treatmentPermsMap[it] }
            val fam = note.familyId.takeIf { it.isNotBlank() }?.let { familiesMap[it] }
            val famMem = note.familyId.takeIf { it.isNotBlank() }?.let { membersByFamily[it] }
            if (NotePolicies.canViewNote(note, uid, tr, trPerm, fam, famMem)) {
                allowed.add(note)
            } else {
                skipped++
            }
        }
        return NoteAuthorizedFilterResult(allowed, skipped)
    }

    fun resolveOriginSummary(note: MedicalOrPersonalNote): String {
        val ctx = NotePolicies.parseContext(note.contextType)
        return when (ctx) {
            NoteContextType.GENERAL -> "Notas generales (privadas)"
            NoteContextType.TREATMENT -> {
                val tName = note.treatmentName.ifBlank { note.treatmentId.ifBlank { "Tratamiento" } }
                if (note.familyName.isNotBlank()) "Tratamiento: $tName (${note.familyName})" else "Tratamiento personal: $tName"
            }
            NoteContextType.FAMILY_CHAT -> {
                val fName = note.familyName.ifBlank { note.familyId.ifBlank { "Familia" } }
                "Chat familiar: $fName"
            }
        }
    }

    fun formatNoteAsTxt(
        note: MedicalOrPersonalNote,
        groupName: String,
        revisions: List<NoteRevision> = emptyList(),
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("============================================================")
        sb.appendLine("MEDFAMILYAPP - EXPORTACIÓN DE NOTA")
        sb.appendLine("============================================================")
        sb.appendLine("Título          : ${note.title}")
        sb.appendLine("Contexto        : ${resolveOriginSummary(note)}")
        sb.appendLine("Visibilidad     : ${NotePolicies.parsePrivacy(note.privacyMode).label}")
        sb.appendLine("Grupo           : ${groupName.ifBlank { "Sin grupo" }}")
        sb.appendLine("Color           : ${NoteColorCatalog.resolve(note.colorKey).label}")
        sb.appendLine("Autor           : ${UserDisplayNameResolver.resolveDisplayName(note.creatorName, note.creatorUid)}")
        sb.appendLine("Creada          : ${formatTimestamp(note.createdAt)}")
        sb.appendLine("Última edición  : ${formatTimestamp(note.updatedAt)} (${note.lastModifiedByName.ifBlank { note.creatorName }})")
        sb.appendLine("Versión actual  : #${note.version}")
        if (note.reminderEnabled && note.reminderAtMillis != null) {
            sb.appendLine("Recordatorio    : Programado (${formatTimestamp(note.reminderAtMillis)})")
        }
        sb.appendLine("Exportado el    : ${formatTimestamp(exportedAtMillis)}")
        sb.appendLine("------------------------------------------------------------")
        sb.appendLine("CONTENIDO:")
        sb.appendLine(note.content.ifBlank { "(Sin contenido textual)" })
        if (note.attachedLinks.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("ENLACES HTTPS ADJUNTOS (${note.attachedLinks.size}):")
            note.attachedLinks.forEachIndexed { idx, link ->
                val title = link.title.ifBlank { link.platformOrType.ifBlank { "Enlace" } }
                sb.appendLine("  ${idx + 1}. $title -> ${link.url}")
            }
        }
        if (revisions.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("HISTORIAL DE VERSIONES (${revisions.size}):")
            revisions.sortedByDescending { it.versionNumber }.forEach { rev ->
                sb.appendLine("  - v#${rev.versionNumber} [${formatTimestamp(rev.timestampMillis)}] ${rev.actorName}: ${rev.summary.ifBlank { rev.revisionType }}")
            }
        }
        sb.appendLine("============================================================")
        return sb.toString()
    }

    private fun escapeJson(value: String): String {
        val out = StringBuilder(value.length + 16)
        value.forEach { ch ->
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) out.append("\\u%04x".format(ch.code)) else out.append(ch)
            }
        }
        return out.toString()
    }

    fun formatNoteAsJson(
        note: MedicalOrPersonalNote,
        groupName: String,
        revisions: List<NoteRevision> = emptyList(),
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val linksJson = note.attachedLinks.joinToString(",\n") { l ->
            """
            |    {
            |      "id": "${escapeJson(l.id)}",
            |      "title": "${escapeJson(l.title)}",
            |      "url": "${escapeJson(l.url)}",
            |      "platformOrType": "${escapeJson(l.platformOrType)}",
            |      "storageKind": "${escapeJson(l.storageKind)}"
            |    }""".trimMargin()
        }
        val revsJson = revisions.sortedByDescending { it.versionNumber }.joinToString(",\n") { r ->
            """
            |    {
            |      "revisionId": "${escapeJson(r.revisionId)}",
            |      "versionNumber": ${r.versionNumber},
            |      "revisionType": "${escapeJson(r.revisionType)}",
            |      "actorUid": "${escapeJson(r.actorUid)}",
            |      "actorName": "${escapeJson(r.actorName)}",
            |      "timestampMillis": ${r.timestampMillis},
            |      "timestampFormatted": "${escapeJson(formatTimestamp(r.timestampMillis))}",
            |      "summary": "${escapeJson(r.summary)}"
            |    }""".trimMargin()
        }
        return """
            |{
            |  "schema": "medfamily.note.export.v1",
            |  "exportedAtMillis": $exportedAtMillis,
            |  "exportedAtFormatted": "${escapeJson(formatTimestamp(exportedAtMillis))}",
            |  "noteId": "${escapeJson(note.noteId)}",
            |  "title": "${escapeJson(note.title)}",
            |  "content": "${escapeJson(note.content)}",
            |  "contextType": "${escapeJson(note.contextType)}",
            |  "originSummary": "${escapeJson(resolveOriginSummary(note))}",
            |  "treatmentId": "${escapeJson(note.treatmentId)}",
            |  "treatmentName": "${escapeJson(note.treatmentName)}",
            |  "familyId": "${escapeJson(note.familyId)}",
            |  "familyName": "${escapeJson(note.familyName)}",
            |  "privacyMode": "${escapeJson(note.privacyMode)}",
            |  "privacyLabel": "${escapeJson(NotePolicies.parsePrivacy(note.privacyMode).label)}",
            |  "groupId": "${escapeJson(note.groupId)}",
            |  "groupName": "${escapeJson(groupName.ifBlank { "Sin grupo" })}",
            |  "colorKey": "${escapeJson(note.colorKey)}",
            |  "creatorUid": "${escapeJson(note.creatorUid)}",
            |  "creatorName": "${escapeJson(note.creatorName)}",
            |  "createdAt": ${note.createdAt},
            |  "updatedAt": ${note.updatedAt},
            |  "version": ${note.version},
            |  "reminderEnabled": ${note.reminderEnabled},
            |  "reminderAtMillis": ${note.reminderAtMillis ?: "null"},
            |  "attachedLinks": [${if (linksJson.isBlank()) "" else "\n$linksJson\n  "}],
            |  "revisions": [${if (revsJson.isBlank()) "" else "\n$revsJson\n  "}]
            |}
        """.trimMargin()
    }

    fun renderNoteToPdfBytes(
        note: MedicalOrPersonalNote,
        groupName: String,
        revisions: List<NoteRevision> = emptyList(),
        exportedAtMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        val doc = PdfDocument()
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(21, 94, 117)
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(71, 85, 105)
            textSize = 9.5f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(30, 41, 59)
            textSize = 10.5f
        }
        val dividerPaint = Paint().apply {
            color = AndroidColor.rgb(203, 213, 225)
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN_TOP

        fun nextPage() {
            canvas.drawText("MedFamilyApp · Página $pageNum · ${formatTimestamp(exportedAtMillis)}", MARGIN_X, PAGE_HEIGHT - 18f, metaPaint)
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN_TOP
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - MARGIN_BOTTOM) {
                nextPage()
            }
        }

        fun drawWrappedLines(text: String, paint: Paint, lineHeight: Float) {
            val rawParagraphs = text.ifBlank { "(Sin contenido)" }.split("\n")
            rawParagraphs.forEach { para ->
                if (para.isEmpty()) {
                    ensureSpace(lineHeight)
                    y += lineHeight * 0.7f
                } else {
                    val words = para.split(" ")
                    val line = StringBuilder()
                    words.forEach { w ->
                        if (w.length > MAX_LINE_CHARS) {
                            if (line.isNotEmpty()) {
                                ensureSpace(lineHeight)
                                canvas.drawText(line.toString(), MARGIN_X, y, paint)
                                y += lineHeight
                                line.clear()
                            }
                            w.chunked(MAX_LINE_CHARS).forEach { chunk ->
                                ensureSpace(lineHeight)
                                canvas.drawText(chunk, MARGIN_X, y, paint)
                                y += lineHeight
                            }
                        } else if (line.length + w.length + 1 > MAX_LINE_CHARS) {
                            ensureSpace(lineHeight)
                            canvas.drawText(line.toString(), MARGIN_X, y, paint)
                            y += lineHeight
                            line.clear()
                            line.append(w)
                        } else {
                            if (line.isNotEmpty()) line.append(' ')
                            line.append(w)
                        }
                    }
                    if (line.isNotEmpty()) {
                        ensureSpace(lineHeight)
                        canvas.drawText(line.toString(), MARGIN_X, y, paint)
                        y += lineHeight
                    }
                }
            }
        }

        canvas.drawText("MedFamilyApp · Nota estructurada", MARGIN_X, y, headerPaint)
        y += 20f
        drawWrappedLines(note.title, titlePaint, 17f)
        y += 4f
        drawWrappedLines("Contexto: ${resolveOriginSummary(note)} · Visibilidad: ${NotePolicies.parsePrivacy(note.privacyMode).label}", metaPaint, 13f)
        drawWrappedLines("Grupo: ${groupName.ifBlank { "Sin grupo" }} · Color: ${NoteColorCatalog.resolve(note.colorKey).label}", metaPaint, 13f)
        drawWrappedLines("Autor: ${UserDisplayNameResolver.resolveDisplayName(note.creatorName, note.creatorUid)} · Versión #${note.version}", metaPaint, 13f)
        drawWrappedLines("Creada: ${formatTimestamp(note.createdAt)} · Editada: ${formatTimestamp(note.updatedAt)}", metaPaint, 13f)
        if (note.reminderEnabled && note.reminderAtMillis != null) {
            drawWrappedLines("Recordatorio programado: ${formatTimestamp(note.reminderAtMillis)}", metaPaint, 13f)
        }
        y += 6f
        ensureSpace(12f)
        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
        y += 16f

        drawWrappedLines(note.content, bodyPaint, 14.5f)

        if (note.attachedLinks.isNotEmpty()) {
            y += 10f
            ensureSpace(20f)
            canvas.drawText("Enlaces HTTPS adjuntos:", MARGIN_X, y, titlePaint)
            y += 16f
            note.attachedLinks.forEachIndexed { idx, link ->
                drawWrappedLines("${idx + 1}. ${link.title.ifBlank { link.platformOrType }} — ${link.url}", metaPaint, 13f)
            }
        }

        if (revisions.isNotEmpty()) {
            y += 10f
            ensureSpace(20f)
            canvas.drawText("Historial de versiones (${revisions.size}):", MARGIN_X, y, titlePaint)
            y += 16f
            revisions.sortedByDescending { it.versionNumber }.take(25).forEach { rev ->
                drawWrappedLines(
                    "v#${rev.versionNumber} · ${formatTimestamp(rev.timestampMillis)} · ${rev.actorName}: ${rev.summary.ifBlank { rev.revisionType }}",
                    metaPaint,
                    12.5f
                )
            }
        }

        canvas.drawText("MedFamilyApp · Página $pageNum · ${formatTimestamp(exportedAtMillis)}", MARGIN_X, PAGE_HEIGHT - 18f, metaPaint)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun writeGroupsZipToStream(
        outputStream: OutputStream,
        notes: List<MedicalOrPersonalNote>,
        groupsById: Map<String, NoteGroup>,
        selectedGroupIds: Set<String>,
        includeUngrouped: Boolean,
        internalFormat: NoteExportFormat,
        revisionsByNoteId: Map<String, List<NoteRevision>> = emptyMap(),
        exportedAtMillis: Long = System.currentTimeMillis(),
        noteBytesProvider: (MedicalOrPersonalNote, String, List<NoteRevision>) -> ByteArray,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Int {
        val grouped = linkedMapOf<String, MutableList<MedicalOrPersonalNote>>()
        selectedGroupIds.forEach { gid ->
            val grpName = groupsById[gid]?.name?.ifBlank { gid } ?: gid
            grouped[sanitizeFileName(grpName, 40)] = mutableListOf()
        }
        notes.forEach { n ->
            val gid = n.groupId
            if (gid.isBlank()) {
                if (includeUngrouped) {
                    grouped.getOrPut("Sin_grupo") { mutableListOf() }.add(n)
                }
            } else if (selectedGroupIds.isEmpty() || gid in selectedGroupIds) {
                val grpName = groupsById[gid]?.name?.ifBlank { "Grupo_$gid" } ?: "Grupo_$gid"
                grouped.getOrPut(sanitizeFileName(grpName, 40)) { mutableListOf() }.add(n)
            }
        }

        val totalNotes = grouped.values.sumOf { it.size }
        var done = 0
        val usedPaths = mutableSetOf<String>()

        ZipOutputStream(outputStream).use { zos ->
            val indexLines = mutableListOf<String>()
            indexLines += "MEDFAMILYAPP - ÍNDICE DE EXPORTACIÓN DE GRUPOS"
            indexLines += "Exportado el: ${formatTimestamp(exportedAtMillis)}"
            indexLines += "Formato interno: ${internalFormat.label}"
            indexLines += "Total de notas exportadas: $totalNotes"
            indexLines += "------------------------------------------------------------"

            grouped.forEach { (folder, folderNotes) ->
                indexLines += "Carpeta [$folder]: ${folderNotes.size} notas"
                folderNotes.forEach { n ->
                    val shortId = n.noteId.takeLast(6).ifBlank { "${done + 1}" }
                    var candidate = "$folder/${sanitizeFileName(n.title, 42)}__$shortId.${internalFormat.extension}"
                    var seq = 2
                    while (!usedPaths.add(candidate)) {
                        candidate = "$folder/${sanitizeFileName(n.title, 38)}__${shortId}_$seq.${internalFormat.extension}"
                        seq++
                    }
                    val grpLabel = if (n.groupId.isBlank()) "Sin grupo" else (groupsById[n.groupId]?.name ?: folder)
                    val bytes = noteBytesProvider(n, grpLabel, revisionsByNoteId[n.noteId].orEmpty())
                    zos.putNextEntry(ZipEntry(candidate))
                    zos.write(bytes)
                    zos.closeEntry()
                    indexLines += "  - ${n.title} -> $candidate"
                    done++
                    onProgress(done, totalNotes.coerceAtLeast(1))
                }
            }

            val indexContent = if (internalFormat == NoteExportFormat.JSON) {
                val entriesJson = grouped.entries.joinToString(",\n") { (folder, list) ->
                    "    { \"folder\": \"${escapeJson(folder)}\", \"noteCount\": ${list.size} }"
                }
                """
                |{
                |  "schema": "medfamily.notes.zip.index.v1",
                |  "exportedAtMillis": $exportedAtMillis,
                |  "exportedAtFormatted": "${escapeJson(formatTimestamp(exportedAtMillis))}",
                |  "internalFormat": "${internalFormat.label}",
                |  "totalNotes": $totalNotes,
                |  "groups": [${if (entriesJson.isBlank()) "" else "\n$entriesJson\n  "}]
                |}
                """.trimMargin()
            } else {
                indexLines.joinToString("\n")
            }
            val indexExt = if (internalFormat == NoteExportFormat.JSON) "json" else "txt"
            zos.putNextEntry(ZipEntry("Indice.$indexExt"))
            zos.write(indexContent.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return totalNotes
    }

    suspend fun exportSingleNote(
        context: Context,
        note: MedicalOrPersonalNote,
        format: NoteExportFormat,
        uid: String,
        groupName: String,
        revisions: List<NoteRevision> = emptyList(),
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Result<NoteExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (!NotePolicies.canViewNote(note, uid, treatment, treatmentPermCtx, family, familyMember)) {
                throw SecurityException("No tienes permisos vigentes para exportar esta nota.")
            }
            val now = System.currentTimeMillis()
            val ts = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).format(FILE_TS_FMT)
            val fileName = "Nota_${sanitizeFileName(note.title, 36)}_$ts.${format.extension}"
            val shareDir = File(context.cacheDir, "shared_note_exports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)

            val bytes = when (format) {
                NoteExportFormat.TXT -> formatNoteAsTxt(note, groupName, revisions, now).toByteArray(Charsets.UTF_8)
                NoteExportFormat.JSON -> formatNoteAsJson(note, groupName, revisions, now).toByteArray(Charsets.UTF_8)
                NoteExportFormat.PDF -> renderNoteToPdfBytes(note, groupName, revisions, now)
            }
            FileOutputStream(shareFile).use { it.write(bytes) }

            val downloadLoc = ReportExporter.saveToDownloads(context, fileName, format.mimeType) { out ->
                out.write(bytes)
            }
            NoteExportResult(
                fileName = fileName,
                mimeType = format.mimeType,
                downloadLocation = downloadLoc,
                shareFile = shareFile,
                exportedCount = 1,
                skippedUnauthorizedCount = 0,
                formatLabel = format.label
            )
        }
    }

    suspend fun exportGroupsZip(
        context: Context,
        notes: List<MedicalOrPersonalNote>,
        groups: List<NoteGroup>,
        selectedGroupIds: Set<String>,
        includeUngrouped: Boolean,
        internalFormat: NoteExportFormat,
        uid: String,
        scopeLabel: String,
        treatmentsMap: Map<String, Treatment> = emptyMap(),
        treatmentPermsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
        familiesMap: Map<String, Family> = emptyMap(),
        membersByFamily: Map<String, FamilyMember?> = emptyMap(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<NoteExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val filtered = filterAuthorizedNotes(
                notes = notes,
                uid = uid,
                treatmentsMap = treatmentsMap,
                treatmentPermsMap = treatmentPermsMap,
                familiesMap = familiesMap,
                membersByFamily = membersByFamily
            )
            val now = System.currentTimeMillis()
            val ts = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).format(FILE_TS_FMT)
            val fileName = "${sanitizeFileName(scopeLabel, 28)}_Notas_${internalFormat.label}_$ts.zip"
            val shareDir = File(context.cacheDir, "shared_note_exports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)
            val groupsMap = groups.associateBy { it.groupId }

            var exportedCount = 0
            FileOutputStream(shareFile).use { fos ->
                exportedCount = writeGroupsZipToStream(
                    outputStream = fos,
                    notes = filtered.authorizedNotes,
                    groupsById = groupsMap,
                    selectedGroupIds = selectedGroupIds,
                    includeUngrouped = includeUngrouped,
                    internalFormat = internalFormat,
                    exportedAtMillis = now,
                    noteBytesProvider = { n, grpLabel, revs ->
                        when (internalFormat) {
                            NoteExportFormat.TXT -> formatNoteAsTxt(n, grpLabel, revs, now).toByteArray(Charsets.UTF_8)
                            NoteExportFormat.JSON -> formatNoteAsJson(n, grpLabel, revs, now).toByteArray(Charsets.UTF_8)
                            NoteExportFormat.PDF -> renderNoteToPdfBytes(n, grpLabel, revs, now)
                        }
                    },
                    onProgress = onProgress
                )
            }
            if (exportedCount == 0) {
                throw IllegalStateException("No hay notas autorizadas en los grupos seleccionados para exportar.")
            }
            val downloadLoc = ReportExporter.saveToDownloads(context, fileName, "application/zip") { out ->
                shareFile.inputStream().use { input -> input.copyTo(out) }
            }
            NoteExportResult(
                fileName = fileName,
                mimeType = "application/zip",
                downloadLocation = downloadLoc,
                shareFile = shareFile,
                exportedCount = exportedCount,
                skippedUnauthorizedCount = filtered.skippedUnauthorizedCount,
                formatLabel = "ZIP (${internalFormat.label})"
            )
        }
    }

    fun shareExportedFile(context: Context, result: NoteExportResult) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                result.shareFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = result.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Notas MedFamily: ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir ${result.fileName}"))
        }.onFailure { err ->
            Toast.makeText(context, "No se pudo compartir el archivo: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }
}
