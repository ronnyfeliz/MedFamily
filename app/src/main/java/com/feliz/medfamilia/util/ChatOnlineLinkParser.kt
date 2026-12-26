package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMessageType
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

data class OnlineLinkPreview(
    val url: String = "",
    val host: String = "",
    val title: String = "",
    val badgeLabel: String = "Enlace HTTPS",
    val description: String = "",
    val thumbnailUrl: String = "",
    val kind: ChatMessageType = ChatMessageType.FILE,
    val isExplicitDocumentOrCloud: Boolean = false
)

data class HtmlLinkMetadata(
    val title: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val siteName: String = ""
)

/**
 * Clasificador JVM puro y extractor de metadatos Open Graph / Twitter Cards / HTML
 * para vistas previas de enlaces web, documentos en línea y enlaces en nube.
 */
object ChatOnlineLinkParser {

    private val EXACT_TRUSTED_DOCUMENT_HOSTS = setOf(
        "drive.google.com",
        "docs.google.com",
        "dropbox.com",
        "www.dropbox.com",
        "dl.dropboxusercontent.com",
        "onedrive.live.com",
        "1drv.ms",
        "icloud.com",
        "www.icloud.com",
        "box.com",
        "app.box.com",
        "notion.so",
        "www.notion.so",
        "github.com",
        "raw.githubusercontent.com",
        "gist.github.com",
        "firebasestorage.googleapis.com",
        "storage.googleapis.com"
    )

    private val DANGEROUS_EXTENSIONS = listOf(
        ".apk", ".aab", ".exe", ".bat", ".cmd", ".com", ".msi",
        ".sh", ".scr", ".vbs", ".jar", ".dmg", ".pkg", ".deb", ".rpm"
    )

    private val DOCUMENT_EXTENSIONS = listOf(
        ".pdf", ".doc", ".docx", ".xls", ".xlsx", ".csv",
        ".ppt", ".pptx", ".txt", ".json"
    )

    fun isTrustedDocumentHost(host: String): Boolean {
        val h = host.lowercase()
        if (h in EXACT_TRUSTED_DOCUMENT_HOSTS) return true
        return h.endsWith(".sharepoint.com") || h.endsWith(".notion.site")
    }

    fun isDangerousExtension(pathLower: String): Boolean =
        DANGEROUS_EXTENSIONS.any { pathLower.endsWith(it) }

