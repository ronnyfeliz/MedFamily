package com.feliz.medfamilia.util

/**
 * Especificación pura de un tipo ilustrativo de medicamento para vistas, selectores y créditos.
 */
data class MedicationIconSpec(
    val categoryKey: String,
    val displayLabel: String,
    val keywords: List<String>,
    val iconAssetPath: String
) {
    val iconUrl: String
        get() = "${MedicationIconCatalog.FLUENT_EMOJI_BASE_URL}$iconAssetPath"
}

/**
 * Catálogo central de ilustraciones de medicamentos restaurado a Microsoft Fluent UI Emoji 3D (MIT),
 * manteniendo respaldo local offline en [res/drawable-nodpi/med_icon_*.png] (Health Icons, CC0 1.0).
 * Fuente única compartida entre [com.feliz.medfamilia.ui.components.MedicationTypeIcon] y [AttributionRegistry].
 */
object MedicationIconCatalog {
    const val FLUENT_EMOJI_BASE_URL =
        "https://raw.githubusercontent.com/microsoft/fluentui-emoji/main/assets/"
    const val FLUENT_EMOJI_REPO_URL = "https://github.com/microsoft/fluentui-emoji"
    const val FLUENT_EMOJI_LICENSE_URL =
        "https://raw.githubusercontent.com/microsoft/fluentui-emoji/main/LICENSE"

    const val HEALTH_ICONS_REPO_URL = "https://github.com/resolvetosavelives/healthicons"
    const val HEALTH_ICONS_LICENSE_URL =
        "https://raw.githubusercontent.com/resolvetosavelives/healthicons/main/LICENSE"

    const val CATEGORY_PASTILLA = "pastilla"
    const val CATEGORY_CAPSULA = "capsula"
    const val CATEGORY_JARABE = "jarabe"
    const val CATEGORY_GOTAS = "gotas"
    const val CATEGORY_POLVO = "polvo"
    const val CATEGORY_INYECCION = "inyeccion"
    const val CATEGORY_CREMA = "crema"
    const val CATEGORY_INHALADOR = "inhalador"
    const val CATEGORY_SPRAY = "spray"
    const val CATEGORY_SUPOSITORIO = "supositorio"
    const val CATEGORY_PARCHE = "parche"
    const val CATEGORY_OTRO = "otro"

    val specs: List<MedicationIconSpec> = listOf(
        MedicationIconSpec(
            categoryKey = CATEGORY_PASTILLA,
            displayLabel = "Pastillas / Tabletas",
            keywords = listOf("pastilla", "tableta", "comprimido", "comp", "gragea", "sublingual"),
            iconAssetPath = "Pill/3D/pill_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_CAPSULA,
            displayLabel = "Cápsulas",
            keywords = listOf("capsula", "cápsula"),
            iconAssetPath = "Jar/3D/jar_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_JARABE,
            displayLabel = "Jarabes / Líquidos",
            keywords = listOf("jarabe", "liquid", "líquido", "solucion", "solución", "suspension", "suspensión", "bucal"),
            iconAssetPath = "Test%20tube/3D/test_tube_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_GOTAS,
            displayLabel = "Gotas / Colirio",
            keywords = listOf("gota", "colirio", "otic", "ótic", "oftalm", "oftálm"),
            iconAssetPath = "Droplet/3D/droplet_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_POLVO,
            displayLabel = "Sobres / Polvos",
            keywords = listOf("polvo", "sobre"),
            iconAssetPath = "Package/3D/package_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_INYECCION,
            displayLabel = "Inyecciones / Ampollas",
            keywords = listOf("inyecci", "inyectab", "jering", "ampolla", "vial"),
            iconAssetPath = "Syringe/3D/syringe_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_CREMA,
            displayLabel = "Cremas / Pomadas",
            keywords = listOf("crema", "pomada", "gel", "unguento", "ungüento", "locion", "loción"),
            iconAssetPath = "Lotion%20bottle/3D/lotion_bottle_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_INHALADOR,
            displayLabel = "Inhaladores / Aerosoles",
            keywords = listOf("inhalador", "aerosol", "nebuliz", "puf"),
            iconAssetPath = "Medical%20symbol/3D/medical_symbol_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_SPRAY,
            displayLabel = "Spray / Atomizador",
            keywords = listOf("spray", "nasal"),
            iconAssetPath = "Medical%20symbol/3D/medical_symbol_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_SUPOSITORIO,
            displayLabel = "Supositorios / Óvulos",
            keywords = listOf("supositorio", "ovulo", "óvulo", "enema", "rectal"),
            iconAssetPath = "Adhesive%20bandage/3D/adhesive_bandage_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_PARCHE,
            displayLabel = "Parches",
            keywords = listOf("parche", "transderm", "transdérm"),
            iconAssetPath = "Adhesive%20bandage/3D/adhesive_bandage_3d.png"
        ),
        MedicationIconSpec(
            categoryKey = CATEGORY_OTRO,
            displayLabel = "Otros medicamentos",
            keywords = listOf("otro", "kit", "dispositivo"),
            iconAssetPath = "Adhesive%20bandage/3D/adhesive_bandage_3d.png"
        )
    )

    /** Formas presentadas en formularios de creación/edición de medicamentos. */
    val selectorFormKeys: List<String> = listOf(
        "pastilla",
        "tableta",
        "capsula",
        "jarabe",
        "gotas",
        "polvo",
        "inyeccion",
        "crema",
        "inhalador",
        "spray",
        "supositorio",
        "parche",
        "otro"
    )

    val shoppingFormOptions: List<Pair<String, String>> = listOf(
        "pastilla" to "Pastillas",
        "tableta" to "Tabletas",
        "capsula" to "Cápsulas",
        "jarabe" to "Jarabe",
        "gotas" to "Gotas",
        "polvo" to "Sobres",
        "inyeccion" to "Inyección",
        "crema" to "Crema",
        "inhalador" to "Inhalador",
        "spray" to "Spray",
        "supositorio" to "Supositorio",
        "parche" to "Parche",
        "otro" to "Otro"
    )

    fun resolveSpec(tipo: String): MedicationIconSpec {
        val normalized = tipo.trim().lowercase()
        if (normalized.isBlank()) return specs.last()
        return specs.firstOrNull { spec ->
            spec.keywords.any { keyword -> normalized.contains(keyword) }
        } ?: specs.last()
    }

    fun resolveCategory(tipo: String): String = resolveSpec(tipo).categoryKey

    fun resolveUrl(tipo: String): String = resolveSpec(tipo).iconUrl

    fun resolveDisplayLabel(tipo: String): String = resolveSpec(tipo).displayLabel

    fun formDisplayName(formKey: String): String = when (formKey.trim().lowercase()) {
        "pastilla" -> "Pastilla"
        "tableta" -> "Tableta"
        "capsula" -> "Cápsula"
        "jarabe" -> "Jarabe"
        "gotas" -> "Gotas"
        "polvo" -> "Sobre / Polvo"
        "inyeccion" -> "Inyección"
        "crema" -> "Crema / Pomada"
        "inhalador" -> "Inhalador"
        "spray" -> "Spray"
        "supositorio" -> "Supositorio"
        "parche" -> "Parche"
        "otro" -> "Otro"
        else -> formKey.replaceFirstChar { it.uppercase() }
    }
}
