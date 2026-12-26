package com.feliz.medfamilia

import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.util.ChatMediaLibraryPolicy
import com.feliz.medfamilia.util.MediaLibraryFilterSection
import com.feliz.medfamilia.util.MediaPickerCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMediaPacksPolicyTest {

    private val stickerA = ChatMediaItem(
        id = "st1",
        title = "Abrazo",
        url = "preset://avatar_bluey_4",
        thumbnailUrl = "preset://avatar_bluey_4",
        kind = ChatMessageType.STICKER,
        source = "MedFamily"
    )
    private val stickerB = ChatMediaItem(
        id = "st2",
        title = "Saludo",
        url = "preset://avatar_memo_2",
        thumbnailUrl = "preset://avatar_memo_2",
        kind = ChatMessageType.STICKER,
        source = "MedFamily"
    )
    private val gifA = ChatMediaItem(
        id = "gif1",
        title = "Feliz",
        url = "https://example.com/happy.gif",
        thumbnailUrl = "https://example.com/happy.gif",
        kind = ChatMessageType.GIF,
        source = "GIPHY"
    )
    private val imgA = ChatMediaItem(
        id = "img1",
        title = "Familia",
        url = "https://example.com/family.jpg",
        thumbnailUrl = "https://example.com/family.jpg",
        kind = ChatMessageType.IMAGE,
        source = "Pexels"
    )
    private val videoA = ChatMediaItem(
        id = "vid1",
        title = "Video ejercicio",
        url = "https://example.com/exercise.mp4",
        thumbnailUrl = "https://example.com/exercise_thumb.jpg",
        kind = ChatMessageType.VIDEO,
        source = "Directo"
    )

    @Test
    fun sectionsExposePacksOnlyForSupportedCategories() {
        listOf(
            MediaPickerCategory.STICKERS,
            MediaPickerCategory.GIFS,
            MediaPickerCategory.IMAGES,
            MediaPickerCategory.VIDEOS
        ).forEach { cat ->
            assertTrue(ChatMediaLibraryPolicy.supportsPacks(cat))
            assertTrue(MediaLibraryFilterSection.PACKS in ChatMediaLibraryPolicy.sectionsFor(cat))
        }
        assertFalse(ChatMediaLibraryPolicy.supportsPacks(MediaPickerCategory.HTTP))
        assertFalse(MediaLibraryFilterSection.PACKS in ChatMediaLibraryPolicy.sectionsFor(MediaPickerCategory.HTTP))
    }

    @Test
    fun createRenameAndDeletePackAcrossFourCategoriesPreservingFavorites() {
        var prefs = ChatMediaPreferences(
            favorites = listOf(stickerA, gifA, imgA, videoA),
            recents = listOf(stickerB)
        )

        val (p1, rSticker) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.STICKERS, "Saludos", stickerA, nowMillis = 100L, packId = "p_st")
        val (p2, rGif) = ChatMediaLibraryPolicy.createPack(p1, MediaPickerCategory.GIFS, "Risas", gifA, nowMillis = 101L, packId = "p_gif")
        val (p3, rImg) = ChatMediaLibraryPolicy.createPack(p2, MediaPickerCategory.IMAGES, "Hogar", imgA, nowMillis = 102L, packId = "p_img")
        val (p4, rVid) = ChatMediaLibraryPolicy.createPack(p3, MediaPickerCategory.VIDEOS, "Terapias", videoA, nowMillis = 103L, packId = "p_vid")
        prefs = p4

        assertTrue(rSticker.isSuccess && rGif.isSuccess && rImg.isSuccess && rVid.isSuccess)
        assertEquals(1, ChatMediaLibraryPolicy.packsForCategory(prefs, MediaPickerCategory.STICKERS).size)
        assertEquals(1, ChatMediaLibraryPolicy.packsForCategory(prefs, MediaPickerCategory.GIFS).size)
        assertEquals(1, ChatMediaLibraryPolicy.packsForCategory(prefs, MediaPickerCategory.IMAGES).size)
        assertEquals(1, ChatMediaLibraryPolicy.packsForCategory(prefs, MediaPickerCategory.VIDEOS).size)

        // Renombrar pack
        val (renamedPrefs, renameRes) = ChatMediaLibraryPolicy.renamePack(prefs, "p_st", "Saludos diarios", nowMillis = 104L)
        assertTrue(renameRes.isSuccess)
        assertEquals("Saludos diarios", ChatMediaLibraryPolicy.packsForCategory(renamedPrefs, MediaPickerCategory.STICKERS).first().name)

        // Eliminar pack no elimina favoritos ni recientes
        val (afterDelete, deleted) = ChatMediaLibraryPolicy.deletePack(renamedPrefs, "p_st", nowMillis = 105L)
        assertTrue(deleted)
        assertTrue(ChatMediaLibraryPolicy.packsForCategory(afterDelete, MediaPickerCategory.STICKERS).isEmpty())
        assertEquals(4, afterDelete.favorites.size)
        assertEquals(1, afterDelete.recents.size)
        assertTrue(ChatMediaLibraryPolicy.isFavorite(afterDelete, stickerA.url))
    }

    @Test
    fun itemCanBelongToMultiplePacksWithoutDuplicatesOrCrossCategoryMixing() {
        var prefs = ChatMediaPreferences()
        val (p1, _) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.STICKERS, "Pack Uno", packId = "s1", nowMillis = 1L)
        val (p2, _) = ChatMediaLibraryPolicy.createPack(p1, MediaPickerCategory.STICKERS, "Pack Dos", packId = "s2", nowMillis = 2L)
        val (p3, _) = ChatMediaLibraryPolicy.createPack(p2, MediaPickerCategory.GIFS, "GIFs Pack", packId = "g1", nowMillis = 3L)
        prefs = p3

        // Agregar mismo sticker a ambos packs de Stickers
        val (multiPrefs, multiRes) = ChatMediaLibraryPolicy.setItemPackMemberships(
            prefs = prefs,
            item = stickerA,
            selectedPackIds = setOf("s1", "s2", "g1"), // g1 debe ignorarse porque es GIFs
            nowMillis = 4L
        )
        assertTrue(multiRes.isSuccess)
        assertEquals(2, ChatMediaLibraryPolicy.packsContainingItem(multiPrefs, MediaPickerCategory.STICKERS, stickerA.url).size)
        assertTrue(multiPrefs.packs.first { it.packId == "g1" }.items.isEmpty())

        // Re-agregar no duplica dentro del mismo pack
        val (dupPrefs, dupRes) = ChatMediaLibraryPolicy.addItemToPack(multiPrefs, "s1", stickerA, nowMillis = 5L)
        assertTrue(dupRes.isSuccess)
        assertEquals(1, dupPrefs.packs.first { it.packId == "s1" }.items.size)

        // Mezcla explícita de categorías se rechaza
        val (_, mixRes) = ChatMediaLibraryPolicy.addItemToPack(dupPrefs, "g1", stickerA, nowMillis = 6L)
        assertTrue(mixRes.isFailure)

        // Quitar solo de un pack conserva el otro
        val (afterRemove, removed) = ChatMediaLibraryPolicy.removeItemFromPack(dupPrefs, "s1", stickerA.url, nowMillis = 7L)
        assertTrue(removed)
        assertEquals(0, afterRemove.packs.first { it.packId == "s1" }.items.size)
        assertEquals(1, afterRemove.packs.first { it.packId == "s2" }.items.size)
    }

    @Test
    fun validatesEmptyAndDuplicatePackNamesPerCategory() {
        var prefs = ChatMediaPreferences()
        val (_, blankRes) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.STICKERS, "   ")
        assertTrue(blankRes.isFailure)

        val (p1, okRes) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.STICKERS, "Favoritos")
        assertTrue(okRes.isSuccess)
        prefs = p1

        // Duplicado en misma categoría (case-insensitive) se rechaza
        val (_, dupSameCat) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.STICKERS, "favoritos")
        assertTrue(dupSameCat.isFailure)

        // Mismo nombre en distinta categoría SÍ se permite
        val (_, sameNameOtherCat) = ChatMediaLibraryPolicy.createPack(prefs, MediaPickerCategory.GIFS, "Favoritos")
        assertTrue(sameNameOtherCat.isSuccess)
    }
}
