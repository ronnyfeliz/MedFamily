package com.feliz.medfamilia.util

import android.content.Context
import com.feliz.medfamilia.data.model.ChatWallpaperType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class RemoteWallpaperPageResult(
    val items: List<ChatWallpaperOption>,
    val page: Int,
    val hasMore: Boolean,
    val providerName: String,
    val fromCache: Boolean = false,
    val isOfflineStaleFallback: Boolean = false,
    val warningMessage: String = ""
)

/**
 * Cliente de fondos de chat en línea basado en APIs abiertas sin claves privadas en cliente:
 * - Primario: Openverse API (CC0 / Creative Commons con atribución explícita, sin clave privada).
 * - Respaldo: Wikimedia Commons MediaWiki API (archivos bitmap CC/PD con metadatos extmetadata).
 *
 * Incluye caché LRU en memoria + caché persistente en disco con TTL (evita descargas repetidas),
 * carga progresiva paginada y respaldo en caché si no hay conexión.
 */
object ChatWallpaperRemoteService {

    private const val PAGE_SIZE = 12
    private const val FRESH_CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 horas
    private const val STALE_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 días offline
    private const val MAX_MEMORY_CACHE_ENTRIES = 48
    private const val MAX_DISK_CACHE_FILES = 40

    private data class MemoryCacheEntry(
        val fetchedAtMillis: Long,
        val rawUnifiedJson: String,
        val result: RemoteWallpaperPageResult
    )

    private val memoryCache = LinkedHashMap<String, MemoryCacheEntry>(32, 0.75f, true)
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<RemoteWallpaperPageResult>>()

    fun clearMemoryCacheForTests() {
        synchronized(memoryCache) { memoryCache.clear() }
    }

    fun getCachedPage(
        context: Context?,
        category: WallpaperStyleCategory,
        query: String = "",
        page: Int = 1,
        nowMillis: Long = System.currentTimeMillis()
    ): RemoteWallpaperPageResult? {
        val key = buildCacheKey(category, query, page)
        synchronized(memoryCache) {
            val mem = memoryCache[key]
            if (mem != null && nowMillis - mem.fetchedAtMillis < FRESH_CACHE_TTL_MS) {
                return mem.result.copy(fromCache = true)
            }
        }
        val disk = readDiskCache(context, key)
        if (disk != null && nowMillis - disk.first < FRESH_CACHE_TTL_MS) {
            return parseUnifiedCachePayload(disk.second, category, page)?.copy(fromCache = true)
        }
        return null
    }

    suspend fun fetchWallpapersPage(
        context: Context?,
        category: WallpaperStyleCategory,
        query: String = "",
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<RemoteWallpaperPageResult> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val key = buildCacheKey(category, query, safePage)
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            getCachedPage(context, category, query, safePage, now)?.let { cached ->
                return@withContext Result.success(cached)
            }
        }

        var isOwner = false
        val deferred = inFlightRequests.computeIfAbsent(key) {
            isOwner = true
            CompletableDeferred()
        }
        if (!isOwner) {
            return@withContext runCatching { deferred.await() }
        }

