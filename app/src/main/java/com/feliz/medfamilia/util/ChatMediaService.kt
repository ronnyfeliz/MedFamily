package com.feliz.medfamilia.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.OnlineVideoPlatform
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

enum class MediaSearchErrorKind {
    NETWORK_UNAVAILABLE,
    PROVIDER_ERROR
}

class MediaSearchException(
    val kind: MediaSearchErrorKind,
    override val message: String,
    val httpCode: Int? = null
) : Exception(message)

data class ChatGroupPhotoPreset(
    val id: String,
    val title: String,
    val url: String,
    val category: String,
    val useFitScale: Boolean = false
)

data class MediaSearchPageResult(
    val items: List<ChatMediaItem>,
    val page: Int,
    val hasMore: Boolean,
    val providerName: String,
    val fromCache: Boolean = false
)

private sealed class HttpFetchOutcome {
    data class Success(val body: String) : HttpFetchOutcome()
    data class HttpError(val code: Int, val detail: String) : HttpFetchOutcome()
    data class NetworkError(val detail: String) : HttpFetchOutcome()
}

private data class CachedMediaSearchEntry(
    val fetchedAtMillis: Long,
    val result: MediaSearchPageResult
)

private data class OpenMojiCatalogEntry(
    val hexcode: String,
    val annotation: String,
    val tags: String,
    val group: String,
    val subgroups: String
) {
    val searchHaystack: String = ChatMediaLibraryPolicy.normalizeSearchText(
        "$annotation $tags $group $subgroups"
    )
}

sealed class LinkPreviewCacheEntry {
    abstract val fetchedAtMillis: Long

    data class Available(
        val preview: OnlineLinkPreview,
        override val fetchedAtMillis: Long = System.currentTimeMillis()
    ) : LinkPreviewCacheEntry()

    data class Unavailable(
        val reason: String,
        override val fetchedAtMillis: Long = System.currentTimeMillis()
    ) : LinkPreviewCacheEntry()
}

enum class ChatMediaCategory(val label: String) {
    PHOTOS("Fotos"),
    VIDEOS("Videos"),
    DOCUMENTS("Documentos"),
    AUDIOS("Audios"),
    LINKS("Enlaces")
}

data class ChatGalleryEntry(
    val id: String,
    val messageId: String,
    val category: ChatMediaCategory,
    val messageType: ChatMessageType,
    val title: String,
    val url: String,
    val senderId: String,
    val senderName: String,
    val createdAt: Long,
    val description: String = "",
    val isAvailable: Boolean = true
)

data class ChatMediaCategorized(
    val photos: List<ChatGalleryEntry> = emptyList(),
    val videos: List<ChatGalleryEntry> = emptyList(),
    val documents: List<ChatGalleryEntry> = emptyList(),
    val audios: List<ChatGalleryEntry> = emptyList(),
    val links: List<ChatGalleryEntry> = emptyList()
) {
    val totalCount: Int get() = photos.size + videos.size + documents.size + audios.size + links.size
}

object ChatMediaService {

    @Volatile
    private var sharedLoader: ImageLoader? = null

