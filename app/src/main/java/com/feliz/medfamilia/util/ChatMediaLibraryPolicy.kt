package com.feliz.medfamilia.util

import androidx.annotation.StringRes
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPack
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import java.net.URI
import java.text.Normalizer
import java.util.UUID

enum class MediaPickerCategory(val label: String) {
    GIFS("GIFs"),
    STICKERS("Stickers"),
    IMAGES("Imágenes"),
    VIDEOS("Videos"),
    HTTP("HTTP");

    @StringRes
    fun labelRes(): Int = when (this) {
        GIFS -> R.string.cmp_cat_gifs
        STICKERS -> R.string.cmp_cat_stickers
        IMAGES -> R.string.cmp_cat_images
        VIDEOS -> R.string.cmp_cat_videos
        HTTP -> R.string.cmp_cat_http
    }
}

enum class MediaLibraryFilterSection(val label: String) {
    ALL("Todos"),
    RECENTS("Recientes"),
    FAVORITES("Favoritos"),
    PACKS("Packs");

    @StringRes
    fun labelRes(): Int = when (this) {
        ALL -> R.string.cmp_sec_all
        RECENTS -> R.string.cmp_sec_recents
        FAVORITES -> R.string.cmp_sec_favorites
        PACKS -> R.string.cmp_sec_packs
    }
}

/**
 * Políticas puras para la biblioteca multimedia (Recientes, Favoritos, Packs y aislamiento por categoría).
 */
object ChatMediaLibraryPolicy {

    const val MAX_PACK_NAME_LENGTH = 40
    const val MAX_PACKS_PER_CATEGORY = 30
    const val MAX_ITEMS_PER_PACK = 80

    fun supportsPacks(category: MediaPickerCategory): Boolean = category != MediaPickerCategory.HTTP

    fun sectionsFor(category: MediaPickerCategory): List<MediaLibraryFilterSection> =
        if (supportsPacks(category)) MediaLibraryFilterSection.entries
        else listOf(
            MediaLibraryFilterSection.ALL,
            MediaLibraryFilterSection.RECENTS,
            MediaLibraryFilterSection.FAVORITES
        )

    fun packsForCategory(
        prefs: ChatMediaPreferences,
        category: MediaPickerCategory
    ): List<ChatMediaPack> {
        if (!supportsPacks(category)) return emptyList()
        return prefs.packs
            .filter { it.category.equals(category.name, ignoreCase = true) && it.packId.isNotBlank() }
            .sortedWith(compareByDescending<ChatMediaPack> { it.updatedAt }.thenBy { it.name.lowercase() })
    }

    fun isItemInPack(pack: ChatMediaPack, url: String): Boolean {
        if (url.isBlank()) return false
        return pack.items.any { it.url == url }
    }

    fun packsContainingItem(
        prefs: ChatMediaPreferences,
        category: MediaPickerCategory,
        url: String
    ): List<ChatMediaPack> {
        if (url.isBlank() || !supportsPacks(category)) return emptyList()
        return packsForCategory(prefs, category).filter { isItemInPack(it, url) }
    }

    fun normalizePackName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    private fun normalizeMediaItem(item: ChatMediaItem, nowMillis: Long): ChatMediaItem =
        item.copy(
            id = item.id.ifBlank { "pack_item_${item.url.hashCode()}" },
            thumbnailUrl = item.thumbnailUrl.ifBlank { item.url },
            usedAt = if (item.usedAt > 0L) item.usedAt else nowMillis
        )

