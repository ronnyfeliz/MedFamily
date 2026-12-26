package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMediaSearchAndBilingualTest {

    @Test
    fun bilingualQueryHelper_normalizesAccentsAndExpandsSpanishTerms() {
        assertEquals("corazon", ChatMediaLibraryPolicy.normalizeSearchText("  Corazón "))
        assertEquals("medicacion", ChatMediaLibraryPolicy.normalizeSearchText("Medicación"))

        val happyTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms("feliz", "celebration")
        assertTrue(happyTerms.contains("feliz"))
        assertTrue(happyTerms.contains("happy"))

        val heartTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms("Corazón", "heart")
        assertTrue(heartTerms.contains("Corazón"))
        assertTrue(heartTerms.contains("heart"))

        val exerciseTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms("ejercicios", "exercise")
        assertTrue(exerciseTerms.contains("exercise"))

        val blankTerms = ChatMediaLibraryPolicy.buildBilingualSearchTerms("   ", "celebration")
        assertEquals(listOf("celebration"), blankTerms)
    }

    @Test
    fun filterCategoryItems_preservesRemoteItemsWhenApplyQueryFilterIsFalse() {
        val remoteGifs = listOf(
            ChatMediaItem(
                id = "ov_1",
                title = "Cute puppy jumping",
                url = "https://upload.wikimedia.org/wikipedia/commons/a/a1/Puppy.gif",
                thumbnailUrl = "https://api.openverse.org/v1/images/1/thumb/",
                kind = ChatMessageType.GIF,
                source = "Openverse"
            ),
            ChatMediaItem(
                id = "wm_2",
                title = "Joyful animation",
                url = "https://upload.wikimedia.org/wikipedia/commons/b/b2/Joyful.gif",
                thumbnailUrl = "https://upload.wikimedia.org/wikipedia/commons/b/b2/Joyful.gif",
                kind = ChatMessageType.GIF,
                source = "Wikimedia Commons"
            )
        )

        // Bug histórico: filtrar localmente por "perro" eliminaba los resultados en inglés devueltos por la API
        val brokenWithLocalFilter = ChatMediaLibraryPolicy.filterCategoryItems(
            items = remoteGifs,
            category = MediaPickerCategory.GIFS,
            query = "perro",
            applyQueryFilter = true
        )
        assertTrue(brokenWithLocalFilter.isEmpty())

        // Comportamiento corregido: preservar los resultados remotos para "Todos"
        val preserved = ChatMediaLibraryPolicy.filterCategoryItems(
            items = remoteGifs,
            category = MediaPickerCategory.GIFS,
            query = "perro",
            applyQueryFilter = false
        )
        assertEquals(2, preserved.size)
    }

    @Test
    fun httpExtractionAndFilter_matchesUrlTitleDomainAndMetadataIgnoringAccents() {
        val messages = listOf(
            ChatMessage(
                messageId = "m_doc",
                type = ChatMessageType.FILE.name,
                mediaUrl = "https://clinica.example.org/docs/guia_terapia.pdf",
                mediaTitle = "Guía de medicación diaria",
                senderName = "Dra. Martínez",
                text = "Revisar indicaciones antes de dormir",
                createdAt = 1000L
            ),
            ChatMessage(
                messageId = "m_txt_link",
                type = ChatMessageType.TEXT.name,
                text = "Subí el análisis a https://drive.google.com/file/d/abc123/view",
                senderName = "Carlos",
                linkPreviewTitle = "Resultados de laboratorio",
                createdAt = 2000L
            )
        )

        val extracted = ChatMediaLibraryPolicy.extractChatItemsForCategory(messages, MediaPickerCategory.HTTP)
        assertEquals(2, extracted.size)

        // Búsqueda sin tildes por título
        assertEquals(1, ChatMediaLibraryPolicy.filterCategoryItems(extracted, MediaPickerCategory.HTTP, "medicacion").size)
        // Búsqueda por dominio / host
        assertEquals(1, ChatMediaLibraryPolicy.filterCategoryItems(extracted, MediaPickerCategory.HTTP, "drive.google.com").size)
        // Búsqueda por metadatos (remitente / texto del mensaje)
        assertEquals(1, ChatMediaLibraryPolicy.filterCategoryItems(extracted, MediaPickerCategory.HTTP, "martinez dormir").size)
        // Búsqueda inexistente
        assertTrue(ChatMediaLibraryPolicy.filterCategoryItems(extracted, MediaPickerCategory.HTTP, "inexistente_xyz").isEmpty())
    }

    @Test
    fun urlValidator_acceptsOpenMojiAndOpenverseTrustedCdnUrls() {
        val openMojiUrl = "https://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@15.1.0/color/618x618/2764.png"
        val openverseRawpixelUrl = "https://images.rawpixel.com/image_png_1300/sample_sticker_no_ext"
        val badUrl = "http://cdn.jsdelivr.net/gh/hfg-gmuend/openmoji@15.1.0/color/618x618/2764.png"

        assertTrue(ChatUrlValidator.validateMediaUrl(openMojiUrl, allowGif = true).isSuccess)
        assertTrue(ChatUrlValidator.validateMediaUrl(openverseRawpixelUrl, allowGif = true).isSuccess)
        assertFalse(ChatUrlValidator.validateMediaUrl(badUrl, allowGif = true).isSuccess)
    }
}
