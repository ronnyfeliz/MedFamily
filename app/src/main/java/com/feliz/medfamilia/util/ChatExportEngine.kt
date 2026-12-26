package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ChatExportModality(val label: String, val subtitle: String) {
    TEXT_ONLY(
        "Solo mensajes (sin multimedia)",
        "Exporta el historial completo en TXT legible o JSON estructurado."
    ),
    WITH_MEDIA_ZIP(
        "Historial completo con multimedia (ZIP)",
        "Empaqueta mensajes TXT/JSON, carpetas multimedia organizadas e índice completo."
    )
}

enum class ChatExportFormat(val ext: String, val mimeType: String, val label: String) {
    TXT("txt", "text/plain", "Archivo de texto (.txt)"),
    JSON("json", "application/json", "Documento JSON (.json)"),
    ZIP("zip", "application/zip", "Paquete ZIP con multimedia (.zip)")
}

data class ChatExportMediaIndexItem(
    val messageId: String,
    val createdAt: Long,
    val createdAtDisplay: String,
    val senderName: String,
    val messageType: String,
    val originalTitle: String,
    val sourceKind: String,
    val status: String,
    val zipPath: String,
    val sizeBytes: Long,
    val errorReason: String = ""
)

data class ChatExportProgress(
    val progressFraction: Float,
    val statusMessage: String,
    val processedItems: Int = 0,
    val totalItems: Int = 0
)

data class ChatExportResult(
    val format: ChatExportFormat,
    val fileName: String,
    val downloadLocation: String,
    val shareFile: File,
    val messageCount: Int,
    val exportedMediaCount: Int,
    val unavailableMediaCount: Int
)

fun interface ChatMediaStreamOpener {
    fun openMedia(url: String, type: String, title: String): ResolvedMediaStream
}

data class ResolvedMediaStream(
    val stream: InputStream? = null,
    val extensionHint: String = "",
    val sourceKind: String = "",
    val errorReason: String = ""
)

object ChatExportEngine {

    private const val STREAM_BUFFER_SIZE = 8192
    private const val MAX_REMOTE_MEDIA_BYTES = 25L * 1024L * 1024L