    fun createPack(
        prefs: ChatMediaPreferences,
        category: MediaPickerCategory,
        rawName: String,
        initialItem: ChatMediaItem? = null,
        nowMillis: Long = System.currentTimeMillis(),
        packId: String = "pack_${nowMillis}_${UUID.randomUUID().toString().take(8)}"
    ): Pair<ChatMediaPreferences, Result<ChatMediaPack>> {
        if (!supportsPacks(category)) {
            return prefs to Result.failure(IllegalArgumentException("Esta categoría no admite packs personalizados."))
        }
        val cleanName = normalizePackName(rawName)
        if (cleanName.isBlank()) {
            return prefs to Result.failure(IllegalArgumentException("Escribe un nombre para el pack."))
        }
        if (cleanName.length > MAX_PACK_NAME_LENGTH) {
            return prefs to Result.failure(IllegalArgumentException("El nombre no puede superar $MAX_PACK_NAME_LENGTH caracteres."))
        }
        val categoryPacks = packsForCategory(prefs, category)
        if (categoryPacks.size >= MAX_PACKS_PER_CATEGORY) {
            return prefs to Result.failure(IllegalArgumentException("Alcanzaste el límite de $MAX_PACKS_PER_CATEGORY packs en ${category.label}."))
        }
        if (categoryPacks.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return prefs to Result.failure(IllegalArgumentException("Ya existe un pack llamado «$cleanName» en ${category.label}."))
        }
        val initialItems = if (initialItem != null && initialItem.url.isNotBlank()) {
            if (categoryFor(initialItem) != category) {
                return prefs to Result.failure(IllegalArgumentException("No se pueden mezclar distintos tipos multimedia en el mismo pack."))
            }
            listOf(normalizeMediaItem(initialItem, nowMillis))
        } else {
            emptyList()
        }
        val newPack = ChatMediaPack(
            packId = packId,
            name = cleanName,
            category = category.name,
            items = initialItems,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
        val nextPrefs = prefs.copy(
            packs = listOf(newPack) + prefs.packs,
            updatedAt = nowMillis
        )
        return nextPrefs to Result.success(newPack)
    }

    fun renamePack(
        prefs: ChatMediaPreferences,
        packId: String,
        rawNewName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Result<ChatMediaPack>> {
        val target = prefs.packs.firstOrNull { it.packId == packId }
            ?: return prefs to Result.failure(IllegalArgumentException("No se encontró el pack seleccionado."))
        val cleanName = normalizePackName(rawNewName)
        if (cleanName.isBlank()) {
            return prefs to Result.failure(IllegalArgumentException("Escribe un nombre para el pack."))
        }
        if (cleanName.length > MAX_PACK_NAME_LENGTH) {
            return prefs to Result.failure(IllegalArgumentException("El nombre no puede superar $MAX_PACK_NAME_LENGTH caracteres."))
        }
        val duplicate = prefs.packs.any {
            it.packId != packId &&
                it.category.equals(target.category, ignoreCase = true) &&
                it.name.equals(cleanName, ignoreCase = true)
        }
        if (duplicate) {
            return prefs to Result.failure(IllegalArgumentException("Ya existe otro pack llamado «$cleanName» en esta categoría."))
        }
        val renamed = target.copy(name = cleanName, updatedAt = nowMillis)
        val nextPacks = prefs.packs.map { if (it.packId == packId) renamed else it }
        return prefs.copy(packs = nextPacks, updatedAt = nowMillis) to Result.success(renamed)
    }

    fun deletePack(
        prefs: ChatMediaPreferences,
        packId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Boolean> {
        val nextPacks = prefs.packs.filterNot { it.packId == packId }
        if (nextPacks.size == prefs.packs.size) return prefs to false
        return prefs.copy(packs = nextPacks, updatedAt = nowMillis) to true
    }

    fun setItemPackMemberships(
        prefs: ChatMediaPreferences,
        item: ChatMediaItem,
        selectedPackIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Result<Unit>> {
        if (item.url.isBlank()) {
            return prefs to Result.failure(IllegalArgumentException("El elemento multimedia no tiene una referencia válida."))
        }
        val itemCategory = categoryFor(item)
        if (!supportsPacks(itemCategory)) {
            return prefs to Result.failure(IllegalArgumentException("Esta categoría no admite packs personalizados."))
        }
        val normalized = normalizeMediaItem(item, nowMillis)
        var changedAny = false
        val nextPacks = mutableListOf<ChatMediaPack>()
        for (pack in prefs.packs) {
            if (!pack.category.equals(itemCategory.name, ignoreCase = true)) {
                nextPacks += pack
                continue
            }
            val shouldContain = pack.packId in selectedPackIds
            val alreadyContains = isItemInPack(pack, normalized.url)
            when {
                shouldContain && !alreadyContains -> {
                    if (pack.items.size >= MAX_ITEMS_PER_PACK) {
                        return prefs to Result.failure(
                            IllegalArgumentException("El pack «${pack.name}» alcanzó el límite de $MAX_ITEMS_PER_PACK elementos.")
                        )
                    }
                    changedAny = true
                    nextPacks += pack.copy(
                        items = (listOf(normalized) + pack.items.filterNot { it.url == normalized.url }),
                        updatedAt = nowMillis
                    )
                }
                !shouldContain && alreadyContains -> {
                    changedAny = true
                    nextPacks += pack.copy(
                        items = pack.items.filterNot { it.url == normalized.url },
                        updatedAt = nowMillis
                    )
                }
                else -> nextPacks += pack
            }
        }
        if (!changedAny) return prefs to Result.success(Unit)
        return prefs.copy(packs = nextPacks, updatedAt = nowMillis) to Result.success(Unit)
    }

    fun addItemToPack(
        prefs: ChatMediaPreferences,
        packId: String,
        item: ChatMediaItem,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Result<Unit>> {
        if (item.url.isBlank()) {
            return prefs to Result.failure(IllegalArgumentException("El elemento multimedia no tiene una referencia válida."))
        }
        val pack = prefs.packs.firstOrNull { it.packId == packId }
            ?: return prefs to Result.failure(IllegalArgumentException("No se encontró el pack seleccionado."))
        val itemCategory = categoryFor(item)
        if (!pack.category.equals(itemCategory.name, ignoreCase = true)) {
            return prefs to Result.failure(IllegalArgumentException("No se pueden mezclar distintos tipos multimedia en el mismo pack."))
        }
        if (isItemInPack(pack, item.url)) {
            return prefs to Result.success(Unit)
        }
        if (pack.items.size >= MAX_ITEMS_PER_PACK) {
            return prefs to Result.failure(
                IllegalArgumentException("El pack «${pack.name}» alcanzó el límite de $MAX_ITEMS_PER_PACK elementos.")
            )
        }
        val normalized = normalizeMediaItem(item, nowMillis)
        val nextPacks = prefs.packs.map { existing ->
            if (existing.packId == packId) {
                existing.copy(
                    items = listOf(normalized) + existing.items,
                    updatedAt = nowMillis
                )
            } else {
                existing
            }
        }
        return prefs.copy(packs = nextPacks, updatedAt = nowMillis) to Result.success(Unit)
    }

    fun removeItemFromPack(
        prefs: ChatMediaPreferences,
        packId: String,
        url: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Boolean> {
        if (url.isBlank()) return prefs to false
        var removed = false
        val nextPacks = prefs.packs.map { pack ->
            if (pack.packId == packId) {
                val filtered = pack.items.filterNot { it.url == url }
                if (filtered.size != pack.items.size) {
                    removed = true
                    pack.copy(items = filtered, updatedAt = nowMillis)
                } else {
                    pack
                }
            } else {
                pack
            }
        }
        if (!removed) return prefs to false
        return prefs.copy(packs = nextPacks, updatedAt = nowMillis) to true
    }

    fun allowedKindsFor(category: MediaPickerCategory): Set<ChatMessageType> = when (category) {
        MediaPickerCategory.GIFS -> setOf(ChatMessageType.GIF)
        MediaPickerCategory.STICKERS -> setOf(ChatMessageType.STICKER)
        MediaPickerCategory.IMAGES -> setOf(ChatMessageType.IMAGE)
        MediaPickerCategory.VIDEOS -> setOf(ChatMessageType.VIDEO)
        MediaPickerCategory.HTTP -> setOf(ChatMessageType.FILE, ChatMessageType.AUDIO)
    }

    fun categoryFor(item: ChatMediaItem): MediaPickerCategory = when (item.kind) {
        ChatMessageType.GIF -> MediaPickerCategory.GIFS
        ChatMessageType.STICKER -> MediaPickerCategory.STICKERS
        ChatMessageType.IMAGE -> MediaPickerCategory.IMAGES
        ChatMessageType.VIDEO -> MediaPickerCategory.VIDEOS
        ChatMessageType.FILE, ChatMessageType.AUDIO, ChatMessageType.TEXT, ChatMessageType.POLL, ChatMessageType.SYSTEM -> MediaPickerCategory.HTTP
    }

    fun recordUsed(
        prefs: ChatMediaPreferences,
        item: ChatMediaItem,
        nowMillis: Long = System.currentTimeMillis()
    ): ChatMediaPreferences {
        if (item.url.isBlank()) return prefs
        val normalized = item.copy(
            id = item.id.ifBlank { "media_${item.url.hashCode()}" },
            thumbnailUrl = item.thumbnailUrl.ifBlank { item.url },
            usedAt = nowMillis
        )
        val deduped = prefs.recents.filterNot { existing ->
            existing.url.equals(normalized.url, ignoreCase = false)
        }
        val combined = (listOf(normalized) + deduped).sortedByDescending { it.usedAt }
        // Cada categoría conserva independientemente hasta MAX_MEDIA_RECENTS elementos recientes
        val perCategoryCapped = combined
            .groupBy { categoryFor(it) }
            .values
            .flatMap { catList -> catList.take(ChatPolicies.MAX_MEDIA_RECENTS) }
            .sortedByDescending { it.usedAt }
        return prefs.copy(recents = perCategoryCapped, updatedAt = nowMillis)
    }

    fun isFavorite(prefs: ChatMediaPreferences, url: String): Boolean {
        if (url.isBlank()) return false
        return prefs.favorites.any { it.url == url }
    }

    fun toggleFavorite(
        prefs: ChatMediaPreferences,
        item: ChatMediaItem,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<ChatMediaPreferences, Boolean> {
        if (item.url.isBlank()) return prefs to false
        val exists = isFavorite(prefs, item.url)
        val nextFavorites = if (exists) {
            prefs.favorites.filterNot { it.url == item.url }
        } else {
            val normalized = item.copy(
                id = item.id.ifBlank { "fav_${item.url.hashCode()}" },
                thumbnailUrl = item.thumbnailUrl.ifBlank { item.url },
                usedAt = nowMillis
            )
            val combined = listOf(normalized) + prefs.favorites.filterNot { it.url == item.url }
            combined
                .groupBy { categoryFor(it) }
                .values
                .flatMap { catList -> catList.take(ChatPolicies.MAX_MEDIA_FAVORITES) }
                .sortedByDescending { it.usedAt }
        }
        return prefs.copy(favorites = nextFavorites, updatedAt = nowMillis) to !exists
    }

    fun filterByKinds(
        items: List<ChatMediaItem>,
        allowedKinds: Set<ChatMessageType>
    ): List<ChatMediaItem> = items.filter { it.kind in allowedKinds }

    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")

    private val ES_EN_MEDIA_MAP: Map<String, String> = mapOf(
        "feliz" to "happy",
        "alegria" to "joy happy",
        "contento" to "happy smile",
        "triste" to "sad",
        "amor" to "love",
        "corazon" to "heart",
        "abrazo" to "hug",
        "beso" to "kiss",
        "saludo" to "hello wave",
        "hola" to "hello",
        "adios" to "goodbye",
        "gracias" to "thank you",
        "perdon" to "sorry",
        "disculpa" to "sorry",
        "aplauso" to "applause",
        "aplausos" to "applause",
        "felicidades" to "congratulations celebration",
        "celebracion" to "celebration",
        "cumpleanos" to "birthday",
        "fiesta" to "party",
        "risa" to "laugh",
        "reir" to "laugh",
        "sonrisa" to "smile",
        "sonriendo" to "smiling",
        "animo" to "encouragement",
        "fuerza" to "strength",
        "suerte" to "good luck",
        "bienvenido" to "welcome",
        "buenos dias" to "good morning",
        "buenas noches" to "good night",
        "familia" to "family",
        "mama" to "mother mom",
        "madre" to "mother",
        "papa" to "father dad",
        "padre" to "father",
        "abuelo" to "grandfather",
        "abuela" to "grandmother",
        "bebe" to "baby",
        "nino" to "child",
        "nina" to "child",
        "amigo" to "friend",
        "amigos" to "friends",
        "casa" to "home house",
        "hogar" to "home",
        "salud" to "health wellness",
        "bienestar" to "wellness",
        "medico" to "doctor medical",
        "doctor" to "doctor",
        "enfermera" to "nurse",
        "hospital" to "hospital",
        "clinica" to "clinic",
        "medicina" to "medicine",
        "medicamento" to "medicine",
        "pastilla" to "pill",
        "jarabe" to "syrup medicine",
        "inyeccion" to "syringe",
        "vacuna" to "vaccine",
        "ejercicio" to "exercise",
        "ejercicios" to "exercise",
        "terapia" to "therapy",
        "rehabilitacion" to "rehabilitation",
        "agua" to "water",
        "comida" to "food",
        "fruta" to "fruit",
        "dormir" to "sleep",
        "descanso" to "rest",
        "respirar" to "breathing",
        "perro" to "dog",
        "gato" to "cat",
        "flor" to "flower",
        "flores" to "flowers",
        "sol" to "sun",
        "luna" to "moon",
        "estrella" to "star",
        "estrellas" to "stars",
        "arcoiris" to "rainbow",
        "lluvia" to "rain",
        "naturaleza" to "nature",
        "paisaje" to "landscape",
        "musica" to "music",
        "deporte" to "sport",
        "fuego" to "fire",
        "corriendo" to "running",
        "caminar" to "walking",
        "yoga" to "yoga",
        "cafe" to "coffee"
    )

    private val RELATED_SEARCH_SYNONYMS: Map<String, List<String>> = mapOf(
        "salud" to listOf("wellness", "healthcare"),
        "medicina" to listOf("medicine", "medical"),
        "medicamento" to listOf("medication", "pills"),
        "doctor" to listOf("physician", "medical doctor"),
        "familia" to listOf("family", "home"),
        "amor" to listOf("love", "heart"),
        "feliz" to listOf("happy", "joy"),
        "gracias" to listOf("thank you", "gratitude"),
        "abrazo" to listOf("hug", "care"),
        "naturaleza" to listOf("nature", "landscape"),
        "paisaje" to listOf("landscape", "scenery"),
        "hospital" to listOf("clinic", "medical center"),
        "corazon" to listOf("heart", "love"),
        "flor" to listOf("flower", "bloom"),
        "comida" to listOf("food", "healthy meal"),
        "agua" to listOf("water", "hydration"),
        "ejercicio" to listOf("exercise", "fitness"),
        "deporte" to listOf("sport", "fitness"),
        "bienestar" to listOf("wellness", "relax"),
        "calma" to listOf("calm", "peaceful")
    )

    fun normalizeSearchText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "")
    }

    /**
     * Genera variantes bilingües y sinónimos relacionados (término original + traducción EN
     * + singular español + hasta 1 sinónimo relevante) para ampliar cobertura sin duplicar consultas.
     */
    fun buildBilingualSearchTerms(rawQuery: String, defaultFallback: String): List<String> {
        val cleaned = rawQuery.trim()
        if (cleaned.isBlank()) return listOf(defaultFallback)
        val normalized = normalizeSearchText(cleaned)
        val variants = linkedSetOf(cleaned)
        ES_EN_MEDIA_MAP[normalized]?.let { variants += it }
        val tokens = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size > 1) {
            val mappedTokens = tokens.map { tok ->
                val base = when {
                    tok in ES_EN_MEDIA_MAP -> tok
                    tok.endsWith("es") && tok.length > 4 && tok.dropLast(2) in ES_EN_MEDIA_MAP -> tok.dropLast(2)
                    tok.endsWith("s") && tok.length > 3 && tok.dropLast(1) in ES_EN_MEDIA_MAP -> tok.dropLast(1)
                    else -> tok
                }
                ES_EN_MEDIA_MAP[base] ?: tok
            }
            val translatedPhrase = mappedTokens.joinToString(" ").trim()
            if (translatedPhrase.isNotBlank() && translatedPhrase != normalized) {
                variants += translatedPhrase
            }
        } else if (tokens.size == 1) {
            val singularEs = when {
                normalized.endsWith("es") && normalized.length > 4 && normalized.dropLast(2) in ES_EN_MEDIA_MAP ->
                    normalized.dropLast(2)
                normalized.endsWith("s") && normalized.length > 3 && normalized.dropLast(1) in ES_EN_MEDIA_MAP ->
                    normalized.dropLast(1)
                else -> normalized
            }
            ES_EN_MEDIA_MAP[singularEs]?.let { variants += it }
            RELATED_SEARCH_SYNONYMS[singularEs]?.forEach { syn ->
                if (variants.size < 4) variants += syn
            }
        }
        return variants.take(4)
    }

    fun matchesLocalSearchQuery(item: ChatMediaItem, rawQuery: String): Boolean {
        val normQuery = normalizeSearchText(rawQuery)
        if (normQuery.isBlank()) return true
        val host = runCatching { URI(item.url).host.orEmpty() }.getOrDefault("")
        val haystack = normalizeSearchText(
            listOf(item.title, item.source, item.url, host, item.metadata).joinToString(" ")
        )
        val tokens = normQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
        return tokens.all { token -> haystack.contains(token) }
    }

    fun filterCategoryItems(
        items: List<ChatMediaItem>,
        category: MediaPickerCategory,
        query: String = "",
        sortRecentsDesc: Boolean = false,
        applyQueryFilter: Boolean = true
    ): List<ChatMediaItem> {
        val allowed = allowedKindsFor(category)
        val filtered = items
            .filter { it.kind in allowed }
            .distinctBy { it.url }
            .filter { item ->
                !applyQueryFilter || matchesLocalSearchQuery(item, query)
            }
        return if (sortRecentsDesc) filtered.sortedByDescending { it.usedAt } else filtered
    }

    fun extractChatItemsForCategory(
        messages: List<ChatMessage>,
        category: MediaPickerCategory,
        hiddenMessageIds: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<ChatMediaItem> {
        val out = mutableListOf<ChatMediaItem>()
        val validMessages = messages
            .filter { !it.deletedForAll && it.messageId !in hiddenMessageIds && !ChatPolicies.isMessageExpired(it, nowMillis) }
            .sortedByDescending { it.createdAt }

        for (msg in validMessages) {
            val url = msg.mediaUrl.trim()
            val titleLower = msg.mediaTitle.lowercase()
            val urlLower = url.lowercase()
            when (category) {
                MediaPickerCategory.GIFS -> {
                    if ((msg.type == ChatMessageType.GIF.name || urlLower.endsWith(".gif")) && url.isNotBlank()) {
                        out += ChatMediaItem(
                            id = "chat_gif_${msg.messageId}",
                            title = msg.mediaTitle.ifBlank { "GIF del chat" },
                            url = url,
                            thumbnailUrl = msg.mediaThumbnailUrl.ifBlank { url },
                            kind = ChatMessageType.GIF,
                            source = "Chat (${msg.senderName.ifBlank { "Familia" }})",
                            usedAt = msg.createdAt
                        )
                    }
                }
                MediaPickerCategory.STICKERS -> {
                    if (msg.type == ChatMessageType.STICKER.name && url.isNotBlank()) {
                        out += ChatMediaItem(
                            id = "chat_sticker_${msg.messageId}",
                            title = msg.mediaTitle.ifBlank { "Sticker del chat" },
                            url = url,
                            thumbnailUrl = msg.mediaThumbnailUrl.ifBlank { url },
                            kind = ChatMessageType.STICKER,
                            source = "Chat (${msg.senderName.ifBlank { "Familia" }})",
                            usedAt = msg.createdAt
                        )
                    }
                }
                MediaPickerCategory.IMAGES -> {
                    if (msg.type == ChatMessageType.IMAGE.name && url.isNotBlank()) {
                        out += ChatMediaItem(
                            id = "chat_img_${msg.messageId}",
                            title = msg.mediaTitle.ifBlank { "Imagen del chat" },
                            url = url,
                            thumbnailUrl = msg.mediaThumbnailUrl.ifBlank { url },
                            kind = ChatMessageType.IMAGE,
                            source = "Chat (${msg.senderName.ifBlank { "Familia" }})",
                            usedAt = msg.createdAt
                        )
                    }
                }
                MediaPickerCategory.VIDEOS -> {
                    val isDirectVideoType = msg.type == ChatMessageType.VIDEO.name && url.isNotBlank()
                    val directOrPlatformParsed = url.takeIf { it.isNotBlank() }?.let { ChatVideoLinkParser.parseVideoUrl(it) }
                    val isVideoFile = msg.type == ChatMessageType.FILE.name &&
                        url.isNotBlank() &&
                        directOrPlatformParsed != null
                    if (isDirectVideoType || isVideoFile) {
                        val parsed = directOrPlatformParsed
                        val canonicalOrUrl = parsed?.canonicalUrl?.ifBlank { parsed.originalUrl } ?: url
                        val thumb = msg.linkPreviewThumbnailUrl.ifBlank {
                            msg.mediaThumbnailUrl.ifBlank { parsed?.thumbnailUrl.orEmpty() }
                        }
                        val resolvedTitle = msg.linkPreviewTitle.ifBlank {
                            msg.mediaTitle.ifBlank { parsed?.title ?: "Video del chat" }
                        }
                        out += ChatMediaItem(
                            id = "chat_vid_${msg.messageId}",
                            title = resolvedTitle,
                            url = canonicalOrUrl,
                            thumbnailUrl = thumb,
                            kind = ChatMessageType.VIDEO,
                            source = parsed?.platform?.displayName ?: "Chat (${msg.senderName.ifBlank { "Familia" }})",
                            usedAt = msg.createdAt,
                            sourceMessageId = msg.messageId
                        )
                    } else if (msg.type == ChatMessageType.TEXT.name && msg.text.isNotBlank()) {
                        val embedded = msg.linkPreviewUrl.takeIf { it.isNotBlank() }
                            ?.let { ChatVideoLinkParser.parseVideoUrl(it) }
                            ?: ChatVideoLinkParser.detectFirstVideoInText(msg.text)
                        if (embedded != null) {
                            val targetUrl = embedded.canonicalUrl.ifBlank { embedded.originalUrl }
                            if (targetUrl.isNotBlank()) {
                                val resolvedTitle = msg.linkPreviewTitle.ifBlank {
                                    embedded.title.ifBlank { "Video en ${embedded.platform.displayName}" }
                                }
                                val thumb = msg.linkPreviewThumbnailUrl.ifBlank { embedded.thumbnailUrl }
                                out += ChatMediaItem(
                                    id = "chat_txtvid_${msg.messageId}",
                                    title = resolvedTitle,
                                    url = targetUrl,
                                    thumbnailUrl = thumb,
                                    kind = ChatMessageType.VIDEO,
                                    source = "${embedded.platform.displayName} (Chat)",
                                    usedAt = msg.createdAt,
                                    sourceMessageId = msg.messageId
                                )
                            }
                        }
                    }
                }
                MediaPickerCategory.HTTP -> {
                    val isDocOrAudio = (msg.type == ChatMessageType.FILE.name || msg.type == ChatMessageType.AUDIO.name) &&
                        url.startsWith("https://", ignoreCase = true) &&
                        ChatVideoLinkParser.parseVideoUrl(url) == null
                    if (isDocOrAudio) {
                        val kind = if (msg.type == ChatMessageType.AUDIO.name) ChatMessageType.AUDIO else ChatMessageType.FILE
                        val linkInfo = ChatOnlineLinkParser.buildFallbackPreview(url)
                        val hostLabel = linkInfo?.host.orEmpty().ifBlank {
                            runCatching { URI(url).host.orEmpty() }.getOrDefault("")
                        }
                        out += ChatMediaItem(
                            id = "chat_http_${msg.messageId}",
                            title = msg.mediaTitle.ifBlank { linkInfo?.title ?: "Enlace HTTPS" },
                            url = url,
                            thumbnailUrl = msg.mediaThumbnailUrl,
                            kind = kind,
                            source = listOfNotNull(
                                linkInfo?.badgeLabel?.takeIf { it.isNotBlank() },
                                hostLabel.takeIf { it.isNotBlank() }
                            ).joinToString(" · ").ifBlank { "Enlace HTTPS (Chat)" },
                            usedAt = msg.createdAt,
                            sourceMessageId = msg.messageId,
                            metadata = "${msg.senderName} ${msg.text} ${msg.linkPreviewDescription}".trim().take(180)
                        )
                    } else if (msg.type == ChatMessageType.TEXT.name && msg.text.isNotBlank()) {
                        ChatPolicies.extractUrlsFromText(msg.text).forEachIndexed { idx, linkUrl ->
                            if (linkUrl.startsWith("https://", ignoreCase = true) &&
                                ChatVideoLinkParser.parseVideoUrl(linkUrl) == null &&
                                !linkUrl.lowercase().endsWith(".gif")
                            ) {
                                val parsed = ChatOnlineLinkParser.buildFallbackPreview(linkUrl)
                                val hostLabel = parsed?.host.orEmpty().ifBlank {
                                    runCatching { URI(linkUrl).host.orEmpty() }.getOrDefault("")
                                }
                                out += ChatMediaItem(
                                    id = "chat_txthttp_${msg.messageId}_$idx",
                                    title = msg.linkPreviewTitle.ifBlank {
                                        parsed?.title ?: linkUrl.substringAfter("://").take(40)
                                    },
                                    url = linkUrl,
                                    thumbnailUrl = msg.linkPreviewThumbnailUrl,
                                    kind = ChatMessageType.FILE,
                                    source = listOfNotNull(
                                        parsed?.badgeLabel?.takeIf { it.isNotBlank() },
                                        hostLabel.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ").ifBlank { "Enlace HTTPS (Chat)" },
                                    usedAt = msg.createdAt,
                                    sourceMessageId = msg.messageId,
                                    metadata = "${msg.senderName} ${msg.text} ${msg.linkPreviewDescription}".trim().take(180)
                                )
                            }
                        }
                    }
                }
            }
        }
        return out.distinctBy { item ->
            if (item.kind == ChatMessageType.VIDEO) {
                ChatVideoLinkParser.parseVideoUrl(item.url)?.canonicalUrl?.ifBlank { item.url } ?: item.url
            } else {
                item.url
            }
        }
    }
}
