package com.feliz.medfamilia.util

import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.components.medicationTypeIconRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttributionRegistryTest {

    @Test
    fun `every AttributionCategory has registered entries and valid HTTPS links`() {
        AttributionCategory.entries.forEach { category ->
            val items = AttributionRegistry.byCategory(category)
            assertTrue("Category $category should not be empty", items.isNotEmpty())
            items.forEach { item ->
                if (item.sourceUrl.isNotBlank()) {
                    assertTrue(
                        "Invalid sourceUrl on ${item.id}: ${item.sourceUrl}",
                        item.sourceUrl.startsWith("https://")
                    )
                }
                if (item.licenseUrl.isNotBlank()) {
                    assertTrue(
                        "Invalid licenseUrl on ${item.id}: ${item.licenseUrl}",
                        item.licenseUrl.startsWith("https://")
                    )
                }
            }
        }
    }

    @Test
    fun `raw audio resources verify chat message CC BY 4_0 sound and keep 7 legacy sounds pending`() {
        val rawSounds = AttributionRegistry.bundledRawAudioItems()
        assertEquals(8, rawSounds.size)

        val chatSound = rawSounds.firstOrNull { it.id == "snd_chat_message" }
        assertTrue(chatSound != null)
        assertFalse(chatSound!!.isPendingSpecification)
        assertEquals(AttributionOrigin.THIRD_PARTY_VERIFIED, chatSound.origin)
        assertTrue(chatSound.licenseType.contains("CC BY 4.0"))
        assertEquals("https://freesound.org/people/zenosounds/sounds/885455/", chatSound.sourceUrl)
        assertEquals("https://creativecommons.org/licenses/by/4.0/", chatSound.licenseUrl)

        val legacySounds = rawSounds.filterNot { it.id == "snd_chat_message" }
        assertEquals(7, legacySounds.size)
        assertTrue(legacySounds.all { it.isPendingSpecification })
        assertTrue(legacySounds.all { it.origin == AttributionOrigin.THIRD_PARTY_PENDING })
        assertTrue(legacySounds.all { it.author.contains("pendiente de especificación", ignoreCase = true) })

        val aospDefaults = AttributionRegistry.byCategory(AttributionCategory.SYSTEM_SOUNDS)
            .firstOrNull { it.origin == AttributionOrigin.ANDROID_SYSTEM }
        assertTrue(aospDefaults != null)
        assertTrue(aospDefaults!!.author.contains("Android Open Source Project"))
        assertFalse(aospDefaults.isPendingSpecification)
    }

    @Test
    fun `medication illustrations attribute Fluent UI Emoji 3D MIT and offline Health Icons CC0`() {
        val illus = AttributionRegistry.byCategory(AttributionCategory.MEDICATION_ILLUSTRATIONS)
        assertEquals(2, illus.size)
        assertTrue(
            illus.any {
                it.id == "illus_fluent_emoji_3d" &&
                    it.licenseType.contains("MIT") &&
                    it.sourceUrl == MedicationIconCatalog.FLUENT_EMOJI_REPO_URL &&
                    it.licenseUrl == MedicationIconCatalog.FLUENT_EMOJI_LICENSE_URL
            }
        )
        assertTrue(
            illus.any {
                it.licenseType.contains("CC0 1.0") &&
                    it.sourceUrl == "https://healthicons.org/"
            }
        )
    }

    @Test
    fun `graphic resources verify alohe avatars MIT license and keep jpg files separate`() {
        val graphics = AttributionRegistry.byCategory(AttributionCategory.GRAPHIC_RESOURCES)
        val alohe = graphics.firstOrNull { it.id == "gfx_avatars_alohe" }
        assertTrue(alohe != null)
        assertTrue(alohe!!.licenseType.contains("MIT", ignoreCase = true))
        assertEquals("https://github.com/alohe/avatars", alohe.sourceUrl)
        assertEquals("https://raw.githubusercontent.com/alohe/avatars/main/LICENCE", alohe.licenseUrl)
        assertFalse(alohe.isPendingSpecification)

        val jpgPending = graphics.firstOrNull { it.id == "gfx_avatars_jpg_pending" }
        assertTrue(jpgPending != null)
        assertTrue(jpgPending!!.isPendingSpecification)
        assertEquals(AttributionOrigin.THIRD_PARTY_PENDING, jpgPending.origin)
    }

    @Test
    fun `libraries include Coil and Firebase with Apache 2_0 attribution`() {
        val libs = AttributionRegistry.byCategory(AttributionCategory.LIBRARIES_AND_TOOLS)
        assertTrue(libs.any { it.name.contains("Coil", ignoreCase = true) && it.licenseType.contains("Apache") })
        assertTrue(libs.any { it.name.contains("Firebase", ignoreCase = true) && it.licenseType.contains("Apache") })
        assertTrue(libs.any { it.name.contains("Jetpack Compose", ignoreCase = true) && it.licenseType.contains("Apache") })
    }

    @Test
    fun `MedicationIconCatalog restores exact 3D Fluent UI Emoji URLs per pharmaceutical presentation`() {
        assertEquals(12, MedicationIconCatalog.specs.size)
        assertEquals(9, MedicationIconCatalog.specs.map { it.iconAssetPath }.distinct().size)

        val expected = mapOf(
            "pastilla" to "Pill/3D/pill_3d.png",
            "tableta" to "Pill/3D/pill_3d.png",
            "capsula" to "Jar/3D/jar_3d.png",
            "jarabe" to "Test%20tube/3D/test_tube_3d.png",
            "gotas" to "Droplet/3D/droplet_3d.png",
            "polvo" to "Package/3D/package_3d.png",
            "sobre" to "Package/3D/package_3d.png",
            "inyeccion" to "Syringe/3D/syringe_3d.png",
            "crema" to "Lotion%20bottle/3D/lotion_bottle_3d.png",
            "inhalador" to "Medical%20symbol/3D/medical_symbol_3d.png",
            "spray" to "Medical%20symbol/3D/medical_symbol_3d.png",
            "supositorio" to "Adhesive%20bandage/3D/adhesive_bandage_3d.png",
            "parche" to "Adhesive%20bandage/3D/adhesive_bandage_3d.png",
            "otro" to "Adhesive%20bandage/3D/adhesive_bandage_3d.png"
        )
        expected.forEach { (form, suffix) ->
            val url = MedicationIconCatalog.resolveUrl(form)
            assertEquals("Unexpected 3D URL for $form", "${MedicationIconCatalog.FLUENT_EMOJI_BASE_URL}$suffix", url)
        }
    }

    @Test
    fun `medicationTypeIconRes maps pharmaceutical presentations to local CC0 drawables`() {
        assertEquals(R.drawable.med_icon_pastilla, medicationTypeIconRes("pastilla"))
        assertEquals(R.drawable.med_icon_pastilla, medicationTypeIconRes("tableta"))
        assertEquals(R.drawable.med_icon_capsula, medicationTypeIconRes("capsula"))
        assertEquals(R.drawable.med_icon_jarabe, medicationTypeIconRes("jarabe"))
        assertEquals(R.drawable.med_icon_gotas, medicationTypeIconRes("gotas"))
        assertEquals(R.drawable.med_icon_polvo, medicationTypeIconRes("polvo"))
        assertEquals(R.drawable.med_icon_polvo, medicationTypeIconRes("sobre"))
        assertEquals(R.drawable.med_icon_inyeccion, medicationTypeIconRes("inyeccion"))
        assertEquals(R.drawable.med_icon_crema, medicationTypeIconRes("crema"))
        assertEquals(R.drawable.med_icon_inhalador, medicationTypeIconRes("inhalador"))
        assertEquals(R.drawable.med_icon_inhalador, medicationTypeIconRes("spray"))
        assertEquals(R.drawable.med_icon_otros, medicationTypeIconRes("supositorio"))
        assertEquals(R.drawable.med_icon_otros, medicationTypeIconRes("parche"))
    }

    @Test
    fun `AttributionItem matchesQuery filters accurately across fields`() {
        val alohe = AttributionRegistry.items.first { it.id == "gfx_avatars_alohe" }
        assertTrue(alohe.matchesQuery("mit"))
        assertTrue(alohe.matchesQuery("alohe"))
        assertTrue(alohe.matchesQuery("avatar"))
        assertFalse(alohe.matchesQuery("sound_tomado"))
    }
}
