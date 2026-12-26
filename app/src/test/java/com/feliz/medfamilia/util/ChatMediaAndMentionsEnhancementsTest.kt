package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.OnlineVideoPlatform
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMediaAndMentionsEnhancementsTest {

    @Test
    fun `recent media records most recent first, deduplicates, and enforces max limit`() {
        var prefs = ChatMediaPreferences()
        for (i in 1..30) {
            prefs = ChatMediaLibraryPolicy.recordUsed(
                prefs,
                ChatMediaItem(id = "id_$i", title = "GIF $i", url = "https://media.tenor.com/$i.gif", thumbnailUrl = "https://media.tenor.com/$i.gif", kind = ChatMessageType.GIF, source = "Tenor"),
                nowMillis = i * 1000L
            )
        }
        assertEquals(ChatPolicies.MAX_MEDIA_RECENTS, prefs.recents.size)
        assertEquals("https://media.tenor.com/30.gif", prefs.recents.first().url)

        // Reuse an older item -> moves to front without duplicating
        prefs = ChatMediaLibraryPolicy.recordUsed(
            prefs,
            ChatMediaItem(id = "id_15", title = "GIF 15", url = "https://media.tenor.com/15.gif", thumbnailUrl = "https://media.tenor.com/15.gif", kind = ChatMessageType.GIF, source = "Tenor"),
            nowMillis = 99_000L
        )
        assertEquals("https://media.tenor.com/15.gif", prefs.recents.first().url)
        assertEquals(1, prefs.recents.count { it.url == "https://media.tenor.com/15.gif" })
    }

    @Test
    fun `favorite media toggles cleanly and filters by type`() {
        val sticker = ChatMediaItem("s1", "Salud", "https://media.tenor.com/s1.png", "https://media.tenor.com/s1.png", ChatMessageType.STICKER, "Stickers")
        val gif = ChatMediaItem("g1", "Happy", "https://media.giphy.com/g1.gif", "https://media.giphy.com/g1.gif", ChatMessageType.GIF, "Giphy")

        val (afterAdd1, added1) = ChatMediaLibraryPolicy.toggleFavorite(ChatMediaPreferences(), sticker, 100L)
        assertTrue(added1)
        val (afterAdd2, added2) = ChatMediaLibraryPolicy.toggleFavorite(afterAdd1, gif, 200L)
        assertTrue(added2)
        assertTrue(ChatMediaLibraryPolicy.isFavorite(afterAdd2, sticker.url))
        assertEquals(1, ChatMediaLibraryPolicy.filterByKinds(afterAdd2.favorites, setOf(ChatMessageType.STICKER)).size)

        val (afterRemove, removedState) = ChatMediaLibraryPolicy.toggleFavorite(afterAdd2, sticker, 300L)
        assertFalse(removedState)
        assertFalse(ChatMediaLibraryPolicy.isFavorite(afterRemove, sticker.url))
        assertEquals(1, afterRemove.favorites.size)
    }

    @Test
    fun `online video parser detects platforms and rejects insecure or private hosts`() {
        val ytWatch = ChatVideoLinkParser.detectFirstVideoInText("Mira esta rutina https://www.youtube.com/watch?v=dQw4w9WgXcQ gracias")
        assertNotNull(ytWatch)
        assertEquals(OnlineVideoPlatform.YOUTUBE, ytWatch!!.platform)
        assertEquals("dQw4w9WgXcQ", ytWatch.videoId)
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg", ytWatch.thumbnailUrl)
        assertTrue(ytWatch.supportsInlineEmbed)
        assertTrue(ChatVideoLinkParser.isSafeEmbedUrl(ytWatch.embedUrl))

        val ytShort = ChatVideoLinkParser.parseVideoUrl("https://youtu.be/abcDEF12345")
        assertNotNull(ytShort)
        assertEquals("https://www.youtube-nocookie.com/embed/abcDEF12345?playsinline=1&rel=0", ytShort!!.embedUrl)

        val vimeo = ChatVideoLinkParser.parseVideoUrl("https://vimeo.com/76979871")
        assertNotNull(vimeo)
        assertEquals(OnlineVideoPlatform.VIMEO, vimeo!!.platform)
        assertTrue(ChatVideoLinkParser.isSafeEmbedUrl(vimeo.embedUrl))

        val tiktok = ChatVideoLinkParser.parseVideoUrl("https://www.tiktok.com/@salud/video/7123456789")
        assertNotNull(tiktok)
        assertEquals(OnlineVideoPlatform.TIKTOK, tiktok!!.platform)
        assertFalse(tiktok.supportsInlineEmbed)

        // Unsafe links MUST be rejected
        assertNull(ChatVideoLinkParser.parseVideoUrl("http://youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(ChatVideoLinkParser.parseVideoUrl("https://192.168.1.10/video.mp4"))
        assertNull(ChatVideoLinkParser.parseVideoUrl("javascript:alert(1)"))
        assertFalse(ChatVideoLinkParser.isSafeEmbedUrl("https://evil.example.com/embed/123"))
    }

    @Test
    fun `all mention stays unread per user until mentionReadBy is explicitly marked even if message was readBy`() {
        val allMentionMsg = ChatMessage(
            messageId = "m1",
            familyId = "fam1",
            senderId = "admin1",
            senderName = "Admin",
            type = ChatMessageType.TEXT.name,
            text = "Recordatorio @all revisar dosis",
            mentionAll = true,
            createdAt = 1000L,
            readBy = mapOf("userA" to 1500L, "userB" to 1600L),
            mentionReadBy = emptyMap()
        )
        val directMentionMsg = ChatMessage(
            messageId = "m2",
            familyId = "fam1",
            senderId = "admin1",
            senderName = "Admin",
            type = ChatMessageType.TEXT.name,
            text = "Hola @juan",
            mentionedUserIds = listOf("userA"),
            createdAt = 1200L,
            readBy = mapOf("userA" to 1500L),
            mentionReadBy = emptyMap()
        )

        // Simply having readBy does NOT clear unread mentions
        val beforeUserA = ChatPolicies.computeUnreadMentionsBreakdown(listOf(allMentionMsg, directMentionMsg), "userA", nowMillis = 2000L)
        assertEquals(1 to 1, beforeUserA)

        val beforeUserB = ChatPolicies.computeUnreadMentionsBreakdown(listOf(allMentionMsg, directMentionMsg), "userB", nowMillis = 2000L)
        assertEquals(0 to 1, beforeUserB)

        // User A views m1 (@all) -> cleared ONLY for User A, User B STILL sees @all pending
        val afterUserAViewedAll = allMentionMsg.copy(mentionReadBy = mapOf("userA" to 2100L))
        val afterViewA = ChatPolicies.computeUnreadMentionsBreakdown(listOf(afterUserAViewedAll, directMentionMsg), "userA", nowMillis = 2200L)
        assertEquals(1 to 0, afterViewA)

        val stillPendingForB = ChatPolicies.computeUnreadMentionsBreakdown(listOf(afterUserAViewedAll, directMentionMsg), "userB", nowMillis = 2200L)
        assertEquals(0 to 1, stillPendingForB)

        // Sender does not count self-@all as unread
        val senderCounts = ChatPolicies.computeUnreadMentionsBreakdown(listOf(allMentionMsg, directMentionMsg), "admin1", nowMillis = 2200L)
        assertEquals(0 to 0, senderCounts)
    }

    @Test
    fun `message character limit counts unicode emojis cleanly and blocks overflow`() {
        val exactLimit = "a".repeat(ChatPolicies.MAX_MESSAGE_LENGTH - 1) + "\uD83D\uDE00"
        assertEquals(ChatPolicies.MAX_MESSAGE_LENGTH, ChatPolicies.messageCharCount(exactLimit))
        assertNull(ChatPolicies.validateMessageTextLength(exactLimit))

        val overLimit = exactLimit + "x"
        assertEquals(ChatPolicies.MAX_MESSAGE_LENGTH + 1, ChatPolicies.messageCharCount(overLimit))
        assertNotNull(ChatPolicies.validateMessageTextLength(overLimit))
    }

    @Test
    fun `wallpaper catalog resolves default, solids, presets, gradients and contrasting chip colors`() {
        assertNull(ChatWallpaperCatalog.resolveForPrefs(ChatUserPrefs()))

        val darkSolidPrefs = ChatUserPrefs(
            wallpaperType = ChatWallpaperType.SOLID_COLOR.name,
            wallpaperValue = "solid_midnight"
        )
        val resolvedDark = ChatWallpaperCatalog.resolveForPrefs(darkSolidPrefs)
        assertNotNull(resolvedDark)
        assertTrue(resolvedDark!!.isDarkBackdrop)

        val lightGradPrefs = ChatUserPrefs(
            wallpaperType = ChatWallpaperType.GRADIENT.name,
            wallpaperValue = "grad_sunrise_v"
        )
        val resolvedLight = ChatWallpaperCatalog.resolveForPrefs(lightGradPrefs)
        assertNotNull(resolvedLight)
        assertFalse(resolvedLight!!.isDarkBackdrop)

        val (_, darkText) = ChatWallpaperCatalog.readableChipColors(resolvedDark, fallbackDarkTheme = false)
        val (_, lightText) = ChatWallpaperCatalog.readableChipColors(resolvedLight, fallbackDarkTheme = true)
        assertFalse(darkText == lightText)
    }

    @Test
    fun `online document parser classifies PDFs, Office files, cloud hosts and rejects unsafe schemes`() {
        val pdfPrev = ChatOnlineLinkParser.buildFallbackPreview("https://clinica.example.org/docs/Receta%20Mensual.pdf?token=1")
        assertNotNull(pdfPrev)
        assertEquals("PDF", pdfPrev!!.badgeLabel)
        assertEquals("Receta Mensual.pdf", pdfPrev.title)
        assertEquals(ChatMessageType.FILE, pdfPrev.kind)

        val drivePrev = ChatOnlineLinkParser.detectFirstDocumentOrCloudLink(
            "Te comparto los resultados aquí https://drive.google.com/file/d/123456/view por favor revisa"
        )
        assertNotNull(drivePrev)
        assertEquals("Google Drive", drivePrev!!.badgeLabel)

        val htmlMeta = ChatOnlineLinkParser.extractHtmlMetadata(
            """<html><head><title>Respaldo</title><meta property="og:title" content="Informe Neurológico" /><meta property="og:image" content="https://cdn.example.org/thumb.png" /><meta property="og:description" content="Consulta enero" /></head></html>"""
        )
        assertEquals("Informe Neurológico", htmlMeta.first)
        assertEquals("Consulta enero", htmlMeta.second)
        assertEquals("https://cdn.example.org/thumb.png", htmlMeta.third)

        assertNull(ChatOnlineLinkParser.buildFallbackPreview("http://clinica.example.org/Receta.pdf"))
        assertNull(ChatOnlineLinkParser.buildFallbackPreview("https://192.168.0.10/Receta.pdf"))
        assertNull(ChatOnlineLinkParser.buildFallbackPreview("https://example.org/malware.apk"))
        assertNull(ChatOnlineLinkParser.buildFallbackPreview("data:application/pdf;base64,JVBERi0="))
    }

    @Test
    fun `multimedia categories keep Todos, Recientes and Favoritos strictly isolated across all 5 tabs`() {
        assertEquals(
            listOf("GIFs", "Stickers", "Imágenes", "Videos", "HTTP"),
            MediaPickerCategory.entries.map { it.label }
        )
        assertEquals(
            listOf("Todos", "Recientes", "Favoritos", "Packs"),
            MediaLibraryFilterSection.entries.map { it.label }
        )
        assertEquals(
            listOf("Todos", "Recientes", "Favoritos"),
            ChatMediaLibraryPolicy.sectionsFor(MediaPickerCategory.HTTP).map { it.label }
        )

        val gif = ChatMediaItem("g1", "Celebrate", "https://media.giphy.com/g1.gif", kind = ChatMessageType.GIF, source = "Giphy")
        val sticker = ChatMediaItem("s1", "Animo", "preset://avatar_toon_3", kind = ChatMessageType.STICKER, source = "MedFamily")
        val img = ChatMediaItem("i1", "Salud", "https://images.unsplash.com/photo-1", kind = ChatMessageType.IMAGE, source = "Unsplash")
        val video = ChatMediaItem("v1", "Fisioterapia Lumbar", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", kind = ChatMessageType.VIDEO, source = "YouTube")
        val httpDoc = ChatMediaItem("h1", "Receta.pdf", "https://clinica.example.org/Receta.pdf", kind = ChatMessageType.FILE, source = "PDF")

        var prefs = ChatMediaPreferences()
        listOf(gif, sticker, img, video, httpDoc).forEachIndexed { idx, item ->
            prefs = ChatMediaLibraryPolicy.recordUsed(prefs, item, nowMillis = (idx + 1) * 1000L)
            prefs = ChatMediaLibraryPolicy.toggleFavorite(prefs, item, nowMillis = (idx + 1) * 2000L).first
        }

        // Adding 30 GIFs does NOT evict Stickers, Images, Videos, or HTTP recents!
        for (i in 1..30) {
            prefs = ChatMediaLibraryPolicy.recordUsed(
                prefs,
                ChatMediaItem("extra_g_$i", "Extra $i", "https://media.tenor.com/extra_$i.gif", kind = ChatMessageType.GIF),
                nowMillis = 100_000L + i
            )
        }

        assertEquals(listOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), ChatMediaLibraryPolicy.filterCategoryItems(prefs.recents, MediaPickerCategory.VIDEOS).map { it.url })
        assertEquals(listOf("https://clinica.example.org/Receta.pdf"), ChatMediaLibraryPolicy.filterCategoryItems(prefs.favorites, MediaPickerCategory.HTTP).map { it.url })
        assertEquals(listOf("preset://avatar_toon_3"), ChatMediaLibraryPolicy.filterCategoryItems(prefs.recents, MediaPickerCategory.STICKERS).map { it.url })
        assertEquals(listOf("https://images.unsplash.com/photo-1"), ChatMediaLibraryPolicy.filterCategoryItems(prefs.favorites, MediaPickerCategory.IMAGES).map { it.url })
        // Search query respects selected category
        assertTrue(ChatMediaLibraryPolicy.filterCategoryItems(prefs.recents, MediaPickerCategory.VIDEOS, query = "lumbar").size == 1)
        assertTrue(ChatMediaLibraryPolicy.filterCategoryItems(prefs.recents, MediaPickerCategory.VIDEOS, query = "receta").isEmpty())

        // Video extraction from existing chat messages (explicit VIDEO + FILE .mp4 + TEXT YouTube link) while excluding HTTP docs
        val msgs = listOf(
            ChatMessage(messageId = "m1", type = ChatMessageType.VIDEO.name, mediaUrl = "https://cdn.example.org/rehab.mp4", mediaTitle = "Ejercicio 1", createdAt = 10L),
            ChatMessage(messageId = "m2", type = ChatMessageType.TEXT.name, text = "Revisa https://youtu.be/abcDEF12345", createdAt = 20L),
            ChatMessage(messageId = "m3", type = ChatMessageType.FILE.name, mediaUrl = "https://drive.google.com/file/d/xyz/view", mediaTitle = "Analitica.pdf", createdAt = 30L)
        )
        val extractedVideos = ChatMediaLibraryPolicy.extractChatItemsForCategory(msgs, MediaPickerCategory.VIDEOS)
        assertEquals(2, extractedVideos.size)
        val extractedHttp = ChatMediaLibraryPolicy.extractChatItemsForCategory(msgs, MediaPickerCategory.HTTP)
        assertEquals(listOf("https://drive.google.com/file/d/xyz/view"), extractedHttp.map { it.url })
    }

    @Test
    fun `detectFirstWebLink detects https websites and skips videos or unsafe urls`() {
        val article = ChatOnlineLinkParser.detectFirstWebLink("Lee esta guía médica: https://www.who.int/es/news-room/fact-sheets")
        assertNotNull(article)
        assertEquals("who.int", article?.host)
        assertFalse(article!!.isExplicitDocumentOrCloud)

        val videoOnly = ChatOnlineLinkParser.detectFirstWebLink("Mira este video https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertNull(videoOnly)

        val insecure = ChatOnlineLinkParser.detectFirstWebLink("No seguro http://example.com ni https://192.168.0.10/test ni https://evil.com/app.apk")
        assertNull(insecure)
    }

    @Test
    fun `parseRichHtmlMetadata extracts OG Twitter tags, decodes entities, resolves relative HTTPS thumbnails, and blocks unsafe images`() {
        val ogHtml = """
            <html>
              <head>
                <meta property="og:title" content="Gu&iacute;a de &amp; Prevenci&oacute;n Médica &#39;MedFamily&#39;" />
                <meta property="og:description" content="Recomendaciones oficiales para cuidado familiar." />
                <meta property="og:image" content="/assets/cover.jpg?w=800&amp;q=80" />
                <meta property="og:site_name" content="MedlinePlus" />
              </head>
            </html>
        """.trimIndent()
        val ogMeta = ChatOnlineLinkParser.parseRichHtmlMetadata(ogHtml, "https://medlineplus.gov/spanish/article.html")
        assertEquals("MedlinePlus", ogMeta.siteName)
        assertTrue(ogMeta.title.contains("Prevención") || ogMeta.title.contains("Prevenci&oacute;n"))
        assertTrue(ogMeta.title.contains("'MedFamily'"))
        assertEquals("Recomendaciones oficiales para cuidado familiar.", ogMeta.description)
        assertEquals("https://medlineplus.gov/assets/cover.jpg?w=800&q=80", ogMeta.thumbnailUrl)

        val twitterHtml = """
            <html><head>
              <meta name="twitter:title" content="Ficha Twitter Card" />
              <meta name="twitter:description" content="Resumen breve desde Twitter Card." />
              <meta name="twitter:image" content="//cdn.salud.org/thumb.png" />
            </head></html>
        """.trimIndent()
        val twitterMeta = ChatOnlineLinkParser.parseRichHtmlMetadata(twitterHtml, "https://salud.org/post")
        assertEquals("Ficha Twitter Card", twitterMeta.title)
        assertEquals("Resumen breve desde Twitter Card.", twitterMeta.description)
        assertEquals("https://cdn.salud.org/thumb.png", twitterMeta.thumbnailUrl)

        val unsafeThumbHtml = """
            <html><head>
              <meta property="og:title" content="Sitio con imagen insegura" />
              <meta property="og:image" content="http://insecure.example.com/img.jpg" />
            </head></html>
        """.trimIndent()
        val unsafeMeta = ChatOnlineLinkParser.parseRichHtmlMetadata(unsafeThumbHtml, "https://example.com/a")
        assertEquals("Sitio con imagen insegura", unsafeMeta.title)
        assertEquals("", unsafeMeta.thumbnailUrl)
    }

    @Test
    fun `buildRichPreviewFromHttp preserves partial metadata without inventing content and drops empty or blocked sites`() {
        val baseWeb = ChatOnlineLinkParser.detectFirstWebLink("https://www.salud.gob/articulo")!!

        // 1. Rich HTML does not prepend HTML Content-Length into description
        val richHtml = """
            <html><head>
              <meta property="og:title" content="Vacunación anual" />
              <meta property="og:description" content="Calendario oficial vigente." />
              <meta property="og:image" content="https://www.salud.gob/img.jpg" />
              <meta property="og:site_name" content="Ministerio Salud" />
            </head></html>
        """.trimIndent()
        val richPreview = ChatOnlineLinkParser.buildRichPreviewFromHttp(
            base = baseWeb,
            responseCode = 200,
            contentType = "text/html; charset=utf-8",
            htmlBody = richHtml,
            contentLengthBytes = 32768L
        )
        assertNotNull(richPreview)
        assertEquals("Vacunación anual", richPreview?.title)
        assertEquals("Calendario oficial vigente.", richPreview?.description)
        assertEquals("Ministerio Salud", richPreview?.badgeLabel)
        assertEquals("https://www.salud.gob/img.jpg", richPreview?.thumbnailUrl)

        // 2. Partial metadata (title only, no description or thumbnail) keeps empty fields without fabricating
        val titleOnlyHtml = "<html><head><meta property='og:title' content='Solo Título Real' /></head></html>"
        val partialPreview = ChatOnlineLinkParser.buildRichPreviewFromHttp(
            base = baseWeb,
            responseCode = 200,
            contentType = "text/html",
            htmlBody = titleOnlyHtml,
            contentLengthBytes = 8192L
        )
        assertNotNull(partialPreview)
        assertEquals("Solo Título Real", partialPreview?.title)
        assertEquals("", partialPreview?.description)
        assertEquals("", partialPreview?.thumbnailUrl)

        // 3. HTML without any metadata returns null even if Content-Length is present
        val emptyHtml = "<html><body>Sin metadatos</body></html>"
        assertNull(
            ChatOnlineLinkParser.buildRichPreviewFromHttp(
                base = baseWeb,
                responseCode = 200,
                contentType = "text/html",
                htmlBody = emptyHtml,
                contentLengthBytes = 4096L
            )
        )

        // 4. Blocked HTTP status (403 / 429) or Cloudflare challenge page returns null for ordinary websites
        assertNull(ChatOnlineLinkParser.buildRichPreviewFromHttp(base = baseWeb, responseCode = 403, contentType = "text/html"))
        assertNull(ChatOnlineLinkParser.buildRichPreviewFromHttp(base = baseWeb, responseCode = 429, contentType = "text/html"))
        assertNull(
            ChatOnlineLinkParser.buildRichPreviewFromHttp(
                base = baseWeb,
                responseCode = 200,
                contentType = "text/html",
                htmlBody = "<html><head><title>Just a moment...</title></head></html>"
            )
        )

        // 5. Explicit PDF / Drive documents preserve base preview even when HEAD/GET returns 403
        val pdfBase = ChatOnlineLinkParser.detectFirstWebLink("https://clinica.org/Receta_2026.pdf")!!
        val pdfFallback = ChatOnlineLinkParser.buildRichPreviewFromHttp(base = pdfBase, responseCode = 403, contentType = "")
        assertNotNull(pdfFallback)
        assertTrue(pdfFallback!!.isExplicitDocumentOrCloud)
        assertEquals("PDF", pdfFallback.badgeLabel)
    }

    @Test
    fun `fetchRichWebPreviewCached caches unsafe or invalid urls as Unavailable immediately`() = runBlocking {
        val res = ChatMediaService.fetchRichWebPreviewCached("http://insecure.example.org/test")
        assertTrue(res is LinkPreviewCacheEntry.Unavailable)
        val cached = ChatMediaService.getCachedRichWebPreview("http://insecure.example.org/test")
        assertNull(cached) // Unsafe URLs are rejected before inserting into cache
    }

    @Test
    fun `expanded offline wallpaper catalog covers all categories and preserves existing ids`() {
        assertTrue(ChatWallpaperCatalog.allOptions.size >= 50)
        for (cat in WallpaperStyleCategory.entries) {
            val catOptions = ChatWallpaperCatalog.byCategory(cat)
            assertTrue("Category ${cat.label} should not be empty", catOptions.isNotEmpty())
        }
        val legacyIds = listOf(
            "preset_medical_pattern",
            "preset_nature_leaves",
            "preset_landscape_dusk",
            "preset_abstract_waves",
            "preset_minimal_dots",
            "preset_family_care",
            "solid_white",
            "solid_black",
            "grad_sunrise_v",
            "grad_night_v"
        )
        legacyIds.forEach { legacyId ->
            assertNotNull("Legacy wallpaper $legacyId must remain resolvable", ChatWallpaperCatalog.findById(legacyId))
        }

        val techResults = ChatWallpaperCatalog.searchLocal(WallpaperStyleCategory.TECHNOLOGY, "circuit")
        assertTrue(techResults.any { it.id == "tech_circuit_blue" })

        // Locales vs En línea separation: solid colors and gradients live inside Locales only
        val localSolids = ChatWallpaperCatalog.searchLocalBySection(LocalWallpaperSection.SOLID_COLORS)
        val localGradients = ChatWallpaperCatalog.searchLocalBySection(LocalWallpaperSection.GRADIENTS)
        val localPresets = ChatWallpaperCatalog.searchLocalBySection(LocalWallpaperSection.PRESET_IMAGES)
        assertEquals(ChatWallpaperCatalog.solidColors.size, localSolids.size)
        assertTrue(localSolids.all { it.type == ChatWallpaperType.SOLID_COLOR })
        assertEquals(ChatWallpaperCatalog.gradients.size, localGradients.size)
        assertTrue(localGradients.all { it.type == ChatWallpaperType.GRADIENT })
        assertEquals(ChatWallpaperCatalog.presetImages.size, localPresets.size)
        assertTrue(localPresets.all { it.type == ChatWallpaperType.PRESET_IMAGE })

        assertFalse(WallpaperStyleCategory.COLORS in ChatWallpaperCatalog.onlineCategories)
        assertFalse(WallpaperStyleCategory.GRADIENTS in ChatWallpaperCatalog.onlineCategories)
        assertEquals(7, ChatWallpaperCatalog.onlineCategories.size)

        val safeRemote = ChatUserPrefs(
            wallpaperType = ChatWallpaperType.REMOTE_IMAGE.name,
            wallpaperValue = "https://live.staticflickr.com/8063/8176058257_0dd10eacd4_b.jpg",
            wallpaperThumbnailUrl = "https://api.openverse.org/v1/images/sample/thumb/",
            wallpaperTitle = "Bosque nocturno",
            wallpaperAuthor = "David Fallas",
            wallpaperLicense = "CC0 1.0",
            wallpaperSource = "Openverse",
            wallpaperLandingUrl = "https://wordpress.org/photos/photo/sample"
        )
        val resolvedRemote = ChatWallpaperCatalog.resolveForPrefs(safeRemote)
        assertNotNull(resolvedRemote)
        assertEquals(ChatWallpaperType.REMOTE_IMAGE, resolvedRemote?.type)
        assertEquals("David Fallas", resolvedRemote?.author)
        assertEquals("CC0 1.0", resolvedRemote?.licenseLabel)

        val unsafeRemote = safeRemote.copy(wallpaperValue = "http://insecure.example.com/bg.jpg")
        assertNull(ChatWallpaperCatalog.resolveForPrefs(unsafeRemote))
    }

    @Test
    fun `remote wallpaper parser handles Openverse and Wikimedia attribution, safety filters, and pagination`() {
        val openverseJson = """
            {
              "page": 1,
              "page_count": 4,
              "results": [
                {
                  "id": "valid-1",
                  "title": "Bosque verde nublado",
                  "url": "https://cdn.example.org/forest_full.jpg",
                  "thumbnail": "https://api.openverse.org/v1/images/valid-1/thumb/",
                  "creator": "Elena Gómez",
                  "license": "by",
                  "license_version": "4.0",
                  "foreign_landing_url": "https://example.org/photo/valid-1",
                  "width": 1200,
                  "height": 1800,
                  "mature": false
                },
                {
                  "id": "mature-skip",
                  "title": "Contenido filtrado",
                  "url": "https://cdn.example.org/mature.jpg",
                  "width": 1200,
                  "height": 1800,
                  "mature": true
                },
                {
                  "id": "tiny-skip",
                  "title": "Miniatura pequeña",
                  "url": "https://cdn.example.org/tiny.jpg",
                  "width": 200,
                  "height": 200,
                  "mature": false
                },
                {
                  "id": "svg-skip",
                  "title": "Vector SVG",
                  "url": "https://cdn.example.org/icon.svg",
                  "width": 1000,
                  "height": 1000,
                  "mature": false
                }
              ]
            }
        """.trimIndent()

        val ovPage = ChatWallpaperRemoteService.parseOpenversePage(openverseJson, WallpaperStyleCategory.NATURE, page = 1)
        assertTrue(ovPage.hasMore)
        assertEquals("Openverse", ovPage.providerName)
        assertEquals(1, ovPage.items.size)
        val ovItem = ovPage.items.first()
        assertEquals("https://cdn.example.org/forest_full.jpg", ovItem.remoteImageUrl)
        assertEquals("https://api.openverse.org/v1/images/valid-1/thumb/", ovItem.remoteThumbnailUrl)
        assertEquals("Elena Gómez", ovItem.author)
        assertEquals("CC BY 4.0", ovItem.licenseLabel)
        assertEquals("https://example.org/photo/valid-1", ovItem.sourceLandingUrl)

        val wikimediaJson = """
            {
              "continue": { "gsroffset": 12 },
              "query": {
                "pages": {
                  "1001": {
                    "title": "File:Alpine_Sunrise_Peak.jpg",
                    "imageinfo": [
                      {
                        "mime": "image/jpeg",
                        "size": 950000,
                        "width": 2400,
                        "height": 1600,
                        "url": "https://upload.wikimedia.org/wikipedia/commons/orig.jpg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/1080px-orig.jpg",
                        "descriptionurl": "https://commons.wikimedia.org/wiki/File:Alpine_Sunrise_Peak.jpg",
                        "extmetadata": {
                          "Artist": { "value": "<a href='https://commons.wikimedia.org'>Carlos Ruiz</a>" },
                          "LicenseShortName": { "value": "CC BY-SA 4.0" }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val wmPage = ChatWallpaperRemoteService.parseWikimediaPage(wikimediaJson, WallpaperStyleCategory.LANDSCAPES, page = 1)
        assertTrue(wmPage.hasMore)
        assertEquals("Wikimedia Commons", wmPage.providerName)
        assertEquals(1, wmPage.items.size)
        val wmItem = wmPage.items.first()
        assertEquals("Alpine Sunrise Peak", wmItem.title)
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/thumb/1080px-orig.jpg", wmItem.remoteImageUrl)
        assertEquals("Carlos Ruiz", wmItem.author)
        assertEquals("CC BY-SA 4.0", wmItem.licenseLabel)

        val serialized = ChatWallpaperRemoteService.serializeUnifiedCachePayload(wmPage)
        val restored = ChatWallpaperRemoteService.parseUnifiedCachePayload(serialized, WallpaperStyleCategory.LANDSCAPES, page = 1)
        assertNotNull(restored)
        assertTrue(restored!!.fromCache)
        assertTrue(restored.hasMore)
        assertEquals(wmItem.remoteImageUrl, restored.items.first().remoteImageUrl)
        assertEquals(wmItem.author, restored.items.first().author)
    }
}