    fun getImageLoader(context: Context): ImageLoader {
        return sharedLoader ?: synchronized(this) {
            val appContext = context.applicationContext
            sharedLoader ?: ImageLoader.Builder(appContext)
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(0.20)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appContext.cacheDir.resolve("coil_image_cache"))
                        .maxSizeBytes(64L * 1024L * 1024L)
                        .build()
                }
                .respectCacheHeaders(false)
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .crossfade(true)
                .build()
                .also { sharedLoader = it }
        }
    }

    val groupPhotoCategories: List<String> = listOf(
        "Todas",
        "MedFamily",
        "Familia y hogar",
        "Salud y bienestar",
        "Corazones y cuidado",
        "Naturaleza",
        "Mascotas",
        "Ilustraciones familiares",
        "Diseños abstractos",
        "Iconos y símbolos",
        "Estilos minimalistas"
    )

    val groupPhotoCatalog: List<ChatGroupPhotoPreset> = listOf(
        // Originales conservados
        ChatGroupPhotoPreset("logo_medfamily", "Logo MedFamily", "preset://ic_logo", "MedFamily", useFitScale = true),
        ChatGroupPhotoPreset("banner_medfamily", "Banner Oficial", "preset://img_banner_official", "MedFamily", useFitScale = true),
        ChatGroupPhotoPreset("icon_medfamily", "Icono MedFamily", "preset://ic_app_icon_foreground", "MedFamily", useFitScale = true),
        ChatGroupPhotoPreset("avatar_familia_1", "Familia Toon 1", "preset://avatar_toon_1", "Ilustraciones familiares", useFitScale = true),
        ChatGroupPhotoPreset("avatar_familia_2", "Familia Toon 2", "preset://avatar_toon_2", "Ilustraciones familiares", useFitScale = true),
        ChatGroupPhotoPreset("avatar_familia_3", "Familia Memo 1", "preset://avatar_memo_1", "Ilustraciones familiares", useFitScale = true),
        ChatGroupPhotoPreset("avatar_familia_4", "Familia Bluey 1", "preset://avatar_bluey_1", "Ilustraciones familiares", useFitScale = true),
        ChatGroupPhotoPreset("avatar_familia_5", "Familia Teams 1", "preset://avatar_teams_1", "Ilustraciones familiares", useFitScale = true),

        // Familia y hogar
        ChatGroupPhotoPreset("grp_home_cozy", "Hogar acogedor", "preset://grp_home_cozy", "Familia y hogar"),
        ChatGroupPhotoPreset("grp_home_garden", "Casa con jardín", "preset://grp_home_garden", "Familia y hogar"),
        ChatGroupPhotoPreset("grp_home_roof", "Bajo un mismo techo", "preset://grp_home_roof", "Familia y hogar"),
        ChatGroupPhotoPreset("grp_home_night", "Hogar nocturno", "preset://grp_home_night", "Familia y hogar"),

        // Salud y bienestar
        ChatGroupPhotoPreset("grp_health_cross", "Escudo de salud", "preset://grp_health_cross", "Salud y bienestar"),
        ChatGroupPhotoPreset("grp_health_pulse", "Latido vital", "preset://grp_health_pulse", "Salud y bienestar"),
        ChatGroupPhotoPreset("grp_health_steth", "Estetoscopio", "preset://grp_health_steth", "Salud y bienestar"),
        ChatGroupPhotoPreset("grp_health_lotus", "Loto de bienestar", "preset://grp_health_lotus", "Salud y bienestar"),

        // Corazones y cuidado
        ChatGroupPhotoPreset("grp_care_heart_hands", "Manos que cuidan", "preset://grp_care_heart_hands", "Corazones y cuidado"),
        ChatGroupPhotoPreset("grp_care_duo_hearts", "Corazones unidos", "preset://grp_care_duo_hearts", "Corazones y cuidado"),
        ChatGroupPhotoPreset("grp_care_ribbon", "Lazo de cuidado", "preset://grp_care_ribbon", "Corazones y cuidado"),
        ChatGroupPhotoPreset("grp_care_hug", "Abrazo cálido", "preset://grp_care_hug", "Corazones y cuidado"),

        // Naturaleza
        ChatGroupPhotoPreset("grp_nat_mountains", "Montañas y sol", "preset://grp_nat_mountains", "Naturaleza"),
        ChatGroupPhotoPreset("grp_nat_forest", "Bosque sereno", "preset://grp_nat_forest", "Naturaleza"),
        ChatGroupPhotoPreset("grp_nat_leaf", "Hojas verdes", "preset://grp_nat_leaf", "Naturaleza"),
        ChatGroupPhotoPreset("grp_nat_ocean", "Mar al atardecer", "preset://grp_nat_ocean", "Naturaleza"),

        // Mascotas
        ChatGroupPhotoPreset("grp_pet_paw", "Huellita feliz", "preset://grp_pet_paw", "Mascotas"),
        ChatGroupPhotoPreset("grp_pet_cat", "Gatito amigable", "preset://grp_pet_cat", "Mascotas"),
        ChatGroupPhotoPreset("grp_pet_dog", "Perrito fiel", "preset://grp_pet_dog", "Mascotas"),
        ChatGroupPhotoPreset("grp_pet_bird", "Pajarito alegre", "preset://grp_pet_bird", "Mascotas"),

        // Ilustraciones familiares adicionales
        ChatGroupPhotoPreset("grp_fam_trio", "Familia unida", "preset://grp_fam_trio", "Ilustraciones familiares"),
        ChatGroupPhotoPreset("grp_fam_tree", "Árbol familiar", "preset://grp_fam_tree", "Ilustraciones familiares"),
        ChatGroupPhotoPreset("grp_fam_hands", "Círculo de apoyo", "preset://grp_fam_hands", "Ilustraciones familiares"),

        // Diseños abstractos
        ChatGroupPhotoPreset("grp_abs_waves", "Ondas azules", "preset://grp_abs_waves", "Diseños abstractos"),
        ChatGroupPhotoPreset("grp_abs_aurora", "Aurora boreal", "preset://grp_abs_aurora", "Diseños abstractos"),
        ChatGroupPhotoPreset("grp_abs_circles", "Círculos suaves", "preset://grp_abs_circles", "Diseños abstractos"),
        ChatGroupPhotoPreset("grp_abs_prism", "Prisma geométrico", "preset://grp_abs_prism", "Diseños abstractos"),

        // Iconos y símbolos
        ChatGroupPhotoPreset("grp_sym_star", "Estrella brillante", "preset://grp_sym_star", "Iconos y símbolos"),
        ChatGroupPhotoPreset("grp_sym_compass", "Brújula guía", "preset://grp_sym_compass", "Iconos y símbolos"),
        ChatGroupPhotoPreset("grp_sym_rainbow", "Arcoíris", "preset://grp_sym_rainbow", "Iconos y símbolos"),
        ChatGroupPhotoPreset("grp_sym_sun", "Sol radiante", "preset://grp_sym_sun", "Iconos y símbolos"),

        // Estilos minimalistas
        ChatGroupPhotoPreset("grp_min_arch", "Arcos serenos", "preset://grp_min_arch", "Estilos minimalistas"),
        ChatGroupPhotoPreset("grp_min_horizon", "Horizonte azul", "preset://grp_min_horizon", "Estilos minimalistas"),
        ChatGroupPhotoPreset("grp_min_drop", "Gota de calma", "preset://grp_min_drop", "Estilos minimalistas"),
        ChatGroupPhotoPreset("grp_min_rings", "Anillos MedFamily", "preset://grp_min_rings", "Estilos minimalistas")
    )

    val builtInChatPhotos: List<ChatMediaItem> = groupPhotoCatalog.map { preset ->
        ChatMediaItem(
            id = preset.id,
            title = preset.title,
            url = preset.url,
            thumbnailUrl = preset.url,
            kind = ChatMessageType.IMAGE,
            source = preset.category
        )
    }

    val builtInStickers: List<ChatMediaItem> = listOf(
        ChatMediaItem("st_logo", "MedFamily", "preset://ic_logo", "preset://ic_logo", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_pastilla", "Pastilla", "preset://med_icon_pastilla", "preset://med_icon_pastilla", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_capsula", "Cápsula", "preset://med_icon_capsula", "preset://med_icon_capsula", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_jarabe", "Jarabe", "preset://med_icon_jarabe", "preset://med_icon_jarabe", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_gotas", "Gotas", "preset://med_icon_gotas", "preset://med_icon_gotas", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_inyeccion", "Inyección", "preset://med_icon_inyeccion", "preset://med_icon_inyeccion", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_crema", "Crema", "preset://med_icon_crema", "preset://med_icon_crema", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_inhalador", "Inhalador", "preset://med_icon_inhalador", "preset://med_icon_inhalador", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_toon_1", "Ánimo", "preset://avatar_toon_3", "preset://avatar_toon_3", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_memo_1", "Saludo", "preset://avatar_memo_2", "preset://avatar_memo_2", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_memo_2", "Sonrisa", "preset://avatar_memo_5", "preset://avatar_memo_5", ChatMessageType.STICKER, "MedFamily"),
        ChatMediaItem("st_bluey_1", "Abrazo", "preset://avatar_bluey_4", "preset://avatar_bluey_4", ChatMessageType.STICKER, "MedFamily")
    )

    private const val SEARCH_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val MAX_SEARCH_CACHE_ENTRIES = 80
    private val mediaSearchCache = ConcurrentHashMap<String, CachedMediaSearchEntry>()
    private val inFlightMediaSearches = ConcurrentHashMap<String, CompletableDeferred<Result<MediaSearchPageResult>>>()
    @Volatile
    private var openMojiCatalogCache: List<OpenMojiCatalogEntry>? = null
    private val openMojiCatalogInFlight = ConcurrentHashMap<String, CompletableDeferred<Result<List<OpenMojiCatalogEntry>>>>()

    fun clearSearchCache() {
        mediaSearchCache.clear()
    }

    suspend fun searchMediaPage(
        category: MediaPickerCategory,
        query: String,
        page: Int = 1,
        forceRefresh: Boolean = false
    ): Result<MediaSearchPageResult> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val trimmedQuery = query.trim()
        val normKey = "${category.name}|${ChatMediaLibraryPolicy.normalizeSearchText(trimmedQuery)}|$safePage"
        val now = System.currentTimeMillis()

        if (!forceRefresh) {
            mediaSearchCache[normKey]?.let { cached ->
                if (now - cached.fetchedAtMillis < SEARCH_CACHE_TTL_MS) {
                    return@withContext Result.success(cached.result.copy(fromCache = true))
                }
            }
        }

        var isOwner = false
        val deferred = inFlightMediaSearches.computeIfAbsent(normKey) {
            isOwner = true
            CompletableDeferred()
        }
        if (!isOwner) {
            return@withContext runCatching { deferred.await() }.getOrElse { Result.failure(it) }
        }

        try {
            val result = executeMediaSearch(category, trimmedQuery, safePage)
            result.onSuccess { pageRes ->
                if (mediaSearchCache.size >= MAX_SEARCH_CACHE_ENTRIES) {
                    val oldestKey = mediaSearchCache.entries.minByOrNull { it.value.fetchedAtMillis }?.key
                    if (oldestKey != null) mediaSearchCache.remove(oldestKey)
                }
                mediaSearchCache[normKey] = CachedMediaSearchEntry(now, pageRes)
            }
            deferred.complete(result)
            result
        } catch (e: Throwable) {
            val fail = Result.failure<MediaSearchPageResult>(e)
            deferred.complete(fail)
            fail
        } finally {
            inFlightMediaSearches.remove(normKey, deferred)
        }
    }

    private suspend fun executeMediaSearch(
        category: MediaPickerCategory,
        query: String,
        page: Int
    ): Result<MediaSearchPageResult> = when (category) {
        MediaPickerCategory.GIFS -> executeGifSearch(query, page)
        MediaPickerCategory.STICKERS -> executeStickerSearch(query, page)
        MediaPickerCategory.IMAGES -> executeImageSearch(query, page)
        MediaPickerCategory.VIDEOS -> executeVideoSearch(query, page)
        MediaPickerCategory.HTTP -> Result.success(
            MediaSearchPageResult(
                items = emptyList(),
                page = 1,
                hasMore = false,
                providerName = "Chat local"
            )
        )
    }

    private fun executeGifSearch(query: String, page: Int): Result<MediaSearchPageResult> {
        val searchTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms(query, "celebration")
        val collected = mutableListOf<ChatMediaItem>()
        var anySuccess = false
        var hasMore = false
        val providers = linkedSetOf<String>()
        var networkErr: MediaSearchException? = null
        var providerErr: MediaSearchException? = null

        fun recordError(err: Throwable) {
            when (err) {
                is MediaSearchException -> if (err.kind == MediaSearchErrorKind.NETWORK_UNAVAILABLE) {
                    if (networkErr == null) networkErr = err
                } else {
                    if (providerErr == null) providerErr = err
                }
            }
        }

        // 1. Openverse GIFs (término original + variantes bilingües/sinónimos)
        for (term in searchTerms.take(3)) {
            searchOpenversePage(
                rawQuery = term,
                kind = ChatMessageType.GIF,
                page = page,
                pageSize = 24,
                extension = "gif",
                category = null,
                requireGifUrl = true
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Openverse"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        // 2. Wikimedia Commons GIFs (respaldo y ampliación de resultados)
        val wmOffset = (page - 1) * 20
        for (term in searchTerms.take(2)) {
            searchWikimediaPage(
                rawQuery = "$term gif",
                requiredMimePrefix = "image/gif",
                kind = ChatMessageType.GIF,
                limit = 20,
                offset = wmOffset
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Wikimedia"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        val deduped = collected.distinctBy { it.url }
        if (deduped.isEmpty() && !anySuccess) {
            return Result.failure(networkErr ?: providerErr ?: MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, "No se pudieron consultar GIFs."))
        }
        return Result.success(
            MediaSearchPageResult(
                items = deduped,
                page = page,
                hasMore = hasMore && deduped.isNotEmpty(),
                providerName = providers.joinToString(" + ").ifBlank { "Openverse / Wikimedia" }
            )
        )
    }

    private suspend fun executeStickerSearch(query: String, page: Int): Result<MediaSearchPageResult> {
        val searchTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms(query, "smile heart family")
        val collected = mutableListOf<ChatMediaItem>()
        var anySuccess = false
        var hasMore = false
        val providers = linkedSetOf<String>()
        var networkErr: MediaSearchException? = null
        var providerErr: MediaSearchException? = null

        fun recordError(err: Throwable) {
            if (err is MediaSearchException) {
                if (err.kind == MediaSearchErrorKind.NETWORK_UNAVAILABLE && networkErr == null) networkErr = err
                else if (err.kind == MediaSearchErrorKind.PROVIDER_ERROR && providerErr == null) providerErr = err
            }
        }

        if (page == 1) {
            val localMatches = if (query.isBlank()) {
                builtInStickers
            } else {
                builtInStickers.filter { item ->
                    ChatMediaLibraryPolicy.matchesLocalSearchQuery(item, query)
                }
            }
            if (localMatches.isNotEmpty()) {
                providers += "MedFamily"
                collected += localMatches
            }
        }

        // 1. OpenMoji catálogo vectorial PNG transparente (soporta búsquedas en ES/EN con paginación limpia)
        searchOpenMojiStickersPage(query, searchTerms, page, pageSize = 14)
            .onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "OpenMoji"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }
            .onFailure(::recordError)

        // 2. Openverse ilustraciones PNG/abiertas
        for ((idx, term) in searchTerms.withIndex()) {
            if (idx > 0 && (page > 1 || collected.size >= 16)) break
            searchOpenversePage(
                rawQuery = term,
                kind = ChatMessageType.STICKER,
                page = page,
                pageSize = 10,
                extension = null,
                category = "illustration",
                requireGifUrl = false
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Openverse"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        val deduped = collected.distinctBy { it.url }
        if (deduped.isEmpty() && !anySuccess) {
            return Result.failure(networkErr ?: providerErr ?: MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, "No se pudieron buscar stickers."))
        }
        return Result.success(
            MediaSearchPageResult(
                items = deduped,
                page = page,
                hasMore = hasMore,
                providerName = providers.joinToString(" + ").ifBlank { "OpenMoji / Openverse" }
            )
        )
    }

    private fun executeImageSearch(query: String, page: Int): Result<MediaSearchPageResult> {
        val searchTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms(query, "family health wellness")
        val collected = mutableListOf<ChatMediaItem>()
        var anySuccess = false
        var hasMore = false
        val providers = linkedSetOf<String>()
        var networkErr: MediaSearchException? = null
        var providerErr: MediaSearchException? = null

        fun recordError(err: Throwable) {
            if (err is MediaSearchException) {
                if (err.kind == MediaSearchErrorKind.NETWORK_UNAVAILABLE && networkErr == null) networkErr = err
                else if (err.kind == MediaSearchErrorKind.PROVIDER_ERROR && providerErr == null) providerErr = err
            }
        }

        if (page == 1) {
            val localMatches = if (query.isBlank()) {
                builtInChatPhotos
            } else {
                builtInChatPhotos.filter { ChatMediaLibraryPolicy.matchesLocalSearchQuery(it, query) }
            }
            if (localMatches.isNotEmpty()) {
                providers += "MedFamily"
                collected += localMatches
            }
        }

        for (term in searchTerms.take(3)) {
            searchOpenversePage(
                rawQuery = term,
                kind = ChatMessageType.IMAGE,
                page = page,
                pageSize = 30,
                extension = null,
                category = null,
                requireGifUrl = false
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Openverse"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        val wmOffset = (page - 1) * 25
        for (wmTerm in searchTerms.take(2)) {
            searchWikimediaPage(
                rawQuery = wmTerm,
                requiredMimePrefix = "image/",
                kind = ChatMessageType.IMAGE,
                limit = 25,
                offset = wmOffset
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Wikimedia"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        val deduped = collected.distinctBy { it.url }
        if (deduped.isEmpty() && !anySuccess) {
            return Result.failure(networkErr ?: providerErr ?: MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, "No se pudieron buscar imágenes."))
        }
        return Result.success(
            MediaSearchPageResult(
                items = deduped,
                page = page,
                hasMore = hasMore,
                providerName = providers.joinToString(" + ").ifBlank { "Openverse / Wikimedia" }
            )
        )
    }

    private suspend fun executeVideoSearch(query: String, page: Int): Result<MediaSearchPageResult> {
        val collected = mutableListOf<ChatMediaItem>()
        var anySuccess = false
        var hasMore = false
        val providers = linkedSetOf<String>()
        var networkErr: MediaSearchException? = null
        var providerErr: MediaSearchException? = null

        fun recordError(err: Throwable) {
            if (err is MediaSearchException) {
                if (err.kind == MediaSearchErrorKind.NETWORK_UNAVAILABLE && networkErr == null) networkErr = err
                else if (err.kind == MediaSearchErrorKind.PROVIDER_ERROR && providerErr == null) providerErr = err
            }
        }

        if (page == 1 && query.startsWith("https://", ignoreCase = true)) {
            val parsedVideo = ChatVideoLinkParser.parseVideoUrl(query)
            if (parsedVideo != null) {
                val resolved = resolveOnlineVideoMetadata(parsedVideo)
                anySuccess = true
                providers += resolved.platform.displayName
                collected += ChatMediaItem(
                    id = "vid_direct_${resolved.canonicalUrl.hashCode()}",
                    title = resolved.title.ifBlank { "Video en ${resolved.platform.displayName}" },
                    url = resolved.canonicalUrl.ifBlank { resolved.originalUrl },
                    thumbnailUrl = resolved.thumbnailUrl,
                    kind = ChatMessageType.VIDEO,
                    source = resolved.platform.displayName,
                    metadata = resolved.formatLabel
                )
            } else if (ChatUrlValidator.validateAttachmentUrl(query, isFile = true).isSuccess &&
                inferAttachmentType(query, query) == ChatMessageType.VIDEO
            ) {
                anySuccess = true
                providers += "HTTPS"
                collected += ChatMediaItem(
                    id = "vid_url_${query.hashCode()}",
                    title = query.substringAfterLast('/').substringBefore('?').ifBlank { "Video HTTPS" },
                    url = query,
                    thumbnailUrl = "",
                    kind = ChatMessageType.VIDEO,
                    source = "Video HTTPS"
                )
            }
        }

        val searchTerms = if (query.isBlank() || query.startsWith("https://", ignoreCase = true)) {
            listOf("ejercicios salud bienestar", "health wellness family")
        } else {
            ChatMediaLibraryPolicy.buildBilingualSearchTerms(query, "health wellness")
        }

        // 1. Dailymotion API pública (soporta español/inglés, thumbnails reales y reproducción embebida interna)
        for ((idx, term) in searchTerms.withIndex()) {
            if (idx > 0 && (page > 1 || collected.size >= 6)) break
            searchDailymotionPage(term, page = page, limit = 12)
                .onSuccess { res ->
                    anySuccess = true
                    if (res.items.isNotEmpty()) providers += "Dailymotion"
                    collected += res.items
                    hasMore = hasMore || res.hasMore
                }
                .onFailure(::recordError)
        }

        // 2. Wikimedia Commons videos directos (MP4/WebM/OGV reproducibles con Media3 ExoPlayer)
        if (collected.size < 8 || query.isNotBlank()) {
            val wmOffset = (page - 1) * 10
            searchWikimediaPage(
                rawQuery = searchTerms.first(),
                requiredMimePrefix = "video/",
                kind = ChatMessageType.VIDEO,
                limit = 10,
                offset = wmOffset
            ).onSuccess { res ->
                anySuccess = true
                if (res.items.isNotEmpty()) providers += "Wikimedia"
                collected += res.items
                hasMore = hasMore || res.hasMore
            }.onFailure(::recordError)
        }

        val deduped = collected.distinctBy { item ->
            ChatVideoLinkParser.parseVideoUrl(item.url)?.canonicalUrl?.ifBlank { item.url } ?: item.url
        }
        if (deduped.isEmpty() && !anySuccess) {
            return Result.failure(networkErr ?: providerErr ?: MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, "No se pudieron buscar videos."))
        }
        return Result.success(
            MediaSearchPageResult(
                items = deduped,
                page = page,
                hasMore = hasMore,
                providerName = providers.joinToString(" + ").ifBlank { "Dailymotion / Wikimedia" }
            )
        )
    }

    suspend fun searchGifs(query: String): Result<List<ChatMediaItem>> =
        searchMediaPage(MediaPickerCategory.GIFS, query, page = 1).map { it.items }

    suspend fun searchStickers(query: String): Result<List<ChatMediaItem>> =
        searchMediaPage(MediaPickerCategory.STICKERS, query, page = 1).map { it.items }

    suspend fun searchImages(query: String): Result<List<ChatMediaItem>> =
        searchMediaPage(MediaPickerCategory.IMAGES, query, page = 1).map { it.items }

    suspend fun searchVideos(query: String): Result<List<ChatMediaItem>> =
        searchMediaPage(MediaPickerCategory.VIDEOS, query, page = 1).map { it.items }

    fun openWebUrl(context: Context, rawUrl: String): Result<Unit> = runCatching {
        val cleanUrl = rawUrl.trim()
        if (!ChatOnlineLinkParser.isSafeWebUrl(cleanUrl)) {
            throw IllegalArgumentException("El enlace no es seguro o no tiene formato HTTPS válido.")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAttachmentFile(context: Context, url: String, title: String): Result<Unit> = runCatching {
        val cleanUrl = url.trim()
        if (cleanUrl.startsWith("https://", ignoreCase = true) &&
            ChatOnlineLinkParser.isSafeWebUrl(cleanUrl)
        ) {
            return openWebUrl(context, cleanUrl)
        }
        ChatUrlValidator.validateAttachmentUrl(cleanUrl, isFile = true, allowLegacyDataUri = true).getOrThrow()
        if (cleanUrl.startsWith("data:", ignoreCase = true)) {
            val header = cleanUrl.substringAfter("data:").substringBefore(";base64,", "")
            val mime = header.ifBlank { "application/octet-stream" }
            val b64 = cleanUrl.substringAfter("base64,", "")
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val ext = extensionForMime(mime)
            val baseName = title.ifBlank { "archivo_medfamily" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(48)
                .ifBlank { "archivo" }
            val finalName = if (baseName.contains('.')) baseName else "$baseName.$ext"
            val dir = File(context.cacheDir, "chat_attachments").apply { mkdirs() }
            val outFile = File(dir, "${System.currentTimeMillis()}_$finalName")
            outFile.writeBytes(bytes)
            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Abrir archivo"))
        } else {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    private fun resolveSupportedFileMime(mimeFromResolver: String, fileName: String): String? {
        val lowerName = fileName.lowercase()
        val allowed = setOf(
            "application/pdf",
            "text/plain",
            "text/csv",
            "application/json",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "image/jpeg",
            "image/png",
            "image/webp",
            "video/mp4",
            "video/webm",
            "video/quicktime",
            "video/3gpp",
            "audio/mpeg",
            "audio/mp4",
            "audio/wav",
            "audio/ogg",
            "audio/aac"
        )
        if (mimeFromResolver in allowed) return mimeFromResolver
        return when {
            lowerName.endsWith(".pdf") -> "application/pdf"
            lowerName.endsWith(".txt") -> "text/plain"
            lowerName.endsWith(".csv") -> "text/csv"
            lowerName.endsWith(".json") -> "application/json"
            lowerName.endsWith(".doc") -> "application/msword"
            lowerName.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            lowerName.endsWith(".xls") -> "application/vnd.ms-excel"
            lowerName.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".webp") -> "image/webp"
            lowerName.endsWith(".mp4") -> "video/mp4"
            lowerName.endsWith(".webm") -> "video/webm"
            lowerName.endsWith(".mov") -> "video/quicktime"
            lowerName.endsWith(".3gp") -> "video/3gpp"
            lowerName.endsWith(".mp3") -> "audio/mpeg"
            lowerName.endsWith(".m4a") -> "audio/mp4"
            lowerName.endsWith(".wav") -> "audio/wav"
            lowerName.endsWith(".ogg") -> "audio/ogg"
            lowerName.endsWith(".aac") -> "audio/aac"
            else -> null
        }
    }

    fun inferAttachmentType(mimeOrUrl: String, fileName: String = ""): ChatMessageType {
        val m = mimeOrUrl.lowercase()
        val f = fileName.lowercase()
        return when {
            m.contains("video/") ||
                m.contains("mpegurl") ||
                m.contains("dash+xml") ||
                listOf(".mp4", ".webm", ".mov", ".m4v", ".mkv", ".3gp", ".ogv", ".m3u8", ".mpd").any {
                    f.endsWith(it) || m.substringBefore('?').endsWith(it)
                } -> ChatMessageType.VIDEO
            m.contains("audio/") || f.endsWith(".mp3") || f.endsWith(".m4a") || f.endsWith(".wav") || f.endsWith(".ogg") || f.endsWith(".aac") -> ChatMessageType.AUDIO
            m.contains("image/") -> ChatMessageType.IMAGE
            else -> ChatMessageType.FILE
        }
    }

    private fun extensionForMime(mime: String): String = when (mime.lowercase()) {
        "application/pdf" -> "pdf"
        "text/plain" -> "txt"
        "text/csv" -> "csv"
        "application/json" -> "json"
        "application/msword" -> "doc"
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
        "application/vnd.ms-excel" -> "xls"
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/quicktime" -> "mov"
        "video/3gpp" -> "3gp"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        "audio/wav" -> "wav"
        "audio/ogg" -> "ogg"
        "audio/aac" -> "aac"
        else -> "bin"
    }

    private fun searchWikimediaPage(
        rawQuery: String,
        requiredMimePrefix: String,
        kind: ChatMessageType,
        limit: Int,
        offset: Int = 0
    ): Result<MediaSearchPageResult> {
        val encoded = URLEncoder.encode(rawQuery, "UTF-8")
        val endpoint = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6" +
            "&gsrsearch=$encoded&gsrlimit=$limit&gsroffset=$offset&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=320&format=json&origin=*"
        val body = httpGetJsonResult(endpoint).getOrElse { return Result.failure(it) }
        val apiError = body.optJSONObject("error")
        if (apiError != null) {
            return Result.failure(
                MediaSearchException(
                    MediaSearchErrorKind.PROVIDER_ERROR,
                    "Wikimedia respondió con error temporal: ${apiError.optString("code", "api_error")}",
                    503
                )
            )
        }
        val pages = body.optJSONObject("query")?.optJSONObject("pages")
            ?: return Result.success(MediaSearchPageResult(emptyList(), (offset / limit.coerceAtLeast(1)) + 1, false, "Wikimedia"))
        val items = mutableListOf<ChatMediaItem>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val page = pages.optJSONObject(key) ?: continue
            val title = page.optString("title").removePrefix("File:").substringBeforeLast('.')
            val infoArr = page.optJSONArray("imageinfo") ?: continue
            val info = infoArr.optJSONObject(0) ?: continue
            val mime = info.optString("mime").lowercase()
            val sizeBytes = info.optLong("size", 0L)
            val url = info.optString("url")
            val urlLower = url.lowercase()
            val matchesKind = when (kind) {
                ChatMessageType.GIF -> mime == "image/gif" || urlLower.endsWith(".gif")
                ChatMessageType.VIDEO -> mime.startsWith("video/") ||
                    listOf(".webm", ".mp4", ".ogv", ".mov").any { urlLower.substringBefore('?').endsWith(it) }
                else -> mime.startsWith(requiredMimePrefix)
            }
            if (!matchesKind) continue
            val maxBytes = if (kind == ChatMessageType.VIDEO) 25_000_000L else 8_000_000L
            if (sizeBytes > maxBytes) continue
            val thumb = info.optString("thumburl").ifBlank { if (kind == ChatMessageType.VIDEO) "" else url }
            val urlValid = if (kind == ChatMessageType.VIDEO) {
                ChatUrlValidator.validateAttachmentUrl(url, isFile = true).isSuccess
            } else {
                ChatUrlValidator.validateMediaUrl(url, allowGif = true).isSuccess
            }
            if (!urlValid) continue
            items += ChatMediaItem(
                id = "wm_$key",
                title = title.take(56),
                url = url,
                thumbnailUrl = thumb,
                kind = kind,
                source = "Wikimedia Commons",
                metadata = title
            )
        }
        val hasMore = body.optJSONObject("continue")?.has("gsroffset") == true
        return Result.success(
            MediaSearchPageResult(
                items = items,
                page = (offset / limit.coerceAtLeast(1)) + 1,
                hasMore = hasMore,
                providerName = "Wikimedia"
            )
        )
    }

    private fun searchOpenversePage(
        rawQuery: String,
        kind: ChatMessageType,
        page: Int,
        pageSize: Int,
        extension: String?,
        category: String?,
        requireGifUrl: Boolean
    ): Result<MediaSearchPageResult> {
        val encoded = URLEncoder.encode(rawQuery, "UTF-8")
        val extParam = extension?.takeIf { it.isNotBlank() }?.let { "&extension=$it" }.orEmpty()
        val catParam = category?.takeIf { it.isNotBlank() }?.let { "&category=$it" }.orEmpty()
        val endpoint = "https://api.openverse.org/v1/images/?q=$encoded&page=$page&page_size=$pageSize&mature=false$extParam$catParam"
        val body = httpGetJsonResult(endpoint).getOrElse { return Result.failure(it) }
        val results = body.optJSONArray("results")
            ?: return Result.success(MediaSearchPageResult(emptyList(), page, false, "Openverse"))
        val items = mutableListOf<ChatMediaItem>()
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("url")
            val thumbUrl = obj.optString("thumbnail").ifBlank { rawUrl }
            val rawLower = rawUrl.lowercase().substringBefore('?')
            val fileType = obj.optString("filetype", "").lowercase()
            if (requireGifUrl && !rawLower.endsWith(".gif") && fileType != "gif") continue

            val selectedUrl = when {
                requireGifUrl -> rawUrl.takeIf {
                    (rawLower.endsWith(".gif") || fileType == "gif") &&
                        ChatUrlValidator.validateMediaUrl(it, allowGif = true).isSuccess
                }
                ChatUrlValidator.validateMediaUrl(rawUrl, allowGif = true).isSuccess -> rawUrl
                ChatUrlValidator.validateMediaUrl(thumbUrl, allowGif = false).isSuccess -> thumbUrl
                else -> null
            } ?: continue

            val selectedThumb = if (ChatUrlValidator.validateMediaUrl(thumbUrl, allowGif = true).isSuccess) thumbUrl else selectedUrl
            val title = obj.optString("title").ifBlank { kind.name }.take(56)
            items += ChatMediaItem(
                id = "ov_${obj.optString("id", "${page}_$i")}",
                title = title,
                url = selectedUrl,
                thumbnailUrl = selectedThumb,
                kind = kind,
                source = "Openverse",
                metadata = "${obj.optString("creator")} $title".trim()
            )
        }
        val pageCount = body.optInt("page_count", page)
        return Result.success(
            MediaSearchPageResult(
                items = items,
                page = page,
                hasMore = page < pageCount,
                providerName = "Openverse"
            )
        )
    }

    private fun searchDailymotionPage(
        rawQuery: String,
        page: Int,
        limit: Int = 12
    ): Result<MediaSearchPageResult> {
        val encoded = URLEncoder.encode(rawQuery, "UTF-8")
        val endpoint = "https://api.dailymotion.com/videos?search=$encoded&fields=id,title,thumbnail_360_url,url,duration&limit=$limit&page=$page&family_filter=1"
        val body = httpGetJsonResult(endpoint).getOrElse { return Result.failure(it) }
        val apiError = body.optJSONObject("error")
        if (apiError != null) {
            return Result.failure(
                MediaSearchException(
                    MediaSearchErrorKind.PROVIDER_ERROR,
                    "Dailymotion respondió con error: ${apiError.optString("message", "error")}",
                    apiError.optInt("code", 502)
                )
            )
        }
        val list = body.optJSONArray("list")
            ?: return Result.success(MediaSearchPageResult(emptyList(), page, false, "Dailymotion"))
        val items = mutableListOf<ChatMediaItem>()
        val idRegex = Regex("^[A-Za-z0-9]+$")
        for (i in 0 until list.length()) {
            val obj = list.optJSONObject(i) ?: continue
            val vidId = obj.optString("id", "").trim()
            if (!idRegex.matches(vidId)) continue
            val canonicalUrl = "https://www.dailymotion.com/video/$vidId"
            val title = obj.optString("title", "Video de Dailymotion").trim().take(72)
            val thumb = obj.optString("thumbnail_360_url", "").trim()
            val durationSec = obj.optInt("duration", 0)
            val durationLabel = if (durationSec > 0) {
                val mins = durationSec / 60
                val secs = durationSec % 60
                " · %d:%02d".format(mins, secs)
            } else {
                ""
            }
            items += ChatMediaItem(
                id = "dm_$vidId",
                title = title,
                url = canonicalUrl,
                thumbnailUrl = if (ChatOnlineLinkParser.isSafeWebUrl(thumb)) thumb else "",
                kind = ChatMessageType.VIDEO,
                source = "Dailymotion$durationLabel",
                metadata = title
            )
        }
        val hasMore = body.optBoolean("has_more", false)
        return Result.success(
            MediaSearchPageResult(
                items = items,
                page = page,
                hasMore = hasMore,
                providerName = "Dailymotion"
            )
        )
    }

    private suspend fun searchOpenMojiStickersPage(
        rawQuery: String,
        searchTerms: List<String>,
        page: Int,
        pageSize: Int = 14
    ): Result<MediaSearchPageResult> {
        val catalog = loadOpenMojiCatalog().getOrElse { return Result.failure(it) }
        val normalizedTerms = if (rawQuery.isBlank()) {
            emptyList()
        } else {
            searchTerms.flatMap { term ->
                val n = ChatMediaLibraryPolicy.normalizeSearchText(term)
                listOf(n) + n.split(Regex("\\s+")).filter { it.length >= 3 }
            }.distinct()
        }
        val matching = if (rawQuery.isBlank()) {
            val preferredGroups = setOf("smileys-emotion", "people-body", "animals-nature", "objects", "activities")
            catalog.filter { it.group in preferredGroups }
        } else {
            val exactPhraseMatches = catalog.filter { entry ->
                searchTerms.any { t -> entry.searchHaystack.contains(ChatMediaLibraryPolicy.normalizeSearchText(t)) }
            }
            val tokenMatches = if (exactPhraseMatches.isNotEmpty()) {
                exactPhraseMatches
            } else {
                catalog.filter { entry ->
                    normalizedTerms.any { tok -> entry.searchHaystack.contains(tok) }
                }
            }
            tokenMatches
        }
        val start = (page - 1) * pageSize
        if (start >= matching.size) {
            return Result.success(MediaSearchPageResult(emptyList(), page, false, "OpenMoji"))
        }
        val slice = matching.subList(start, (start + pageSize).coerceAtMost(matching.size))
        val items = slice.map { entry ->
            val fullUrl = "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@15.1.0/color/618x618/${entry.hexcode}.png"
            val thumbUrl = "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@15.1.0/color/72x72/${entry.hexcode}.png"
            ChatMediaItem(
                id = "om_${entry.hexcode}",
                title = entry.annotation.replaceFirstChar { it.uppercase() }.take(48),
                url = fullUrl,
                thumbnailUrl = thumbUrl,
                kind = ChatMessageType.STICKER,
                source = "OpenMoji",
                metadata = "${entry.annotation} ${entry.tags}"
            )
        }
        return Result.success(
            MediaSearchPageResult(
                items = items,
                page = page,
                hasMore = start + pageSize < matching.size,
                providerName = "OpenMoji"
            )
        )
    }

    private suspend fun loadOpenMojiCatalog(): Result<List<OpenMojiCatalogEntry>> {
        openMojiCatalogCache?.let { return Result.success(it) }
        val key = "openmoji_index_15_1_0"
        var isOwner = false
        val deferred = openMojiCatalogInFlight.computeIfAbsent(key) {
            isOwner = true
            CompletableDeferred()
        }
        if (!isOwner) {
            return runCatching { deferred.await() }.getOrElse { Result.failure(it) }
        }
        return try {
            val endpoint = "https://cdn.jsdelivr.net/npm/openmoji@15.1.0/data/openmoji.json"
            val outcome = httpGetTextOutcome(endpoint, timeoutMs = 12_000)
            val res = when (outcome) {
                is HttpFetchOutcome.Success -> {
                    val arr = JSONArray(outcome.body)
                    val list = ArrayList<OpenMojiCatalogEntry>(3000)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.optString("skintone", "").isNotBlank()) continue
                        val hex = obj.optString("hexcode", "").trim()
                        if (hex.isBlank()) continue
                        val group = obj.optString("group", "")
                        if (group == "component" || group == "flags") continue
                        list += OpenMojiCatalogEntry(
                            hexcode = hex,
                            annotation = obj.optString("annotation", ""),
                            tags = obj.optString("tags", ""),
                            group = group,
                            subgroups = obj.optString("subgroups", "")
                        )
                    }
                    openMojiCatalogCache = list
                    Result.success(list)
                }
                is HttpFetchOutcome.NetworkError -> Result.failure(
                    MediaSearchException(MediaSearchErrorKind.NETWORK_UNAVAILABLE, "Sin conexión para cargar el catálogo de stickers: ${outcome.detail}")
                )
                is HttpFetchOutcome.HttpError -> Result.failure(
                    MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, "Error en CDN de stickers (HTTP ${outcome.code}).", outcome.code)
                )
            }
            deferred.complete(res)
            res
        } catch (e: Exception) {
            val fail = Result.failure<List<OpenMojiCatalogEntry>>(
                MediaSearchException(MediaSearchErrorKind.PROVIDER_ERROR, e.message ?: "Error al procesar catálogo de stickers")
            )
            deferred.complete(fail)
            fail
        } finally {
            openMojiCatalogInFlight.remove(key, deferred)
        }
    }

    private fun httpGetTextOutcome(endpoint: String, timeoutMs: Int = 9000): HttpFetchOutcome {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "MedFamilyApp/1.1 (Android; Contact: innovatech.1801@gmail.com)")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                runCatching { Log.w("ChatMediaService", "HTTP $code for $endpoint") }
                return HttpFetchOutcome.HttpError(code, "HTTP $code")
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            HttpFetchOutcome.Success(text)
        } catch (e: UnknownHostException) {
            runCatching { Log.w("ChatMediaService", "Offline/DNS for $endpoint: ${e.message}") }
            HttpFetchOutcome.NetworkError("Sin conexión a internet o DNS no disponible.")
        } catch (e: SocketTimeoutException) {
            runCatching { Log.w("ChatMediaService", "Timeout for $endpoint: ${e.message}") }
            HttpFetchOutcome.NetworkError("Tiempo de espera agotado al conectar con el proveedor.")
        } catch (e: IOException) {
            runCatching { Log.w("ChatMediaService", "IO error for $endpoint: ${e.message}") }
            HttpFetchOutcome.NetworkError(e.message ?: "Error de conexión de red.")
        } catch (e: Exception) {
            runCatching { Log.w("ChatMediaService", "Request failed for $endpoint: ${e.message}") }
            HttpFetchOutcome.HttpError(500, e.message ?: "Error inesperado del proveedor")
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpGetJsonResult(endpoint: String): Result<JSONObject> {
        return when (val out = httpGetTextOutcome(endpoint)) {
            is HttpFetchOutcome.Success -> runCatching { JSONObject(out.body) }
                .fold(
                    onSuccess = { Result.success(it) },
                    onFailure = {
                        Result.failure(
                            MediaSearchException(
                                MediaSearchErrorKind.PROVIDER_ERROR,
                                "Respuesta inválida del proveedor multimedia.",
                                502
                            )
                        )
                    }
                )
            is HttpFetchOutcome.NetworkError -> Result.failure(
                MediaSearchException(MediaSearchErrorKind.NETWORK_UNAVAILABLE, out.detail)
            )
            is HttpFetchOutcome.HttpError -> Result.failure(
                MediaSearchException(
                    MediaSearchErrorKind.PROVIDER_ERROR,
                    "Proveedor no disponible temporalmente (HTTP ${out.code}).",
                    out.code
                )
            )
        }
    }

    private fun httpGetJson(endpoint: String): JSONObject? =
        httpGetJsonResult(endpoint).getOrNull()

    fun categorizeConversationContent(
        messages: List<ChatMessage>,
        hiddenMessageIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): ChatMediaCategorized {
        val photos = mutableListOf<ChatGalleryEntry>()
        val videos = mutableListOf<ChatGalleryEntry>()
        val documents = mutableListOf<ChatGalleryEntry>()
        val audios = mutableListOf<ChatGalleryEntry>()
        val links = mutableListOf<ChatGalleryEntry>()

        val sorted = messages
            .filter { !it.deletedForAll && it.messageId !in hiddenMessageIds && !ChatPolicies.isMessageExpired(it, nowMillis) }
            .sortedByDescending { it.createdAt }

        for (msg in sorted) {
            val sender = msg.senderName.ifBlank { "Integrante" }
            when (msg.type) {
                ChatMessageType.IMAGE.name -> {
                    photos += ChatGalleryEntry(
                        id = "photo_${msg.messageId}",
                        messageId = msg.messageId,
                        category = ChatMediaCategory.PHOTOS,
                        messageType = ChatMessageType.IMAGE,
                        title = msg.mediaTitle.ifBlank { "Foto compartida" },
                        url = msg.mediaUrl,
                        senderId = msg.senderId,
                        senderName = sender,
                        createdAt = msg.createdAt,
                        description = msg.text,
                        isAvailable = msg.mediaUrl.isNotBlank()
                    )
                }
                ChatMessageType.VIDEO.name -> {
                    videos += ChatGalleryEntry(
                        id = "video_${msg.messageId}",
                        messageId = msg.messageId,
                        category = ChatMediaCategory.VIDEOS,
                        messageType = ChatMessageType.VIDEO,
                        title = msg.mediaTitle.ifBlank { "Video compartido" },
                        url = msg.mediaUrl,
                        senderId = msg.senderId,
                        senderName = sender,
                        createdAt = msg.createdAt,
                        description = msg.text,
                        isAvailable = msg.mediaUrl.isNotBlank()
                    )
                }
                ChatMessageType.AUDIO.name -> {
                    audios += ChatGalleryEntry(
                        id = "audio_${msg.messageId}",
                        messageId = msg.messageId,
                        category = ChatMediaCategory.AUDIOS,
                        messageType = ChatMessageType.AUDIO,
                        title = msg.mediaTitle.ifBlank { "Nota de audio" },
                        url = msg.mediaUrl,
                        senderId = msg.senderId,
                        senderName = sender,
                        createdAt = msg.createdAt,
                        description = msg.text,
                        isAvailable = msg.mediaUrl.isNotBlank()
                    )
                }
                ChatMessageType.FILE.name -> {
                    val inferred = inferAttachmentType(msg.mediaUrl, msg.mediaTitle)
                    val targetCategory = when (inferred) {
                        ChatMessageType.IMAGE -> ChatMediaCategory.PHOTOS
                        ChatMessageType.VIDEO -> ChatMediaCategory.VIDEOS
                        ChatMessageType.AUDIO -> ChatMediaCategory.AUDIOS
                        else -> ChatMediaCategory.DOCUMENTS
                    }
                    val entry = ChatGalleryEntry(
                        id = "file_${msg.messageId}",
                        messageId = msg.messageId,
                        category = targetCategory,
                        messageType = inferred,
                        title = msg.mediaTitle.ifBlank { "Documento adjunto" },
                        url = msg.mediaUrl,
                        senderId = msg.senderId,
                        senderName = sender,
                        createdAt = msg.createdAt,
                        description = msg.text,
                        isAvailable = msg.mediaUrl.isNotBlank()
                    )
                    when (targetCategory) {
                        ChatMediaCategory.PHOTOS -> photos += entry
                        ChatMediaCategory.VIDEOS -> videos += entry
                        ChatMediaCategory.AUDIOS -> audios += entry
                        else -> documents += entry
                    }
                }
                ChatMessageType.TEXT.name -> {
                    val embeddedVideo = msg.linkPreviewUrl.takeIf { it.isNotBlank() }
                        ?.let { ChatVideoLinkParser.parseVideoUrl(it) }
                        ?: ChatVideoLinkParser.detectFirstVideoInText(msg.text)
                    if (embeddedVideo != null) {
                        val canonical = embeddedVideo.canonicalUrl.ifBlank { embeddedVideo.originalUrl }
                        if (canonical.isNotBlank()) {
                            videos += ChatGalleryEntry(
                                id = "txtvid_${msg.messageId}",
                                messageId = msg.messageId,
                                category = ChatMediaCategory.VIDEOS,
                                messageType = ChatMessageType.VIDEO,
                                title = msg.linkPreviewTitle.ifBlank { embeddedVideo.title },
                                url = canonical,
                                senderId = msg.senderId,
                                senderName = sender,
                                createdAt = msg.createdAt,
                                description = msg.text,
                                isAvailable = true
                            )
                        }
                    }
                }
            }

            // Collect HTTPS/HTTP links shared inside text or mediaUrl (excluding data: & preset://)
            val urlsInText = ChatPolicies.extractUrlsFromText(msg.text)
            val externalMediaUrl = msg.mediaUrl.takeIf {
                it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
            }
            val combinedUrls = (urlsInText + listOfNotNull(externalMediaUrl)).distinct()
            combinedUrls.forEachIndexed { idx, linkUrl ->
                val hostLabel = runCatching { URI(linkUrl).host.orEmpty() }.getOrDefault("").ifBlank { linkUrl }
                links += ChatGalleryEntry(
                    id = "link_${msg.messageId}_$idx",
                    messageId = msg.messageId,
                    category = ChatMediaCategory.LINKS,
                    messageType = ChatMessageType.TEXT,
                    title = hostLabel,
                    url = linkUrl,
                    senderId = msg.senderId,
                    senderName = sender,
                    createdAt = msg.createdAt,
                    description = msg.text.ifBlank { msg.mediaTitle },
                    isAvailable = true
                )
            }
        }

        val dedupVideos = videos.distinctBy { entry ->
            ChatVideoLinkParser.parseVideoUrl(entry.url)?.canonicalUrl?.ifBlank { entry.url } ?: entry.url
        }

        return ChatMediaCategorized(
            photos = photos,
            videos = dedupVideos,
            documents = documents,
            audios = audios,
            links = links
        )
    }

    suspend fun downloadAttachmentToDownloads(
        context: Context,
        rawUrl: String,
        title: String,
        type: ChatMessageType
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = rawUrl.trim()
            if (clean.isBlank()) throw IllegalArgumentException("El archivo ya no está disponible.")
            val (mime, ext, bytes) = resolveBytesForAttachment(context, clean, title, type)
            val baseName = title.ifBlank { "medfamily_${System.currentTimeMillis()}" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(48)
                .ifBlank { "archivo" }
            val fileName = if (baseName.contains('.')) baseName else "$baseName.$ext"
            ReportExporter.saveToDownloads(context, fileName, mime) { out ->
                out.write(bytes)
            }
        }
    }

    suspend fun shareAttachment(
        context: Context,
        rawUrl: String,
        title: String,
        type: ChatMessageType
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = rawUrl.trim()
            if (clean.isBlank()) throw IllegalArgumentException("El archivo ya no está disponible.")
            if (clean.startsWith("https://", ignoreCase = true)) {
                val (mime, ext, bytes) = runCatching { resolveBytesForAttachment(context, clean, title, type) }.getOrElse {
                    // Fallback: share link directly if binary download fails
                    withContext(Dispatchers.Main) {
                        val textIntent = Intent(Intent.ACTION_SEND).apply {
                            this.type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, clean)
                            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Compartido en MedFamily" })
                        }
                        context.startActivity(Intent.createChooser(textIntent, "Compartir enlace").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                    return@runCatching
                }
                shareTempBytesFile(context, bytes, mime, ext, title)
            } else {
                val (mime, ext, bytes) = resolveBytesForAttachment(context, clean, title, type)
                shareTempBytesFile(context, bytes, mime, ext, title)
            }
        }
    }

    private suspend fun shareTempBytesFile(
        context: Context,
        bytes: ByteArray,
        mime: String,
        ext: String,
        title: String
    ) {
        val baseName = title.ifBlank { "medfamily_chat" }.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "archivo" }
        val finalName = if (baseName.contains('.')) baseName else "$baseName.$ext"
        val dir = File(context.cacheDir, "chat_attachments").apply { mkdirs() }
        val outFile = File(dir, "${System.currentTimeMillis()}_$finalName")
        outFile.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        withContext(Dispatchers.Main) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                this.type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartir archivo").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    private fun resolveBytesForAttachment(
        context: Context,
        cleanUrl: String,
        title: String,
        type: ChatMessageType
    ): Triple<String, String, ByteArray> {
        return when {
            cleanUrl.startsWith("data:", ignoreCase = true) -> {
                val mime = cleanUrl.substringAfter("data:").substringBefore(";base64,", "").ifBlank { "application/octet-stream" }
                val b64 = cleanUrl.substringAfter("base64,", "")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                if (bytes.isEmpty()) throw IllegalStateException("Contenido vacío.")
                Triple(mime, extensionForMime(mime), bytes)
            }
            cleanUrl.startsWith("preset://", ignoreCase = true) -> {
                val resName = cleanUrl.removePrefix("preset://").trim()
                val resId = context.resources.getIdentifier(resName, "drawable", context.packageName)
                if (resId == 0) throw IllegalStateException("Recurso no disponible.")
                val bmp = BitmapFactory.decodeResource(context.resources, resId)
                    ?: throw IllegalStateException("No se pudo leer la imagen.")
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                Triple("image/png", "png", baos.toByteArray())
            }
            cleanUrl.startsWith("https://", ignoreCase = true) -> {
                val uri = runCatching { URI(cleanUrl) }.getOrNull()
                    ?: throw IllegalArgumentException("URL inválida.")
                if (!uri.scheme.equals("https", ignoreCase = true)) {
                    throw IllegalArgumentException("Solo HTTPS permitido.")
                }
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 10000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "MedFamilyApp/1.1")
                    }
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException("Archivo no disponible en servidor (HTTP ${conn.responseCode}).")
                    }
                    val mime = conn.contentType?.substringBefore(';')?.trim()?.lowercase()
                        ?.takeIf { it.isNotBlank() }
                        ?: when (type) {
                            ChatMessageType.IMAGE -> "image/jpeg"
                            ChatMessageType.VIDEO -> "video/mp4"
                            ChatMessageType.AUDIO -> "audio/mpeg"
                            else -> resolveSupportedFileMime("", title) ?: "application/octet-stream"
                        }
                    val bytes = conn.inputStream.use { it.readBytes() }
                    if (bytes.isEmpty()) throw IllegalStateException("Archivo vacío.")
                    Triple(mime, extensionForMime(mime), bytes)
                } finally {
                    conn?.disconnect()
                }
            }
            else -> throw IllegalArgumentException("Tipo de origen no descargable.")
        }
    }

    private const val VIDEO_META_CACHE_MAX = 200
    private const val VIDEO_META_TTL_MS = 60 * 60_000L
    private val videoMetadataCache = ConcurrentHashMap<String, Pair<Long, OnlineVideoPreview>>()
    private val inFlightVideoLookups = ConcurrentHashMap<String, CompletableDeferred<OnlineVideoPreview>>()

    fun getCachedOnlineVideoMetadata(rawUrl: String): OnlineVideoPreview? {
        val key = rawUrl.trim()
        if (key.isBlank()) return null
        val hit = videoMetadataCache[key] ?: return null
        if (System.currentTimeMillis() - hit.first > VIDEO_META_TTL_MS) {
            videoMetadataCache.remove(key, hit)
            return null
        }
        return hit.second
    }

    /**
     * Obtiene título y miniatura mediante oEmbed (YouTube, Vimeo, Dailymotion, TikTok) con caché en memoria
     * y deduplicación de solicitudes concurrentes sin descargar flujos multimedia protegidos.
     */
    suspend fun resolveOnlineVideoMetadata(preview: OnlineVideoPreview): OnlineVideoPreview = withContext(Dispatchers.IO) {
        val key = preview.canonicalUrl.ifBlank { preview.originalUrl }.trim()
        if (key.isBlank()) return@withContext preview

        getCachedOnlineVideoMetadata(key)?.let { cached ->
            return@withContext cached.copy(
                sourceMessageId = preview.sourceMessageId.ifBlank { cached.sourceMessageId },
                formatLabel = preview.formatLabel.ifBlank { cached.formatLabel }
            )
        }

        val oembedUrl = when (preview.platform) {
            OnlineVideoPlatform.YOUTUBE -> "https://www.youtube.com/oembed?url=${URLEncoder.encode(key, "UTF-8")}&format=json"
            OnlineVideoPlatform.VIMEO -> "https://vimeo.com/api/oembed.json?url=${URLEncoder.encode(key, "UTF-8")}"
            OnlineVideoPlatform.DAILYMOTION -> "https://www.dailymotion.com/services/oembed?url=${URLEncoder.encode(key, "UTF-8")}&format=json"
            OnlineVideoPlatform.TIKTOK -> "https://www.tiktok.com/oembed?url=${URLEncoder.encode(key, "UTF-8")}"
            else -> return@withContext preview
        }

        var isOwner = false
        val deferred = inFlightVideoLookups.computeIfAbsent(key) {
            isOwner = true
            CompletableDeferred()
        }
        if (!isOwner) {
            return@withContext runCatching { deferred.await() }.getOrDefault(preview)
        }

        try {
            val resolved = runCatching {
                val conn = (URL(oembedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "MedFamilyApp/1.1")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val responseCharset = ChatOnlineLinkParser.resolveCharsetFromContentType(conn.contentType.orEmpty())
                            ?: Charsets.UTF_8
                        val body = conn.inputStream.bufferedReader(responseCharset).use { it.readText() }
                        val json = JSONObject(body)
                        val title = json.optString("title", "").trim()
                        val thumb = json.optString("thumbnail_url", "").trim()
                        preview.copy(
                            title = title.ifBlank { preview.title },
                            thumbnailUrl = if (ChatOnlineLinkParser.isSafeWebUrl(thumb)) thumb else preview.thumbnailUrl
                        )
                    } else {
                        preview
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(preview)

            if (videoMetadataCache.size >= VIDEO_META_CACHE_MAX) {
                videoMetadataCache.keys.firstOrNull()?.let { videoMetadataCache.remove(it) }
            }
            videoMetadataCache[key] = System.currentTimeMillis() to resolved
            deferred.complete(resolved)
            resolved
        } finally {
            inFlightVideoLookups.remove(key, deferred)
        }
    }

    /**
     * Resolves a rich metadata preview (title, file size, badge, optional og:image thumbnail)
     * for any validated HTTPS document, cloud link, or online file without downloading large binaries.
     */
    private const val LINK_CACHE_MAX_ENTRIES = 250
    private const val LINK_CACHE_OK_TTL_MS = 30 * 60_000L
    private const val LINK_CACHE_FAIL_TTL_MS = 10 * 60_000L
    private const val LINK_HTML_READ_BYTES = 96 * 1024
    private val linkPreviewCache = ConcurrentHashMap<String, LinkPreviewCacheEntry>()
    private val inFlightPreviewLookups = ConcurrentHashMap<String, CompletableDeferred<LinkPreviewCacheEntry>>()

    fun getCachedRichWebPreview(rawUrl: String): LinkPreviewCacheEntry? {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank()) return null
        val entry = linkPreviewCache[cleanUrl] ?: return null
        val ttl = when (entry) {
            is LinkPreviewCacheEntry.Available -> LINK_CACHE_OK_TTL_MS
            is LinkPreviewCacheEntry.Unavailable -> LINK_CACHE_FAIL_TTL_MS
        }
        if (System.currentTimeMillis() - entry.fetchedAtMillis > ttl) {
            linkPreviewCache.remove(cleanUrl, entry)
            return null
        }
        return entry
    }

    suspend fun fetchRichWebPreviewCached(rawUrl: String): LinkPreviewCacheEntry = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        val base = ChatOnlineLinkParser.buildFallbackPreview(cleanUrl)
            ?: return@withContext LinkPreviewCacheEntry.Unavailable("invalid_url")

        getCachedRichWebPreview(base.url)?.let { return@withContext it }

        val newDeferred = CompletableDeferred<LinkPreviewCacheEntry>()
        val existingDeferred = inFlightPreviewLookups.putIfAbsent(base.url, newDeferred)
        if (existingDeferred != null) {
            return@withContext existingDeferred.await()
        }

        val entry: LinkPreviewCacheEntry = try {
            val fetched = runCatching {
                val conn = (URL(base.url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 4000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; MedFamilyApp/1.1)")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/pdf,*/*;q=0.8")
                    setRequestProperty("Range", "bytes=0-${LINK_HTML_READ_BYTES - 1}")
                }
                try {
                    val code = conn.responseCode
                    val finalUrl = conn.url?.toString().orEmpty()
                    if (finalUrl.isNotBlank() && !ChatOnlineLinkParser.isSafeWebUrl(finalUrl)) {
                        return@runCatching LinkPreviewCacheEntry.Unavailable("unsafe_redirect")
                    }
                    if (code !in 200..299 && code != 206) {
                        return@runCatching if (base.isExplicitDocumentOrCloud) {
                            LinkPreviewCacheEntry.Available(base)
                        } else {
                            LinkPreviewCacheEntry.Unavailable("http_$code")
                        }
                    }

                    val cType = conn.contentType.orEmpty()
                    val disp = conn.getHeaderField("Content-Disposition").orEmpty()
                    val headerFileName = ChatOnlineLinkParser.extractContentDispositionFileName(disp)
                    val contentRangeTotal = conn.getHeaderField("Content-Range")
                        ?.substringAfterLast('/')
                        ?.toLongOrNull() ?: -1L
                    val totalBytes = if (contentRangeTotal > 0L) contentRangeTotal else conn.contentLengthLong

                    var snippet = ""
                    if (cType.contains("text/html", ignoreCase = true) ||
                        cType.contains("application/xhtml", ignoreCase = true)
                    ) {
                        val buf = ByteArray(LINK_HTML_READ_BYTES)
                        val readLen = conn.inputStream.use { input ->
                            var total = 0
                            while (total < buf.size) {
                                val r = input.read(buf, total, buf.size - total)
                                if (r <= 0) break
                                total += r
                                val asciiCurrent = String(buf, 0, total, Charsets.ISO_8859_1)
                                if (asciiCurrent.contains("</head>", ignoreCase = true)) break
                            }
                            total
                        }
                        if (readLen > 0) {
                            snippet = ChatOnlineLinkParser.decodeHttpBytes(
                                bytes = buf,
                                length = readLen,
                                contentType = cType,
                                isHtml = true,
                                allowPartialTailTrim = true
                            )
                        }
                    }

                    val built = ChatOnlineLinkParser.buildRichPreviewFromHttp(
                        base = base,
                        responseCode = code,
                        contentType = cType,
                        htmlBody = snippet,
                        contentLengthBytes = totalBytes,
                        headerFileName = headerFileName
                    )
                    if (built != null) {
                        LinkPreviewCacheEntry.Available(built)
                    } else {
                        LinkPreviewCacheEntry.Unavailable("no_metadata")
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { err ->
                if (base.isExplicitDocumentOrCloud) {
                    LinkPreviewCacheEntry.Available(base)
                } else {
                    LinkPreviewCacheEntry.Unavailable(err.message ?: "network_error")
                }
            }
            if (linkPreviewCache.size >= LINK_CACHE_MAX_ENTRIES) {
                val oldestKey = linkPreviewCache.entries.minByOrNull { it.value.fetchedAtMillis }?.key
                if (oldestKey != null) linkPreviewCache.remove(oldestKey)
            }
            linkPreviewCache[base.url] = fetched
            newDeferred.complete(fetched)
            fetched
        } finally {
            inFlightPreviewLookups.remove(base.url, newDeferred)
        }
        return@withContext entry
    }

    suspend fun resolveOnlineLinkPreview(rawUrl: String): OnlineLinkPreview? {
        return when (val entry = fetchRichWebPreviewCached(rawUrl)) {
            is LinkPreviewCacheEntry.Available -> entry.preview
            is LinkPreviewCacheEntry.Unavailable -> null
        }
    }

    private fun mediaPrefsFileName(uid: String): String =
        "medfamily_chat_media_prefs_${uid.replace(Regex("[^A-Za-z0-9_-]"), "_")}"

    fun loadLocalMediaPrefs(context: Context, uid: String): ChatMediaPreferences {
        if (uid.isBlank()) return ChatMediaPreferences()
        val sp = context.getSharedPreferences(mediaPrefsFileName(uid), Context.MODE_PRIVATE)
        val raw = sp.getString("payload", null) ?: return ChatMediaPreferences()
        return runCatching {
            val json = JSONObject(raw)
            fun parseItemArray(arr: JSONArray?): List<ChatMediaItem> {
                if (arr == null) return emptyList()
                return (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val url = o.optString("url", "")
                    if (url.isBlank()) return@mapNotNull null
                    val kind = runCatching { ChatMessageType.valueOf(o.optString("kind", "IMAGE")) }
                        .getOrDefault(ChatMessageType.IMAGE)
                    ChatMediaItem(
                        id = o.optString("id", ""),
                        title = o.optString("title", ""),
                        url = url,
                        thumbnailUrl = o.optString("thumbnailUrl", url),
                        kind = kind,
                        source = o.optString("source", ""),
                        usedAt = o.optLong("usedAt", 0L),
                        sourceMessageId = o.optString("sourceMessageId", ""),
                        metadata = o.optString("metadata", "")
                    )
                }
            }
            val packsArr = json.optJSONArray("packs")
            val parsedPacks = if (packsArr == null) {
                emptyList()
            } else {
                (0 until packsArr.length()).mapNotNull { i ->
                    val po = packsArr.optJSONObject(i) ?: return@mapNotNull null
                    val packId = po.optString("packId", "").trim()
                    val name = po.optString("name", "").trim()
                    val categoryName = po.optString("category", "").trim()
                    val category = runCatching { MediaPickerCategory.valueOf(categoryName) }.getOrNull()
                    if (packId.isBlank() || name.isBlank() || category == null || !ChatMediaLibraryPolicy.supportsPacks(category)) {
                        return@mapNotNull null
                    }
                    val packItems = parseItemArray(po.optJSONArray("items"))
                        .filter { ChatMediaLibraryPolicy.categoryFor(it) == category }
                        .distinctBy { it.url }
                    com.feliz.medfamilia.data.model.ChatMediaPack(
                        packId = packId,
                        name = name,
                        category = category.name,
                        items = packItems,
                        createdAt = po.optLong("createdAt", 0L),
                        updatedAt = po.optLong("updatedAt", 0L)
                    )
                }
            }
            ChatMediaPreferences(
                recents = parseItemArray(json.optJSONArray("recents")),
                favorites = parseItemArray(json.optJSONArray("favorites")),
                packs = parsedPacks,
                updatedAt = json.optLong("updatedAt", 0L)
            )
        }.getOrDefault(ChatMediaPreferences())
    }

    fun saveLocalMediaPrefs(context: Context, uid: String, prefs: ChatMediaPreferences) {
        if (uid.isBlank()) return
        runCatching {
            fun toArr(list: List<ChatMediaItem>): JSONArray = JSONArray().apply {
                list.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("url", item.url)
                        put("thumbnailUrl", item.thumbnailUrl)
                        put("kind", item.kind.name)
                        put("source", item.source)
                        put("usedAt", item.usedAt)
                        put("sourceMessageId", item.sourceMessageId)
                        put("metadata", item.metadata)
                    })
                }
            }
            val packsArr = JSONArray().apply {
                prefs.packs.forEach { pack ->
                    put(JSONObject().apply {
                        put("packId", pack.packId)
                        put("name", pack.name)
                        put("category", pack.category)
                        put("items", toArr(pack.items))
                        put("createdAt", pack.createdAt)
                        put("updatedAt", pack.updatedAt)
                    })
                }
            }
            val root = JSONObject().apply {
                put("recents", toArr(prefs.recents))
                put("favorites", toArr(prefs.favorites))
                put("packs", packsArr)
                put("updatedAt", prefs.updatedAt)
            }
            context.getSharedPreferences(mediaPrefsFileName(uid), Context.MODE_PRIVATE)
                .edit()
                .putString("payload", root.toString())
                .apply()
        }
    }
}