    private val localDateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("es-ES"))

    fun formatTimestampLocal(tsMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (tsMillis <= 0L) return "Sin fecha"
        return Instant.ofEpochMilli(tsMillis).atZone(zoneId).format(localDateTimeFormatter)
    }

    fun formatTimestampIso(tsMillis: Long): String {
        if (tsMillis <= 0L) return ""
        return Instant.ofEpochMilli(tsMillis).toString()
    }

    fun buildTxtContent(
        family: Family,
        config: FamilyChatConfig,
        messages: List<ChatMessage>,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        exportedByName: String,
        exportedAtMillis: Long = System.currentTimeMillis(),
        mediaZipPathsByMessageId: Map<String, String> = emptyMap(),
        mediaErrorsByMessageId: Map<String, String> = emptyMap(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder(4096)
        sb.appendLine("==================================================================")
        sb.appendLine("MEDFAMILY — HISTORIAL EXPORTADO DE CHAT FAMILIAR")
        sb.appendLine("==================================================================")
        sb.appendLine("Grupo familiar : ${family.name.ifBlank { config.familyName }.ifBlank { "Familia" }}")
        val desc = config.groupDescription.trim()
        if (desc.isNotBlank()) {
            sb.appendLine("Descripción    : $desc")
        }
        sb.appendLine("ID de grupo    : ${family.familyId}")
        sb.appendLine("Integrantes    : ${maxOf(members.size, family.activeMemberCount)}")
        sb.appendLine("Total mensajes : ${messages.size}")
        sb.appendLine("Exportado por  : ${exportedByName.ifBlank { "Integrante" }}")
        sb.appendLine("Fecha emisión  : ${formatTimestampLocal(exportedAtMillis, zoneId)}")
        sb.appendLine("------------------------------------------------------------------")
        sb.appendLine()

        if (messages.isEmpty()) {
            sb.appendLine("(No hay mensajes visibles disponibles para exportar en esta conversación.)")
            return sb.toString()
        }

        messages.sortedBy { it.createdAt }.forEachIndexed { idx, msg ->
            val tsDisplay = formatTimestampLocal(msg.createdAt, zoneId)
            val profile = memberProfiles[msg.senderId]
            val uname = msg.senderUsername.ifBlank { profile?.username.orEmpty() }
            val senderLabel = if (uname.isNotBlank()) "${msg.senderName} (@$uname)" else msg.senderName.ifBlank { "Integrante" }

            sb.appendLine("[#${idx + 1}] $tsDisplay | $senderLabel (${msg.type})")
            if (msg.replyToMessageId.isNotBlank()) {
                val replyAuthor = msg.replyToSenderName.ifBlank { "Mensaje previo" }
                val replyPrev = msg.replyToPreview.ifBlank { "[Contenido citado]" }
                sb.appendLine("    ↳ En respuesta a $replyAuthor [${msg.replyToMessageId}]: \"$replyPrev\"")
            }

            if (msg.deletedForAll) {
                val delBy = msg.deletedByName.ifBlank { senderLabel }
                sb.appendLine("    [Mensaje eliminado para todos por $delBy]")
            } else {
                when (msg.type) {
                    ChatMessageType.TEXT.name, ChatMessageType.SYSTEM.name -> {
                        sb.appendLine("    ${msg.text}")
                    }
                    ChatMessageType.POLL.name -> {
                        val poll = msg.poll
                        sb.appendLine("    [Encuesta] ${poll?.question ?: msg.text}")
                        poll?.options?.forEach { opt ->
                            sb.appendLine("      - ${opt.text} (${opt.voterUids.size} votos)")
                        }
                    }
                    else -> {
                        val title = msg.mediaTitle.ifBlank { msg.type }
                        sb.appendLine("    [Adjunto ${msg.type}] $title")
                        if (msg.text.isNotBlank()) {
                            sb.appendLine("    Descripción: ${msg.text}")
                        }
                        val zipRel = mediaZipPathsByMessageId[msg.messageId]
                        val mediaErr = mediaErrorsByMessageId[msg.messageId]
                        when {
                            !zipRel.isNullOrBlank() -> sb.appendLine("    Archivo en paquete: $zipRel")
                            !mediaErr.isNullOrBlank() -> sb.appendLine("    Estado adjunto: NO DISPONIBLE ($mediaErr)")
                            msg.mediaUrl.startsWith("https://", ignoreCase = true) -> sb.appendLine("    Referencia: ${msg.mediaUrl}")
                            msg.mediaUrl.startsWith("data:", ignoreCase = true) -> sb.appendLine("    Referencia: [Contenido multimedia adjunto codificado]")
                            msg.mediaUrl.startsWith("preset://", ignoreCase = true) -> sb.appendLine("    Referencia: ${msg.mediaUrl}")
                        }
                    }
                }
            }

            val flags = buildList {
                if (msg.edited) add("Editado")
                if (msg.pinned) add("Fijado por ${msg.pinnedByName.ifBlank { "admin" }}")
                if (msg.starred) add("Destacado por ${msg.starredByName.ifBlank { "miembro" }}")
                if (msg.reactions.isNotEmpty()) {
                    add("Reacciones: ${msg.reactions.entries.joinToString(", ") { "${it.key}x${it.value.size}" }}")
                }
            }
            if (flags.isNotEmpty()) {
                sb.appendLine("    Metadatos: ${flags.joinToString(" · ")}")
            }
            sb.appendLine("    ID: ${msg.messageId}")
            sb.appendLine()
        }

        return sb.toString()
    }

    private fun jStr(value: String?): String {
        if (value == null) return "null"
        return buildString(value.length + 2) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
                }
            }
            append('"')
        }
    }

    fun buildJsonContent(
        family: Family,
        config: FamilyChatConfig,
        messages: List<ChatMessage>,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        exportedByName: String,
        exportedByUid: String = "",
        exportedAtMillis: Long = System.currentTimeMillis(),
        mediaZipPathsByMessageId: Map<String, String> = emptyMap(),
        mediaErrorsByMessageId: Map<String, String> = emptyMap(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sorted = messages.sortedBy { it.createdAt }
        return buildString(4096) {
            appendLine("{")
            appendLine("""  "schema": "medfamily.chat.export.v1",""")
            appendLine("""  "exportedAtMillis": $exportedAtMillis,""")
            appendLine("""  "exportedAtIso": ${jStr(formatTimestampIso(exportedAtMillis))},""")
            appendLine("""  "exportedAtLocal": ${jStr(formatTimestampLocal(exportedAtMillis, zoneId))},""")
            appendLine("""  "exportedByUid": ${jStr(exportedByUid)},""")
            appendLine("""  "exportedByName": ${jStr(exportedByName)},""")
            appendLine("""  "group": {""")
            appendLine("""    "familyId": ${jStr(family.familyId)},""")
            appendLine("""    "familyName": ${jStr(family.name.ifBlank { config.familyName })},""")
            appendLine("""    "description": ${jStr(config.groupDescription.trim())},""")
            appendLine("""    "membersCount": ${maxOf(members.size, family.activeMemberCount)},""")
            appendLine("""    "participants": [""")
            members.forEachIndexed { idx, m ->
                val p = memberProfiles[m.uid]
                val name = p?.nombre?.ifBlank { m.name } ?: m.name
                val comma = if (idx < members.lastIndex) "," else ""
                appendLine("""      {"uid": ${jStr(m.uid)}, "name": ${jStr(name)}, "username": ${jStr(p?.username.orEmpty())}, "role": ${jStr(m.role)}}$comma""")
            }
            appendLine("""    ]""")
            appendLine("""  },""")
            appendLine("""  "totalMessages": ${sorted.size},""")
            appendLine("""  "messages": [""")
            sorted.forEachIndexed { mIdx, msg ->
                val uname = msg.senderUsername.ifBlank { memberProfiles[msg.senderId]?.username.orEmpty() }
                appendLine("""    {""")
                appendLine("""      "messageId": ${jStr(msg.messageId)},""")
                appendLine("""      "familyId": ${jStr(msg.familyId.ifBlank { family.familyId })},""")
                appendLine("""      "senderId": ${jStr(msg.senderId)},""")
                appendLine("""      "senderName": ${jStr(msg.senderName)},""")
                appendLine("""      "senderUsername": ${jStr(uname)},""")
                appendLine("""      "senderRole": ${jStr(msg.senderRole)},""")
                appendLine("""      "type": ${jStr(msg.type)},""")
                appendLine("""      "createdAtMillis": ${msg.createdAt},""")
                appendLine("""      "createdAtIso": ${jStr(formatTimestampIso(msg.createdAt))},""")
                appendLine("""      "createdAtLocal": ${jStr(formatTimestampLocal(msg.createdAt, zoneId))},""")
                appendLine("""      "dateKey": ${jStr(msg.dateKey)},""")
                appendLine("""      "deletedForAll": ${msg.deletedForAll},""")
                if (msg.deletedForAll) {
                    appendLine("""      "deletedByName": ${jStr(msg.deletedByName)},""")
                    appendLine("""      "deletedAtMillis": ${msg.deletedAt},""")
                    appendLine("""      "text": "",""")
                } else {
                    appendLine("""      "text": ${jStr(msg.text)},""")
                }
                if (msg.replyToMessageId.isNotBlank()) {
                    appendLine("""      "replyTo": {"messageId": ${jStr(msg.replyToMessageId)}, "senderName": ${jStr(msg.replyToSenderName)}, "preview": ${jStr(msg.replyToPreview)}, "type": ${jStr(msg.replyToType)}},""")
                }
                if (msg.mediaUrl.isNotBlank() || msg.mediaTitle.isNotBlank()) {
                    val safeRef = if (msg.mediaUrl.startsWith("data:", ignoreCase = true)) {
                        "[inline-base64:${msg.mediaUrl.substringAfter("data:").substringBefore(";")}]"
                    } else msg.mediaUrl
                    val zipPath = mediaZipPathsByMessageId[msg.messageId].orEmpty()
                    val err = mediaErrorsByMessageId[msg.messageId].orEmpty()
                    append("""      "media": {"title": ${jStr(msg.mediaTitle)}, "reference": ${jStr(safeRef)}""")
                    if (zipPath.isNotBlank()) append(""", "zipPath": ${jStr(zipPath)}""")
                    if (err.isNotBlank()) append(""", "exportError": ${jStr(err)}""")
                    appendLine("""},""")
                }
                msg.poll?.let { p ->
                    appendLine("""      "poll": {""")
                    appendLine("""        "question": ${jStr(p.question)},""")
                    appendLine("""        "allowMultiple": ${p.allowMultiple},""")
                    appendLine("""        "anonymous": ${p.anonymous},""")
                    appendLine("""        "closed": ${p.closed},""")
                    appendLine("""        "options": [""")
                    p.options.forEachIndexed { oIdx, o ->
                        val oComma = if (oIdx < p.options.lastIndex) "," else ""
                        appendLine("""          {"optionId": ${jStr(o.optionId)}, "text": ${jStr(o.text)}, "votes": ${o.voterUids.size}}$oComma""")
                    }
                    appendLine("""        ]""")
                    appendLine("""      },""")
                }
                appendLine("""      "edited": ${msg.edited},""")
                if (msg.edited) appendLine("""      "editedAtMillis": ${msg.editedAt},""")
                appendLine("""      "pinned": ${msg.pinned},""")
                if (msg.pinned) {
                    appendLine("""      "pinnedByName": ${jStr(msg.pinnedByName)},""")
                    appendLine("""      "pinMode": ${jStr(msg.pinMode)},""")
                }
                if (msg.starred) {
                    appendLine("""      "starredByName": ${jStr(msg.starredByName)},""")
                }
                if (msg.reactions.isNotEmpty()) {
                    val reactPairs = msg.reactions.entries.joinToString(", ") { (k, v) -> "${jStr(k)}: ${v.size}" }
                    appendLine("""      "reactions": {$reactPairs},""")
                }
                appendLine("""      "starred": ${msg.starred}""")
                val mComma = if (mIdx < sorted.lastIndex) "," else ""
                appendLine("""    }$mComma""")
            }
            appendLine("""  ]""")
            append("}")
        }
    }

    fun exportZipToStream(
        outputStream: OutputStream,
        family: Family,
        config: FamilyChatConfig,
        messages: List<ChatMessage>,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        exportedByName: String,
        exportedByUid: String,
        mediaOpener: ChatMediaStreamOpener,
        exportedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        onProgress: (ChatExportProgress) -> Unit = {}
    ): Pair<Int, Int> {
        val sortedMessages = messages.sortedBy { it.createdAt }
        val mediaMessages = sortedMessages.filter { isMediaMessageForZip(it) }
        val totalMedia = mediaMessages.size
        val indexItems = mutableListOf<ChatExportMediaIndexItem>()
        val zipPathsByMsgId = mutableMapOf<String, String>()
        val errorsByMsgId = mutableMapOf<String, String>()
        var exportedMediaCount = 0
        var unavailableCount = 0

        val zipOut = ZipOutputStream(BufferedOutputStream(outputStream))
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        val usedPaths = hashSetOf<String>()

        try {
            // Ensure directory skeleton entries exist cleanly even when some categories are empty
            listOf(
                "mensajes/",
                "multimedia/",
                "multimedia/imagenes/",
                "multimedia/videos/",
                "multimedia/audios/",
                "multimedia/documentos/",
                "multimedia/stickers_gif/"
            ).forEach { dirPath ->
                zipOut.putNextEntry(ZipEntry(dirPath))
                zipOut.closeEntry()
            }

            mediaMessages.forEachIndexed { idx, msg ->
                val step = idx + 1
                val progress = if (totalMedia == 0) 0.5f else 0.1f + 0.65f * (step.toFloat() / totalMedia.toFloat())
                onProgress(
                    ChatExportProgress(
                        progressFraction = progress,
                        statusMessage = "Empaquetando multimedia ($step de $totalMedia)...",
                        processedItems = step,
                        totalItems = totalMedia
                    )
                )

                val tsDisplay = formatTimestampLocal(msg.createdAt, zoneId)
                if (msg.deletedForAll || msg.mediaUrl.isBlank()) {
                    val reason = if (msg.deletedForAll) "Mensaje eliminado para todos" else "Sin enlace o recurso disponible"
                    unavailableCount++
                    errorsByMsgId[msg.messageId] = reason
                    indexItems += ChatExportMediaIndexItem(
                        messageId = msg.messageId,
                        createdAt = msg.createdAt,
                        createdAtDisplay = tsDisplay,
                        senderName = msg.senderName,
                        messageType = msg.type,
                        originalTitle = msg.mediaTitle,
                        sourceKind = "none",
                        status = if (msg.deletedForAll) "ELIMINADO" else "NO_DISPONIBLE",
                        zipPath = "",
                        sizeBytes = 0L,
                        errorReason = reason
                    )
                    return@forEachIndexed
                }

                val resolved = runCatching {
                    mediaOpener.openMedia(msg.mediaUrl, msg.type, msg.mediaTitle)
                }.getOrElse { err ->
                    ResolvedMediaStream(errorReason = err.message ?: "Error abriendo recurso")
                }

                val stream = resolved.stream
                if (stream == null) {
                    val reason = resolved.errorReason.ifBlank { "Archivo no disponible o inaccessible" }
                    unavailableCount++
                    errorsByMsgId[msg.messageId] = reason
                    indexItems += ChatExportMediaIndexItem(
                        messageId = msg.messageId,
                        createdAt = msg.createdAt,
                        createdAtDisplay = tsDisplay,
                        senderName = msg.senderName,
                        messageType = msg.type,
                        originalTitle = msg.mediaTitle,
                        sourceKind = resolved.sourceKind,
                        status = "NO_DISPONIBLE",
                        zipPath = "",
                        sizeBytes = 0L,
                        errorReason = reason
                    )
                    return@forEachIndexed
                }

                val folder = folderForMessageType(msg.type, msg.mediaUrl, msg.mediaTitle)
                val ext = resolved.extensionHint.ifBlank { guessExtension(msg.type, msg.mediaUrl, msg.mediaTitle) }
                val baseSlug = sanitizeFileName(msg.mediaTitle.ifBlank { "${msg.type.lowercase()}_${msg.messageId.take(8)}" })
                val fileNameWithExt = if (baseSlug.contains('.')) baseSlug else "$baseSlug.$ext"
                val numberedPrefix = "%04d_".format(step)
                var candidatePath = "$folder$numberedPrefix$fileNameWithExt"
                var collision = 1
                while (!usedPaths.add(candidatePath)) {
                    candidatePath = "$folder$numberedPrefix${collision}_$fileNameWithExt"
                    collision++
                }

                var bytesWritten = 0L
                val writeOutcome = runCatching {
                    stream.use { input ->
                        BufferedInputStream(input, STREAM_BUFFER_SIZE).use { bufferedIn ->
                            zipOut.putNextEntry(ZipEntry(candidatePath))
                            while (true) {
                                val read = bufferedIn.read(buffer)
                                if (read < 0) break
                                bytesWritten += read
                                if (bytesWritten > MAX_REMOTE_MEDIA_BYTES) {
                                    throw IllegalStateException("El archivo excede el límite por adjunto de 25 MB.")
                                }
                                zipOut.write(buffer, 0, read)
                            }
                            zipOut.closeEntry()
                        }
                    }
                }

                if (writeOutcome.isSuccess && bytesWritten > 0L) {
                    exportedMediaCount++
                    zipPathsByMsgId[msg.messageId] = candidatePath
                    indexItems += ChatExportMediaIndexItem(
                        messageId = msg.messageId,
                        createdAt = msg.createdAt,
                        createdAtDisplay = tsDisplay,
                        senderName = msg.senderName,
                        messageType = msg.type,
                        originalTitle = msg.mediaTitle,
                        sourceKind = resolved.sourceKind,
                        status = "EXPORTADO",
                        zipPath = candidatePath,
                        sizeBytes = bytesWritten
                    )
                } else {
                    runCatching { zipOut.closeEntry() }
                    val reason = writeOutcome.exceptionOrNull()?.message
                        ?: if (bytesWritten == 0L) "Archivo vacío (0 bytes)" else "Error leyendo stream multimedia"
                    unavailableCount++
                    errorsByMsgId[msg.messageId] = reason
                    indexItems += ChatExportMediaIndexItem(
                        messageId = msg.messageId,
                        createdAt = msg.createdAt,
                        createdAtDisplay = tsDisplay,
                        senderName = msg.senderName,
                        messageType = msg.type,
                        originalTitle = msg.mediaTitle,
                        sourceKind = resolved.sourceKind,
                        status = "NO_DISPONIBLE",
                        zipPath = "",
                        sizeBytes = 0L,
                        errorReason = reason
                    )
                }
            }

            onProgress(ChatExportProgress(0.85f, "Generando historial TXT, JSON e índice...", totalMedia, totalMedia))

            val txtBytes = buildTxtContent(
                family = family,
                config = config,
                messages = sortedMessages,
                members = members,
                memberProfiles = memberProfiles,
                exportedByName = exportedByName,
                exportedAtMillis = exportedAtMillis,
                mediaZipPathsByMessageId = zipPathsByMsgId,
                mediaErrorsByMessageId = errorsByMsgId,
                zoneId = zoneId
            ).toByteArray(Charsets.UTF_8)

            val jsonBytes = buildJsonContent(
                family = family,
                config = config,
                messages = sortedMessages,
                members = members,
                memberProfiles = memberProfiles,
                exportedByName = exportedByName,
                exportedByUid = exportedByUid,
                exportedAtMillis = exportedAtMillis,
                mediaZipPathsByMessageId = zipPathsByMsgId,
                mediaErrorsByMessageId = errorsByMsgId,
                zoneId = zoneId
            ).toByteArray(Charsets.UTF_8)

            val indexJsonBytes = buildMediaIndexJson(family, indexItems, exportedMediaCount, unavailableCount)
                .toByteArray(Charsets.UTF_8)
            val indexTxtBytes = buildMediaIndexTxt(family, indexItems, exportedMediaCount, unavailableCount)
                .toByteArray(Charsets.UTF_8)

            writeByteEntry(zipOut, "mensajes/historial_chat.txt", txtBytes)
            writeByteEntry(zipOut, "mensajes/historial_chat.json", jsonBytes)
            writeByteEntry(zipOut, "indice_multimedia.json", indexJsonBytes)
            writeByteEntry(zipOut, "INDICE_MULTIMEDIA.txt", indexTxtBytes)

            zipOut.flush()
            onProgress(ChatExportProgress(1.0f, "Archivo ZIP generado correctamente.", totalMedia, totalMedia))
        } finally {
            runCatching { zipOut.close() }
        }

        return exportedMediaCount to unavailableCount
    }

    suspend fun exportConversationArchive(
        context: Context,
        family: Family,
        config: FamilyChatConfig,
        messages: List<ChatMessage>,
        members: List<FamilyMember>,
        memberProfiles: Map<String, User>,
        exportedByUid: String,
        exportedByName: String,
        format: ChatExportFormat,
        onProgress: (ChatExportProgress) -> Unit = {}
    ): Result<ChatExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
            val safeFamily = sanitizeFileName(config.familyName.ifBlank { family.name }.ifBlank { "Familia" }).take(32)
            val fileName = "MedFamily_Chat_${safeFamily}_$stamp.${format.ext}"

            val shareDir = File(context.cacheDir, "shared_reports").apply { mkdirs() }
            val shareFile = File(shareDir, fileName)

            var exportedMediaCount = 0
            var unavailableMediaCount = 0

            onProgress(ChatExportProgress(0.05f, "Preparando ${messages.size} mensajes...", 0, messages.size))

            when (format) {
                ChatExportFormat.TXT -> {
                    val content = buildTxtContent(
                        family = family,
                        config = config,
                        messages = messages,
                        members = members,
                        memberProfiles = memberProfiles,
                        exportedByName = exportedByName,
                        exportedAtMillis = now
                    )
                    shareFile.writeText(content, Charsets.UTF_8)
                    onProgress(ChatExportProgress(1.0f, "Archivo TXT generado.", messages.size, messages.size))
                }
                ChatExportFormat.JSON -> {
                    val content = buildJsonContent(
                        family = family,
                        config = config,
                        messages = messages,
                        members = members,
                        memberProfiles = memberProfiles,
                        exportedByName = exportedByName,
                        exportedByUid = exportedByUid,
                        exportedAtMillis = now
                    )
                    shareFile.writeText(content, Charsets.UTF_8)
                    onProgress(ChatExportProgress(1.0f, "Archivo JSON generado.", messages.size, messages.size))
                }
                ChatExportFormat.ZIP -> {
                    val opener = androidMediaOpener(context)
                    FileOutputStream(shareFile).use { fos ->
                        val (okCount, failCount) = exportZipToStream(
                            outputStream = fos,
                            family = family,
                            config = config,
                            messages = messages,
                            members = members,
                            memberProfiles = memberProfiles,
                            exportedByName = exportedByName,
                            exportedByUid = exportedByUid,
                            mediaOpener = opener,
                            exportedAtMillis = now,
                            onProgress = onProgress
                        )
                        exportedMediaCount = okCount
                        unavailableMediaCount = failCount
                    }
                }
            }

            val downloadUri = ReportExporter.saveToDownloads(
                context = context,
                fileName = fileName,
                mimeType = format.mimeType
            ) { outStream ->
                shareFile.inputStream().use { input ->
                    val buf = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        outStream.write(buf, 0, read)
                    }
                }
            }

            ChatExportResult(
                format = format,
                fileName = fileName,
                downloadLocation = downloadUri,
                shareFile = shareFile,
                messageCount = messages.size,
                exportedMediaCount = exportedMediaCount,
                unavailableMediaCount = unavailableMediaCount
            )
        }
    }

    fun shareExportedFile(context: Context, result: ChatExportResult) {
        runCatching {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                result.shareFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = result.format.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "Exportación de chat MedFamily: ${result.fileName}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Compartir chat exportado").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure { err ->
            Toast.makeText(
                context,
                err.message ?: "No se pudo compartir el archivo exportado.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun androidMediaOpener(context: Context): ChatMediaStreamOpener =
        ChatMediaStreamOpener { rawUrl, type, title ->
            val clean = rawUrl.trim()
            when {
                clean.startsWith("data:", ignoreCase = true) -> {
                    val mime = clean.substringAfter("data:").substringBefore(";base64,", "").lowercase()
                    val b64 = clean.substringAfter("base64,", "")
                    if (b64.isBlank()) {
                        ResolvedMediaStream(sourceKind = "base64", errorReason = "Datos Base64 vacíos")
                    } else {
                        val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull()
                        if (decoded == null || decoded.isEmpty()) {
                            ResolvedMediaStream(sourceKind = "base64", errorReason = "No se pudo decodificar Base64")
                        } else {
                            ResolvedMediaStream(
                                stream = ByteArrayInputStream(decoded),
                                extensionHint = extForMime(mime),
                                sourceKind = "base64"
                            )
                        }
                    }
                }
                clean.startsWith("preset://", ignoreCase = true) -> {
                    val resName = clean.removePrefix("preset://").trim()
                    val resId = context.resources.getIdentifier(resName, "drawable", context.packageName)
                    if (resId == 0) {
                        ResolvedMediaStream(sourceKind = "preset", errorReason = "Recurso interno $resName no encontrado")
                    } else {
                        runCatching {
                            val bmp = android.graphics.BitmapFactory.decodeResource(context.resources, resId)
                                ?: androidx.core.content.ContextCompat.getDrawable(context, resId)?.let { drawable ->
                                    val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
                                    val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
                                    val rendered = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                                    val canvas = android.graphics.Canvas(rendered)
                                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                                    drawable.draw(canvas)
                                    rendered
                                }
                            val baos = java.io.ByteArrayOutputStream()
                            bmp?.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, baos)
                            val bytes = baos.toByteArray()
                            if (bytes.isEmpty()) throw IllegalStateException("Recurso sin bytes")
                            ResolvedMediaStream(
                                stream = ByteArrayInputStream(bytes),
                                extensionHint = "png",
                                sourceKind = "preset"
                            )
                        }.getOrElse {
                            ResolvedMediaStream(sourceKind = "preset", errorReason = it.message ?: "Error leyendo recurso preset")
                        }
                    }
                }
                clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true) -> {
                    openHttpMediaStream(clean, type, title)
                }
                else -> ResolvedMediaStream(sourceKind = "unknown", errorReason = "Esquema de URL no compatible")
            }
        }

    private fun openHttpMediaStream(urlStr: String, type: String, title: String): ResolvedMediaStream {
        var conn: HttpURLConnection? = null
        return try {
            val uri = runCatching { URI(urlStr) }.getOrNull()
            if (uri == null || !uri.scheme.equals("https", ignoreCase = true)) {
                return ResolvedMediaStream(sourceKind = "remote", errorReason = "Solo se permiten descargas HTTPS seguras")
            }
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MedFamilyApp/1.1")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return ResolvedMediaStream(sourceKind = "remote", errorReason = "Servidor respondió HTTP $code")
            }
            val mime = conn.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val ext = extForMime(mime).ifBlank { guessExtension(type, urlStr, title) }
            val input = conn.inputStream
            val wrapped = object : InputStream() {
                override fun read(): Int = input.read()
                override fun read(b: ByteArray, off: Int, len: Int): Int = input.read(b, off, len)
                override fun close() {
                    runCatching { input.close() }
                    runCatching { conn.disconnect() }
                }
            }
            ResolvedMediaStream(
                stream = wrapped,
                extensionHint = ext,
                sourceKind = "remote"
            )
        } catch (e: Exception) {
            runCatching { conn?.disconnect() }
            ResolvedMediaStream(sourceKind = "remote", errorReason = e.message ?: "Error descargando archivo remoto")
        }
    }

    private fun buildMediaIndexJson(
        family: Family,
        items: List<ChatExportMediaIndexItem>,
        exportedCount: Int,
        unavailableCount: Int
    ): String = buildString(1024) {
        appendLine("{")
        appendLine("""  "familyId": ${jStr(family.familyId)},""")
        appendLine("""  "familyName": ${jStr(family.name)},""")
        appendLine("""  "totalMediaItems": ${items.size},""")
        appendLine("""  "exportedCount": $exportedCount,""")
        appendLine("""  "unavailableCount": $unavailableCount,""")
        appendLine("""  "attachments": [""")
        items.forEachIndexed { idx, item ->
            val comma = if (idx < items.lastIndex) "," else ""
            appendLine("""    {""")
            appendLine("""      "messageId": ${jStr(item.messageId)},""")
            appendLine("""      "createdAtMillis": ${item.createdAt},""")
            appendLine("""      "createdAtDisplay": ${jStr(item.createdAtDisplay)},""")
            appendLine("""      "senderName": ${jStr(item.senderName)},""")
            appendLine("""      "messageType": ${jStr(item.messageType)},""")
            appendLine("""      "originalTitle": ${jStr(item.originalTitle)},""")
            appendLine("""      "sourceKind": ${jStr(item.sourceKind)},""")
            appendLine("""      "status": ${jStr(item.status)},""")
            appendLine("""      "zipPath": ${jStr(item.zipPath)},""")
            if (item.errorReason.isNotBlank()) {
                appendLine("""      "errorReason": ${jStr(item.errorReason)},""")
            }
            appendLine("""      "sizeBytes": ${item.sizeBytes}""")
            appendLine("""    }$comma""")
        }
        appendLine("""  ]""")
        append("}")
    }

    private fun buildMediaIndexTxt(
        family: Family,
        items: List<ChatExportMediaIndexItem>,
        exportedCount: Int,
        unavailableCount: Int
    ): String {
        val sb = StringBuilder()
        sb.appendLine("ÍNDICE DE ARCHIVOS MULTIMEDIA — MEDFAMILY (${family.name})")
        sb.appendLine("Exportados correctamente : $exportedCount")
        sb.appendLine("No disponibles / omitidos: $unavailableCount")
        sb.appendLine("------------------------------------------------------------------")
        if (items.isEmpty()) {
            sb.appendLine("Sin archivos multimedia adjuntos en los mensajes exportados.")
            return sb.toString()
        }
        items.forEachIndexed { idx, it ->
            sb.appendLine("${idx + 1}. [${it.status}] ${it.messageType} | MsgID=${it.messageId} | ${it.createdAtDisplay}")
            sb.appendLine("   Remitente : ${it.senderName}")
            if (it.originalTitle.isNotBlank()) sb.appendLine("   Título    : ${it.originalTitle}")
            if (it.zipPath.isNotBlank()) sb.appendLine("   Ruta ZIP  : ${it.zipPath} (${it.sizeBytes} bytes)")
            if (it.errorReason.isNotBlank()) sb.appendLine("   Motivo    : ${it.errorReason}")
        }
        return sb.toString()
    }

    private fun isMediaMessageForZip(msg: ChatMessage): Boolean {
        return msg.type in setOf(
            ChatMessageType.IMAGE.name,
            ChatMessageType.VIDEO.name,
            ChatMessageType.AUDIO.name,
            ChatMessageType.FILE.name,
            ChatMessageType.GIF.name,
            ChatMessageType.STICKER.name
        ) || msg.mediaUrl.isNotBlank()
    }

    private fun folderForMessageType(type: String, url: String, title: String): String {
        val lower = "$url $title".lowercase()
        return when (type) {
            ChatMessageType.IMAGE.name -> "multimedia/imagenes/"
            ChatMessageType.VIDEO.name -> "multimedia/videos/"
            ChatMessageType.AUDIO.name -> "multimedia/audios/"
            ChatMessageType.GIF.name, ChatMessageType.STICKER.name -> "multimedia/stickers_gif/"
            ChatMessageType.FILE.name -> when {
                lower.contains("video/") || lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mov") -> "multimedia/videos/"
                lower.contains("audio/") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") -> "multimedia/audios/"
                lower.contains("image/") || lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".webp") -> "multimedia/imagenes/"
                else -> "multimedia/documentos/"
            }
            else -> "multimedia/documentos/"
        }
    }

    private fun guessExtension(type: String, url: String, title: String): String {
        val lowerTitle = title.lowercase()
        val extFromTitle = lowerTitle.substringAfterLast('.', "").takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
        if (extFromTitle != null) return extFromTitle
        val path = runCatching { URI(url).path.orEmpty().lowercase() }.getOrDefault(url.lowercase())
        val extFromUrl = path.substringAfterLast('.', "").takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
        if (extFromUrl != null) return extFromUrl
        return when (type) {
            ChatMessageType.IMAGE.name -> "jpg"
            ChatMessageType.VIDEO.name -> "mp4"
            ChatMessageType.AUDIO.name -> "mp3"
            ChatMessageType.GIF.name -> "gif"
            ChatMessageType.STICKER.name -> "png"
            else -> "bin"
        }
    }

    private fun extForMime(mime: String): String = when (mime.lowercase()) {
        "application/pdf" -> "pdf"
        "text/plain" -> "txt"
        "text/csv" -> "csv"
        "application/json" -> "json"
        "application/msword" -> "doc"
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
        "application/vnd.ms-excel" -> "xls"
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/3gpp" -> "3gp"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/mp4", "audio/m4a" -> "m4a"
        "audio/wav" -> "wav"
        "audio/ogg" -> "ogg"
        "audio/aac" -> "aac"
        else -> ""
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "archivo" }
            .take(56)
    }

    private fun writeByteEntry(zipOut: ZipOutputStream, entryName: String, bytes: ByteArray) {
        zipOut.putNextEntry(ZipEntry(entryName))
        zipOut.write(bytes)
        zipOut.closeEntry()
    }
}