    fun isSafeWebUrl(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (url.isBlank() || url.any { it.isWhitespace() || it.isISOControl() }) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || !host.contains('.') || isPrivateOrLocal(host)) return false
        val pathLower = uri.path.orEmpty().lowercase()
        return !isDangerousExtension(pathLower)
    }

    fun detectFirstDocumentOrCloudLink(text: String): OnlineLinkPreview? {
        if (text.isBlank()) return null
        val urls = ChatPolicies.extractUrlsFromText(text)
        for (candidate in urls) {
            if (ChatVideoLinkParser.parseVideoUrl(candidate) != null) continue
            if (ChatUrlValidator.validateAttachmentUrl(candidate, isFile = true).isSuccess) {
                return buildFallbackPreview(candidate)
            }
        }
        return null
    }

    fun detectFirstWebLink(text: String): OnlineLinkPreview? {
        if (text.isBlank()) return null
        val urls = ChatPolicies.extractUrlsFromText(text)
        for (candidate in urls) {
            if (ChatVideoLinkParser.parseVideoUrl(candidate) != null) continue
            if (isSafeWebUrl(candidate)) {
                return buildFallbackPreview(candidate)
            }
        }
        return null
    }

    fun buildFallbackPreview(rawUrl: String): OnlineLinkPreview? {
        val url = rawUrl.trim()
        if (!isSafeWebUrl(url)) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.").orEmpty()
        val path = uri.path.orEmpty()
        val pathLower = path.lowercase()

        val decodedSegment = path.substringAfterLast('/')
            .let { seg -> runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg) }
            .trim()
            .takeIf { it.isNotBlank() && it != "view" && it != "edit" && it != "preview" }

        val explicitDocOrMedia = DOCUMENT_EXTENSIONS.any { pathLower.endsWith(it) } ||
            listOf(".mp3", ".m4a", ".wav", ".ogg", ".aac", ".mp4", ".webm", ".mov", ".m4v", ".3gp", ".mkv", ".png", ".jpg", ".jpeg", ".webp", ".svg", ".gif")
                .any { pathLower.endsWith(it) } ||
            isTrustedDocumentHost(uri.host?.lowercase().orEmpty())

        val (kind, badge) = when {
            pathLower.endsWith(".pdf") -> ChatMessageType.FILE to "PDF"
            pathLower.endsWith(".doc") || pathLower.endsWith(".docx") -> ChatMessageType.FILE to "Word"
            pathLower.endsWith(".xls") || pathLower.endsWith(".xlsx") || pathLower.endsWith(".csv") -> ChatMessageType.FILE to "Excel"
            pathLower.endsWith(".ppt") || pathLower.endsWith(".pptx") -> ChatMessageType.FILE to "Presentación"
            pathLower.endsWith(".txt") || pathLower.endsWith(".json") -> ChatMessageType.FILE to "Documento"
            listOf(".mp3", ".m4a", ".wav", ".ogg", ".aac").any { pathLower.endsWith(it) } -> ChatMessageType.AUDIO to "Audio HTTPS"
            listOf(".mp4", ".webm", ".mov", ".m4v", ".3gp", ".mkv").any { pathLower.endsWith(it) } -> ChatMessageType.VIDEO to "Video HTTPS"
            listOf(".png", ".jpg", ".jpeg", ".webp", ".svg").any { pathLower.endsWith(it) } -> ChatMessageType.IMAGE to "Imagen HTTPS"
            pathLower.endsWith(".gif") -> ChatMessageType.GIF to "GIF HTTPS"
            host == "drive.google.com" -> ChatMessageType.FILE to "Google Drive"
            host == "docs.google.com" && pathLower.contains("/spreadsheets") -> ChatMessageType.FILE to "Google Sheets"
            host == "docs.google.com" && pathLower.contains("/presentation") -> ChatMessageType.FILE to "Google Slides"
            host == "docs.google.com" -> ChatMessageType.FILE to "Google Docs"
            host.endsWith("dropbox.com") || host == "dl.dropboxusercontent.com" -> ChatMessageType.FILE to "Dropbox"
            host == "onedrive.live.com" || host == "1drv.ms" || host.endsWith(".sharepoint.com") -> ChatMessageType.FILE to "OneDrive"
            host.endsWith("icloud.com") -> ChatMessageType.FILE to "iCloud"
            host.endsWith("box.com") -> ChatMessageType.FILE to "Box"
            host.endsWith("notion.so") || host.endsWith(".notion.site") -> ChatMessageType.FILE to "Notion"
            host.endsWith("github.com") || host.endsWith("githubusercontent.com") -> ChatMessageType.FILE to "GitHub"
            host == "firebasestorage.googleapis.com" || host == "storage.googleapis.com" -> ChatMessageType.FILE to "Archivo en la nube"
            else -> ChatMessageType.FILE to "Sitio web"
        }

        val fallbackTitle = if (explicitDocOrMedia) {
            decodedSegment ?: if (badge.startsWith("Enlace") || badge == "Documento" || badge == "Sitio web") "Documento en $host" else "Documento en $badge"
        } else {
            ""
        }

        return OnlineLinkPreview(
            url = url,
            host = host,
            title = fallbackTitle.take(120),
            badgeLabel = badge,
            description = if (explicitDocOrMedia) host else "",
            thumbnailUrl = if (kind == ChatMessageType.IMAGE || kind == ChatMessageType.GIF) url else "",
            kind = kind,
            isExplicitDocumentOrCloud = explicitDocOrMedia
        )
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} KB"
        val mb = kb / 1024.0
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    fun resolveSafeThumbnailUrl(rawThumb: String, baseUrl: String): String {
        val clean = rawThumb.trim()
        if (clean.isBlank()) return ""
        val normalized = when {
            clean.startsWith("https://", ignoreCase = true) -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("http://", ignoreCase = true) -> return ""
            baseUrl.startsWith("https://", ignoreCase = true) -> runCatching {
                URI(baseUrl).resolve(clean).toString()
            }.getOrDefault("")
            else -> ""
        }
        return if (isSafeWebUrl(normalized)) normalized else ""
    }

    fun parseRichHtmlMetadata(html: String, baseUrl: String = ""): HtmlLinkMetadata {
        if (html.isBlank()) return HtmlLinkMetadata()
        val ogTitle = findMetaContent(html, "og:title")
            ?: findMetaContent(html, "twitter:title")
            ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)
        val ogDesc = findMetaContent(html, "og:description")
            ?: findMetaContent(html, "twitter:description")
            ?: findMetaContent(html, "description")
        val rawImage = findMetaContent(html, "og:image:secure_url")
            ?: findMetaContent(html, "og:image")
            ?: findMetaContent(html, "twitter:image:src")
            ?: findMetaContent(html, "twitter:image")
            ?: findLinkHref(html, "image_src")
        val ogSiteName = findMetaContent(html, "og:site_name")
        val cleanedRawImage = cleanHtmlText(rawImage.orEmpty())
        val safeThumb = resolveSafeThumbnailUrl(cleanedRawImage, baseUrl)

        return HtmlLinkMetadata(
            title = cleanHtmlText(ogTitle.orEmpty()).take(140),
            description = cleanHtmlText(ogDesc.orEmpty()).take(220),
            thumbnailUrl = safeThumb,
            siteName = cleanHtmlText(ogSiteName.orEmpty()).take(50)
        )
    }

    private fun isLikelyBlockedOrErrorTitle(title: String): Boolean {
        val lower = title.trim().lowercase()
        if (lower.isBlank()) return true
        return lower == "just a moment..." ||
            lower.startsWith("attention required") ||
            lower == "access denied" ||
            lower.startsWith("403 forbidden") ||
            lower.startsWith("404 not found") ||
            lower.startsWith("error 403") ||
            lower.startsWith("error 404") ||
            lower == "robot or human?" ||
            lower.contains("verify you are human") ||
            lower.contains("cloudflare") && lower.contains("security")
    }

    fun buildRichPreviewFromHttp(
        base: OnlineLinkPreview,
        responseCode: Int,
        contentType: String,
        htmlBody: String = "",
        contentLengthBytes: Long = -1L,
        headerFileName: String = ""
    ): OnlineLinkPreview? {
        if (responseCode !in 200..299 && responseCode != 206) {
            return if (base.isExplicitDocumentOrCloud) base else null
        }

        val cType = contentType.substringBefore(';').trim().lowercase()
        val badge = when {
            cType == "application/pdf" -> "PDF"
            cType.contains("wordprocessingml") || cType == "application/msword" -> "Word"
            cType.contains("spreadsheetml") || cType == "application/vnd.ms-excel" -> "Excel"
            cType.contains("presentationml") || cType == "application/vnd.ms-powerpoint" -> "Presentación"
            cType.startsWith("audio/") -> "Audio HTTPS"
            cType.startsWith("video/") -> "Video HTTPS"
            else -> base.badgeLabel
        }

        val isHtml = cType.contains("text/html") ||
            cType.contains("application/xhtml") ||
            (cType.isBlank() && htmlBody.contains("<html", ignoreCase = true))
        val sizeLabel = if (isHtml) "" else formatByteSize(contentLengthBytes)
        val htmlMeta = if (isHtml) parseRichHtmlMetadata(htmlBody, base.url) else HtmlLinkMetadata()

        val rawTitle = headerFileName.ifBlank { htmlMeta.title }
        val usableTitle = if (
            isHtml &&
            !base.isExplicitDocumentOrCloud &&
            htmlMeta.description.isBlank() &&
            htmlMeta.thumbnailUrl.isBlank() &&
            htmlMeta.siteName.isBlank() &&
            isLikelyBlockedOrErrorTitle(rawTitle)
        ) {
            ""
        } else {
            rawTitle.ifBlank { base.title }
        }
        val resolvedDesc = when {
            htmlMeta.description.isNotBlank() && !htmlMeta.description.equals(usableTitle, ignoreCase = true) ->
                if (sizeLabel.isNotBlank()) "$sizeLabel · ${htmlMeta.description}" else htmlMeta.description
            sizeLabel.isNotBlank() -> "$badge · $sizeLabel"
            base.isExplicitDocumentOrCloud -> base.description
            else -> ""
        }
        val resolvedThumb = htmlMeta.thumbnailUrl.ifBlank { base.thumbnailUrl }
        val hasAnyRichContent = usableTitle.isNotBlank() || resolvedDesc.isNotBlank() || resolvedThumb.isNotBlank()
        if (!hasAnyRichContent && !base.isExplicitDocumentOrCloud) {
            return null
        }

        val resolvedBadge = when {
            badge == "Sitio web" && htmlMeta.siteName.isNotBlank() -> htmlMeta.siteName
            badge == "Sitio web" && base.host.isNotBlank() -> base.host
            else -> badge
        }

        return base.copy(
            title = usableTitle.ifBlank { base.host }.take(140),
            badgeLabel = resolvedBadge,
            description = resolvedDesc.take(220),
            thumbnailUrl = resolvedThumb
        )
    }

    fun extractHtmlMetadata(html: String): Triple<String, String, String> {
        val m = parseRichHtmlMetadata(html)
        return Triple(m.title.take(120), m.description.take(180), m.thumbnailUrl)
    }

    private fun findMetaContent(html: String, key: String): String? {
        val escaped = Regex.escape(key)
        val patternA = Regex(
            "<meta[^>]+(?:property|name)=[\"']$escaped[\"'][^>]+content=[\"']([^\"']+)[\"']",
            setOf(RegexOption.IGNORE_CASE)
        )
        patternA.find(html)?.groupValues?.getOrNull(1)?.let { return it }
        val patternB = Regex(
            "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$escaped[\"']",
            setOf(RegexOption.IGNORE_CASE)
        )
        return patternB.find(html)?.groupValues?.getOrNull(1)
    }

    private fun findLinkHref(html: String, relKey: String): String? {
        val escaped = Regex.escape(relKey)
        val pattern = Regex(
            "<link[^>]+rel=[\"']$escaped[\"'][^>]+href=[\"']([^\"']+)[\"']",
            setOf(RegexOption.IGNORE_CASE)
        )
        pattern.find(html)?.groupValues?.getOrNull(1)?.let { return it }
        val patternRev = Regex(
            "<link[^>]+href=[\"']([^\"']+)[\"'][^>]+rel=[\"']$escaped[\"']",
            setOf(RegexOption.IGNORE_CASE)
        )
        return patternRev.find(html)?.groupValues?.getOrNull(1)
    }

    private val HTML_ENTITY_REGEX = Regex("&(#\\d+|#x[0-9A-Fa-f]+|[A-Za-z][A-Za-z0-9]+);")
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val CONTENT_TYPE_CHARSET_REGEX = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE)
    private val HTML_META_CHARSET_REGEX = Regex(
        "(?:<meta[^>]*charset\\s*=\\s*[\"']?|<\\?xml[^>]*encoding\\s*=\\s*[\"'])([A-Za-z0-9._-]+)",
        RegexOption.IGNORE_CASE
    )
    private val RFC5987_FILENAME_REGEX = Regex(
        "filename\\*\\s*=\\s*([^'\"\\s;]+)'[^']*'([^;\\r\\n]+)",
        RegexOption.IGNORE_CASE
    )
    private val QUOTED_OR_BARE_FILENAME_REGEX = Regex(
        "filename\\s*=\\s*(?:\"([^\"]*)\"|([^;\\r\\n]+))",
        RegexOption.IGNORE_CASE
    )

    private val NAMED_HTML_ENTITIES = mapOf(
        "amp" to "&",
        "quot" to "\"",
        "apos" to "'",
        "lt" to "<",
        "gt" to ">",
        "nbsp" to " ",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "lsquo" to "‘",
        "rsquo" to "’",
        "sbquo" to "‚",
        "ldquo" to "“",
        "rdquo" to "”",
        "bdquo" to "„",
        "laquo" to "«",
        "raquo" to "»",
        "bull" to "•",
        "middot" to "·",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "euro" to "€",
        "deg" to "°",
        "times" to "×",
        "divide" to "÷",
        "plusmn" to "±",
        "ordm" to "º",
        "ordf" to "ª",
        "iquest" to "¿",
        "iexcl" to "¡",
        "aacute" to "á",
        "Aacute" to "Á",
        "eacute" to "é",
        "Eacute" to "É",
        "iacute" to "í",
        "Iacute" to "Í",
        "oacute" to "ó",
        "Oacute" to "Ó",
        "uacute" to "ú",
        "Uacute" to "Ú",
        "uuml" to "ü",
        "Uuml" to "Ü",
        "ntilde" to "ñ",
        "Ntilde" to "Ñ",
        "ccedil" to "ç",
        "Ccedil" to "Ç",
        "agrave" to "à",
        "Agrave" to "À",
        "egrave" to "è",
        "Egrave" to "È",
        "igrave" to "ì",
        "Igrave" to "Ì",
        "ograve" to "ò",
        "Ograve" to "Ò",
        "ugrave" to "ù",
        "Ugrave" to "Ù",
        "atilde" to "ã",
        "Atilde" to "Ã",
        "otilde" to "õ",
        "Otilde" to "Õ",
        "acirc" to "â",
        "Acirc" to "Â",
        "ecirc" to "ê",
        "Ecirc" to "Ê",
        "icirc" to "î",
        "Icirc" to "Î",
        "ocirc" to "ô",
        "Ocirc" to "Ô",
        "ucirc" to "û",
        "Ucirc" to "Û"
    )

    fun resolveCharsetFromContentType(contentType: String): Charset? {
        val raw = CONTENT_TYPE_CHARSET_REGEX.find(contentType)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        return parseSupportedCharset(raw)
    }

    private fun parseSupportedCharset(rawName: String): Charset? {
        if (rawName.isBlank()) return null
        val normalized = when (rawName.trim().lowercase()) {
            "utf8" -> "UTF-8"
            "latin1", "latin-1", "iso8859-1" -> "ISO-8859-1"
            "cp1252", "win1252", "windows1252" -> "windows-1252"
            else -> rawName.trim()
        }
        return runCatching {
            if (Charset.isSupported(normalized)) Charset.forName(normalized) else null
        }.getOrNull()
    }

    private fun isValidUtf8(bytes: ByteArray, offset: Int, length: Int): Boolean {
        if (length <= 0) return true
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, offset, length))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun trimIncompleteTrailingUtf8(bytes: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0) return 0
        var tailCont = 0
        var idx = offset + length - 1
        while (idx >= offset && tailCont < 3 && (bytes[idx].toInt() and 0xC0) == 0x80) {
            tailCont++
            idx--
        }
        if (idx >= offset) {
            val b = bytes[idx].toInt() and 0xFF
            val expectedLen = when {
                (b and 0xE0) == 0xC0 -> 2
                (b and 0xF0) == 0xE0 -> 3
                (b and 0xF8) == 0xF0 -> 4
                else -> 1
            }
            val presentLen = (offset + length) - idx
            if (expectedLen > 1 && presentLen < expectedLen) {
                return length - presentLen
            }
        }
        return length
    }

    fun detectHtmlCharset(bytes: ByteArray, length: Int = bytes.size, contentType: String = ""): Charset {
        val safeLen = length.coerceIn(0, bytes.size)
        if (safeLen >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return Charsets.UTF_8
        }
        resolveCharsetFromContentType(contentType)?.let { return it }
        val headScanLen = safeLen.coerceAtMost(4096)
        if (headScanLen > 0) {
            val asciiHead = String(bytes, 0, headScanLen, Charsets.ISO_8859_1)
            val metaRaw = HTML_META_CHARSET_REGEX.find(asciiHead)?.groupValues?.getOrNull(1).orEmpty()
            parseSupportedCharset(metaRaw)?.let { return it }
        }
        val trimmedLen = trimIncompleteTrailingUtf8(bytes, 0, safeLen)
        if (isValidUtf8(bytes, 0, trimmedLen)) {
            return Charsets.UTF_8
        }
        return runCatching { Charset.forName("windows-1252") }.getOrElse { Charsets.ISO_8859_1 }
    }

    fun decodeHttpBytes(
        bytes: ByteArray,
        length: Int = bytes.size,
        contentType: String = "",
        isHtml: Boolean = false,
        allowPartialTailTrim: Boolean = false
    ): String {
        val safeLen = length.coerceIn(0, bytes.size)
        if (safeLen == 0) return ""
        val hasUtf8Bom = safeLen >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        val offset = if (hasUtf8Bom) 3 else 0
        var bodyLen = safeLen - offset
        val charset = if (isHtml) {
            detectHtmlCharset(bytes, safeLen, contentType)
        } else {
            resolveCharsetFromContentType(contentType)
                ?: if (isValidUtf8(bytes, offset, if (allowPartialTailTrim) trimIncompleteTrailingUtf8(bytes, offset, bodyLen) else bodyLen)) {
                    Charsets.UTF_8
                } else {
                    runCatching { Charset.forName("windows-1252") }.getOrElse { Charsets.ISO_8859_1 }
                }
        }
        if (allowPartialTailTrim && charset == Charsets.UTF_8) {
            bodyLen = trimIncompleteTrailingUtf8(bytes, offset, bodyLen)
        }
        return if (bodyLen <= 0) "" else String(bytes, offset, bodyLen, charset)
    }

    fun extractContentDispositionFileName(contentDisposition: String): String {
        if (contentDisposition.isBlank()) return ""
        RFC5987_FILENAME_REGEX.find(contentDisposition)?.let { match ->
            val charsetName = parseSupportedCharset(match.groupValues[1])?.name() ?: "UTF-8"
            val encoded = match.groupValues[2].trim().trim('"')
            val decoded = runCatching {
                URLDecoder.decode(encoded.replace("+", "%2B"), charsetName)
            }.getOrElse { encoded }
            if (decoded.isNotBlank()) return decoded.trim()
        }
        QUOTED_OR_BARE_FILENAME_REGEX.find(contentDisposition)?.let { match ->
            val raw = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim().trim('"')
            if (raw.isNotBlank()) return raw
        }
        return ""
    }

    fun unescapeHtmlEntities(raw: String, stripTags: Boolean = false): String {
        if (raw.isBlank()) return ""
        var text = if (stripTags) raw.replace(HTML_TAG_REGEX, " ") else raw
        text = HTML_ENTITY_REGEX.replace(text) { match ->
            val token = match.groupValues[1]
            when {
                token.startsWith("#x", ignoreCase = true) -> {
                    val code = token.substring(2).toIntOrNull(16)
                    decodeHtmlCodePoint(code)
                }
                token.startsWith("#") -> {
                    val code = token.substring(1).toIntOrNull()
                    decodeHtmlCodePoint(code)
                }
                else -> NAMED_HTML_ENTITIES[token] ?: NAMED_HTML_ENTITIES[token.lowercase()] ?: match.value
            }
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun decodeHtmlCodePoint(code: Int?): String {
        if (code == null) return ""
        if (code == 160 || code in 9..13) return " "
        if (code in 32..Character.MAX_CODE_POINT &&
            code !in Character.MIN_SURROGATE.code..Character.MAX_SURROGATE.code
        ) {
            return String(Character.toChars(code))
        }
        return ""
    }

    private fun cleanHtmlText(raw: String): String = unescapeHtmlEntities(raw, stripTags = false)

    private fun isPrivateOrLocal(host: String): Boolean {
        return host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("10.") ||
            host.startsWith("192.168.") ||
            host.startsWith("169.254.") ||
            host.matches(Regex("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*")) ||
            host.contains("::1")
    }
}