        try {
            val freshResult = fetchFromProviders(category, query, safePage)
            if (freshResult != null && freshResult.items.isNotEmpty()) {
                val serialized = serializeUnifiedCachePayload(freshResult)
                putMemoryAndDiskCache(context, key, now, serialized, freshResult)
                deferred.complete(freshResult)
                return@withContext Result.success(freshResult)
            }

            // Sin red o error remoto: ofrecer caché previo aunque haya expirado el TTL fresco
            val staleMem = synchronized(memoryCache) { memoryCache[key] }
            if (staleMem != null && now - staleMem.fetchedAtMillis <= STALE_CACHE_TTL_MS) {
                val stale = staleMem.result.copy(
                    fromCache = true,
                    isOfflineStaleFallback = true,
                    warningMessage = "Sin conexión o API ocupada: mostrando resultados guardados en caché."
                )
                deferred.complete(stale)
                return@withContext Result.success(stale)
            }

            val staleDisk = readDiskCache(context, key)
            if (staleDisk != null && now - staleDisk.first <= STALE_CACHE_TTL_MS) {
                val parsed = parseUnifiedCachePayload(staleDisk.second, category, safePage)?.copy(
                    fromCache = true,
                    isOfflineStaleFallback = true,
                    warningMessage = "Sin conexión o API ocupada: mostrando resultados guardados en caché."
                )
                if (parsed != null) {
                    deferred.complete(parsed)
                    return@withContext Result.success(parsed)
                }
            }

            val failure = IllegalStateException(
                if (freshResult != null) {
                    "No se encontraron imágenes adecuadas en esta categoría."
                } else {
                    "No fue posible conectar con la galería en línea. Puedes usar cualquiera de los fondos locales sin conexión."
                }
            )
            deferred.completeExceptionally(failure)
            Result.failure(failure)
        } catch (e: Exception) {
            deferred.completeExceptionally(e)
            Result.failure(e)
        } finally {
            inFlightRequests.remove(key, deferred)
        }
    }

    private fun fetchFromProviders(
        category: WallpaperStyleCategory,
        rawQuery: String,
        page: Int
    ): RemoteWallpaperPageResult? {
        val cleanQuery = rawQuery.trim()
        val effectiveOvQuery = if (cleanQuery.isNotBlank()) {
            "$cleanQuery ${category.onlineQuery.substringBefore(' ')}"
        } else {
            category.onlineQuery
        }
        val ovJson = httpGetString(buildOpenverseUrl(effectiveOvQuery, page))
        if (ovJson != null) {
            val ovResult = runCatching { parseOpenversePage(ovJson, category, page) }.getOrNull()
            if (ovResult != null && ovResult.items.isNotEmpty()) {
                return ovResult
            }
        }

        // Respaldo automático con Wikimedia Commons API (sin clave privada)
        val effectiveWmQuery = if (cleanQuery.isNotBlank()) {
            "$cleanQuery ${category.wikimediaQuery.substringBefore(' ')} filetype:bitmap"
        } else {
            "${category.wikimediaQuery} filetype:bitmap"
        }
        val wmJson = httpGetString(buildWikimediaUrl(effectiveWmQuery, page))
        if (wmJson != null) {
            val wmResult = runCatching { parseWikimediaPage(wmJson, category, page) }.getOrNull()
            if (wmResult != null && wmResult.items.isNotEmpty()) {
                return wmResult
            }
        }

        return if (ovJson != null || wmJson != null) {
            RemoteWallpaperPageResult(
                items = emptyList(),
                page = page,
                hasMore = false,
                providerName = "Openverse / Wikimedia Commons"
            )
        } else {
            null
        }
    }

    fun buildOpenverseUrl(query: String, page: Int, pageSize: Int = PAGE_SIZE): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return "https://api.openverse.org/v1/images/?q=$encoded&page=$page&page_size=$pageSize" +
            "&aspect_ratio=tall&mature=false"
    }

    fun buildWikimediaUrl(query: String, page: Int, pageSize: Int = PAGE_SIZE): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val offset = ((page - 1).coerceAtLeast(0)) * pageSize
        return "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6" +
            "&gsrsearch=$encoded&gsrlimit=$pageSize&gsroffset=$offset" +
            "&prop=imageinfo&iiprop=url|mime|size|extmetadata&iiurlwidth=1080" +
            "&iiextmetadatafilter=Artist|LicenseShortName|LicenseUrl&format=json&origin=*"
    }

    @Suppress("UNCHECKED_CAST")
    fun parseOpenversePage(
        jsonText: String,
        category: WallpaperStyleCategory,
        page: Int
    ): RemoteWallpaperPageResult {
        val root = SimpleJson.parseObject(jsonText)
        val results = root.asList("results")
        val pageCount = root.asInt("page_count", page)
        val parsed = mutableListOf<ChatWallpaperOption>()

        results.forEachIndexed { i, entry ->
            val obj = entry as? Map<String, Any?> ?: return@forEachIndexed
            if (obj.asBool("mature", false)) return@forEachIndexed

            val rawUrl = obj.asStr("url").trim()
            if (!isAcceptableWallpaperImageUrl(rawUrl)) return@forEachIndexed

            val width = obj.asInt("width", 0)
            val height = obj.asInt("height", 0)
            if ((width in 1 until 480) || (height in 1 until 480)) return@forEachIndexed

            val rawThumb = obj.asStr("thumbnail").trim()
            val safeThumb = if (ChatOnlineLinkParser.isSafeWebUrl(rawThumb)) rawThumb else rawUrl

            val title = obj.asStr("title")
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { "${category.label} #${i + 1}" }
                .take(44)
            val creator = obj.asStr("creator").trim().ifBlank { "Autor verificado en Openverse" }
            val licenseCode = formatOpenverseLicense(
                obj.asStr("license"),
                obj.asStr("license_version")
            )
            val landingUrl = obj.asStr("foreign_landing_url")
                .trim()
                .takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
                ?: obj.asStr("license_url").trim().takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
                ?: ""

            val id = obj.asStr("id").ifBlank { "ov_${page}_$i" }
            parsed += ChatWallpaperOption(
                id = rawUrl,
                title = title,
                subtitle = ChatWallpaperCatalog.buildRemoteSubtitle(creator, licenseCode, "Openverse"),
                type = ChatWallpaperType.REMOTE_IMAGE,
                colors = listOf(0xFF0F172A),
                isDarkBackdrop = true,
                patternKind = "remote_$id",
                category = category,
                remoteImageUrl = rawUrl,
                remoteThumbnailUrl = safeThumb,
                author = creator.take(60),
                licenseLabel = licenseCode.take(36),
                sourcePlatform = "Openverse",
                sourceLandingUrl = landingUrl
            )
        }

        return RemoteWallpaperPageResult(
            items = parsed.distinctBy { it.remoteImageUrl },
            page = page,
            hasMore = page < pageCount && parsed.isNotEmpty(),
            providerName = "Openverse"
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun parseWikimediaPage(
        jsonText: String,
        category: WallpaperStyleCategory,
        page: Int
    ): RemoteWallpaperPageResult {
        val root = SimpleJson.parseObject(jsonText)
        val queryObj = root.asMap("query") ?: return RemoteWallpaperPageResult(
            items = emptyList(),
            page = page,
            hasMore = false,
            providerName = "Wikimedia Commons"
        )
        val pagesObj = queryObj.asMap("pages") ?: return RemoteWallpaperPageResult(
            items = emptyList(),
            page = page,
            hasMore = false,
            providerName = "Wikimedia Commons"
        )
        val hasContinue = root.asMap("continue") != null
        val parsed = mutableListOf<ChatWallpaperOption>()

        for ((k, pageVal) in pagesObj) {
            val pageObj = pageVal as? Map<String, Any?> ?: continue
            val infoArr = pageObj.asList("imageinfo")
            val info = infoArr.firstOrNull() as? Map<String, Any?> ?: continue

            val mime = info.asStr("mime").lowercase()
            if (mime !in setOf("image/jpeg", "image/png", "image/webp")) continue

            val sizeBytes = info.asLong("size", 0L)
            if (sizeBytes > 12_000_000L) continue

            val width = info.asInt("width", 0)
            val height = info.asInt("height", 0)
            if ((width in 1 until 480) || (height in 1 until 480)) continue

            // Preferir thumburl redimensionada (iiurlwidth=1080) para evitar descargar archivos RAW de 20 MB
            val thumbUrl = info.asStr("thumburl").trim()
            val origUrl = info.asStr("url").trim()
            val chosenImageUrl = when {
                isAcceptableWallpaperImageUrl(thumbUrl) -> thumbUrl
                isAcceptableWallpaperImageUrl(origUrl) -> origUrl
                else -> continue
            }

            val extMeta = info.asMap("extmetadata")
            val artistRaw = extMeta?.asMap("Artist")?.asStr("value").orEmpty()
            val licenseRaw = extMeta?.asMap("LicenseShortName")?.asStr("value").orEmpty()
            val artistClean = stripHtml(artistRaw).ifBlank { "Contribuidor Wikimedia Commons" }.take(60)
            val licenseClean = stripHtml(licenseRaw).ifBlank { "CC / Dominio público" }.take(36)

            val title = pageObj.asStr("title")
                .removePrefix("File:")
                .substringBeforeLast('.')
                .replace('_', ' ')
                .trim()
                .ifBlank { "${category.label} Wikimedia" }
                .take(44)

            val landingUrl = info.asStr("descriptionurl")
                .trim()
                .takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
                ?: ""

            parsed += ChatWallpaperOption(
                id = chosenImageUrl,
                title = title,
                subtitle = ChatWallpaperCatalog.buildRemoteSubtitle(artistClean, licenseClean, "Wikimedia Commons"),
                type = ChatWallpaperType.REMOTE_IMAGE,
                colors = listOf(0xFF0F172A),
                isDarkBackdrop = true,
                patternKind = "wm_$k",
                category = category,
                remoteImageUrl = chosenImageUrl,
                remoteThumbnailUrl = chosenImageUrl,
                author = artistClean,
                licenseLabel = licenseClean,
                sourcePlatform = "Wikimedia Commons",
                sourceLandingUrl = landingUrl
            )
        }

        return RemoteWallpaperPageResult(
            items = parsed.distinctBy { it.remoteImageUrl },
            page = page,
            hasMore = hasContinue && parsed.isNotEmpty(),
            providerName = "Wikimedia Commons"
        )
    }

    private fun isAcceptableWallpaperImageUrl(url: String): Boolean {
        if (!ChatOnlineLinkParser.isSafeWebUrl(url)) return false
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return !path.endsWith(".svg") && !path.endsWith(".gif") && !path.endsWith(".tif") && !path.endsWith(".tiff")
    }

    private fun formatOpenverseLicense(rawLicense: String, version: String): String {
        val code = rawLicense.trim().lowercase()
        val v = version.trim()
        return when (code) {
            "cc0" -> if (v.isNotBlank()) "CC0 $v" else "CC0"
            "pdm" -> "Dominio público"
            "" -> "Licencia abierta"
            else -> {
                val base = "CC ${code.uppercase()}"
                if (v.isNotBlank()) "$base $v" else base
            }
        }
    }

    private fun stripHtml(raw: String): String =
        ChatOnlineLinkParser.unescapeHtmlEntities(raw, stripTags = true)

    private fun httpGetString(endpoint: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "MedFamilyApp/1.1 (Android; Contact: innovatech.1801@gmail.com)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) {
                return null
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildCacheKey(category: WallpaperStyleCategory, query: String, page: Int): String =
        "${category.name}|${query.trim().lowercase()}|p$page"

    private fun putMemoryAndDiskCache(
        context: Context?,
        key: String,
        fetchedAtMillis: Long,
        serializedJson: String,
        result: RemoteWallpaperPageResult
    ) {
        synchronized(memoryCache) {
            memoryCache[key] = MemoryCacheEntry(
                fetchedAtMillis = fetchedAtMillis,
                rawUnifiedJson = serializedJson,
                result = result
            )
            while (memoryCache.size > MAX_MEMORY_CACHE_ENTRIES) {
                val eldestKey = memoryCache.entries.firstOrNull()?.key ?: break
                memoryCache.remove(eldestKey)
            }
        }
        writeDiskCache(context, key, fetchedAtMillis, serializedJson)
    }

    fun serializeUnifiedCachePayload(result: RemoteWallpaperPageResult): String {
        val itemsJson = result.items.joinToString(separator = ",") { item ->
            buildString {
                append("{")
                append("\"title\":\"").append(SimpleJson.escape(item.title)).append("\",")
                append("\"remoteImageUrl\":\"").append(SimpleJson.escape(item.remoteImageUrl)).append("\",")
                append("\"remoteThumbnailUrl\":\"").append(SimpleJson.escape(item.remoteThumbnailUrl)).append("\",")
                append("\"author\":\"").append(SimpleJson.escape(item.author)).append("\",")
                append("\"licenseLabel\":\"").append(SimpleJson.escape(item.licenseLabel)).append("\",")
                append("\"sourcePlatform\":\"").append(SimpleJson.escape(item.sourcePlatform)).append("\",")
                append("\"sourceLandingUrl\":\"").append(SimpleJson.escape(item.sourceLandingUrl)).append("\"")
                append("}")
            }
        }
        return buildString {
            append("{")
            append("\"page\":").append(result.page).append(",")
            append("\"hasMore\":").append(result.hasMore).append(",")
            append("\"providerName\":\"").append(SimpleJson.escape(result.providerName)).append("\",")
            append("\"items\":[").append(itemsJson).append("]")
            append("}")
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseUnifiedCachePayload(
        jsonText: String,
        category: WallpaperStyleCategory,
        page: Int
    ): RemoteWallpaperPageResult? = runCatching {
        val obj = SimpleJson.parseObject(jsonText)
        val arr = obj.asList("items")
        val items = mutableListOf<ChatWallpaperOption>()
        for (entry in arr) {
            val it = entry as? Map<String, Any?> ?: continue
            val url = it.asStr("remoteImageUrl")
            if (!isAcceptableWallpaperImageUrl(url)) continue
            val thumb = it.asStr("remoteThumbnailUrl").takeIf { t -> ChatOnlineLinkParser.isSafeWebUrl(t) } ?: url
            val author = it.asStr("author")
            val license = it.asStr("licenseLabel")
            val source = it.asStr("sourcePlatform")
            items += ChatWallpaperOption(
                id = url,
                title = it.asStr("title").ifBlank { category.label },
                subtitle = ChatWallpaperCatalog.buildRemoteSubtitle(author, license, source),
                type = ChatWallpaperType.REMOTE_IMAGE,
                colors = listOf(0xFF0F172A),
                isDarkBackdrop = true,
                category = category,
                remoteImageUrl = url,
                remoteThumbnailUrl = thumb,
                author = author,
                licenseLabel = license,
                sourcePlatform = source,
                sourceLandingUrl = it.asStr("sourceLandingUrl")
            )
        }
        RemoteWallpaperPageResult(
            items = items,
            page = obj.asInt("page", page),
            hasMore = obj.asBool("hasMore", false),
            providerName = obj.asStr("providerName").ifBlank { "Caché local" },
            fromCache = true
        )
    }.getOrNull()

    private fun cacheDir(context: Context?): File? {
        val dir = context?.cacheDir?.let { File(it, "wallpaper_api_cache") } ?: return null
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun hashKey(key: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun writeDiskCache(context: Context?, key: String, timestampMillis: Long, payload: String) {
        val dir = cacheDir(context) ?: return
        runCatching {
            val file = File(dir, "${hashKey(key)}.json")
            val wrapper = "{\"fetchedAt\":$timestampMillis,\"payloadJson\":\"${SimpleJson.escape(payload)}\"}"
            file.writeText(wrapper, Charsets.UTF_8)
            val allFiles = dir.listFiles()?.sortedBy { it.lastModified() } ?: return@runCatching
            if (allFiles.size > MAX_DISK_CACHE_FILES) {
                allFiles.take(allFiles.size - MAX_DISK_CACHE_FILES).forEach { it.delete() }
            }
        }
    }

    private fun readDiskCache(context: Context?, key: String): Pair<Long, String>? {
        val dir = cacheDir(context) ?: return null
        val file = File(dir, "${hashKey(key)}.json")
        if (!file.exists()) return null
        return runCatching {
            val obj = SimpleJson.parseObject(file.readText(Charsets.UTF_8))
            val ts = obj.asLong("fetchedAt", 0L)
            val payload = obj.asStr("payloadJson")
            if (ts <= 0L || payload.isBlank()) null else ts to payload
        }.getOrNull()
    }
}

private fun Map<String, Any?>.asStr(key: String): String = (this[key] as? String).orEmpty()

private fun Map<String, Any?>.asBool(key: String, default: Boolean): Boolean =
    (this[key] as? Boolean) ?: default

private fun Map<String, Any?>.asInt(key: String, default: Int): Int =
    (this[key] as? Number)?.toInt() ?: default

private fun Map<String, Any?>.asLong(key: String, default: Long): Long =
    (this[key] as? Number)?.toLong() ?: default

@Suppress("UNCHECKED_CAST")
private fun Map<String, Any?>.asMap(key: String): Map<String, Any?>? =
    this[key] as? Map<String, Any?>

private fun Map<String, Any?>.asList(key: String): List<Any?> =
    (this[key] as? List<Any?>).orEmpty()

/**
 * Analizador JSON puro en Kotlin (RFC 8259) sin dependencias Android (org.json),
 * garantizando idéntica ejecución en Android Runtime y pruebas unitarias JVM.
 */
private object SimpleJson {

    fun escape(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> append(ch)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseObject(input: String): Map<String, Any?> {
        val reader = Reader(input)
        val parsed = reader.readValue()
        return parsed as? Map<String, Any?> ?: emptyMap()
    }

    private class Reader(private val src: String) {
        private var pos = 0

        fun readValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++ // skip '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = if (pos < src.length && src[pos] == '"') readString() else break
                skipWhitespace()
                if (pos < src.length && src[pos] == ':') pos++
                val value = readValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return map
        }

        private fun readArray(): List<Any?> {
            pos++ // skip '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(readValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return list
        }

        private fun readString(): String {
            pos++ // skip opening '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) break
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 <= src.length) {
                                    val hex = src.substring(pos, pos + 4)
                                    hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                    pos += 4
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                pos++
                false
            }
        }

        private fun readNull(): Any? {
            if (src.startsWith("null", pos)) pos += 4 else pos++
            return null
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < src.length && src[pos] in "-0123456789.eE+") {
                pos++
            }
            val token = src.substring(start, pos)
            if (token.isBlank()) return 0
            return if (token.contains('.') || token.contains('e', ignoreCase = true)) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
