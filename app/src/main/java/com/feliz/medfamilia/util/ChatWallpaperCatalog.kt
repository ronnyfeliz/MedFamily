package com.feliz.medfamilia.util

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType

enum class GradientDirection {
    VERTICAL,
    HORIZONTAL,
    DIAGONAL
}

enum class LocalWallpaperSection(val label: String, val type: ChatWallpaperType?) {
    ALL("Todos", null),
    SOLID_COLORS("Colores sólidos", ChatWallpaperType.SOLID_COLOR),
    GRADIENTS("Degradados", ChatWallpaperType.GRADIENT),
    PRESET_IMAGES("Imágenes predeterminadas", ChatWallpaperType.PRESET_IMAGE);

    @StringRes
    fun labelRes(): Int = when (this) {
        ALL -> R.string.wp_sec_all
        SOLID_COLORS -> R.string.wp_sec_solid
        GRADIENTS -> R.string.wp_sec_gradients
        PRESET_IMAGES -> R.string.wp_sec_preset
    }
}

enum class WallpaperStyleCategory(
    val label: String,
    val onlineQuery: String,
    val wikimediaQuery: String
) {
    NATURE("Naturaleza", "nature forest botanical leaves sunlight", "forest botanical green leaf"),
    LANDSCAPES("Paisajes", "mountain lake sunset horizon landscape", "mountain sunset lake landscape"),
    ABSTRACTS("Abstractos", "abstract fluid art colorful texture", "abstract texture colorful art"),
    MINIMALIST("Minimalistas", "minimalist architecture soft pastel calm", "minimalist modern architecture"),
    COLORS("Colores", "solid pastel background soft texture", "pastel color background texture"),
    GRADIENTS("Degradados", "sunset twilight aurora sky clouds", "twilight sky clouds aurora"),
    PATTERNS("Patrones", "geometric pattern mosaic tile symmetry", "geometric mosaic tile pattern"),
    TECHNOLOGY("Tecnología", "circuit digital abstract light technology", "microchip circuit technology light"),
    OTHER("Otros", "warm cozy bokeh lights evening", "night sky stars bokeh lights");

    @StringRes
    fun labelRes(): Int = when (this) {
        NATURE -> R.string.wp_cat_nature
        LANDSCAPES -> R.string.wp_cat_landscapes
        ABSTRACTS -> R.string.wp_cat_abstracts
        MINIMALIST -> R.string.wp_cat_minimalist
        COLORS -> R.string.wp_cat_colors
        GRADIENTS -> R.string.wp_cat_gradients
        PATTERNS -> R.string.wp_cat_patterns
        TECHNOLOGY -> R.string.wp_cat_tech
        OTHER -> R.string.wp_cat_other
    }
}

data class ChatWallpaperOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: ChatWallpaperType,
    val colors: List<Long>,
    val accentPatternColor: Long = 0xFF64748B,
    val gradientDirection: GradientDirection = GradientDirection.VERTICAL,
    val isDarkBackdrop: Boolean = false,
    val patternKind: String = "",
    val category: WallpaperStyleCategory = WallpaperStyleCategory.OTHER,
    val remoteImageUrl: String = "",
    val remoteThumbnailUrl: String = "",
    val author: String = "",
    val licenseLabel: String = "",
    val sourcePlatform: String = "",
    val sourceLandingUrl: String = ""
)

object ChatWallpaperCatalog {

    val natureWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_nature_leaves",
            title = "Naturaleza Botánica",
            subtitle = "Hojas suaves y serenidad",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFECFDF5, 0xFFD1FAE5),
            accentPatternColor = 0xFF059669,
            isDarkBackdrop = false,
            patternKind = "nature",
            category = WallpaperStyleCategory.NATURE
        ),
        ChatWallpaperOption(
            id = "nat_forest_mist",
            title = "Bosque con Niebla",
            subtitle = "Pinos escalonados y calma",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFE2F1ED, 0xFFCDE5DF, 0xFF9EC7BE),
            accentPatternColor = 0xFF1E5F53,
            isDarkBackdrop = false,
            patternKind = "forest_mist",
            category = WallpaperStyleCategory.NATURE
        ),
        ChatWallpaperOption(
            id = "nat_cherry_blossom",
            title = "Cerezos en Flor",
            subtitle = "Pétalos pastel de primavera",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFF5F7, 0xFFFDE8EE, 0xFFFAD7E2),
            accentPatternColor = 0xFFDB2777,
            isDarkBackdrop = false,
            patternKind = "cherry_blossom",
            category = WallpaperStyleCategory.NATURE
        ),
        ChatWallpaperOption(
            id = "nat_bamboo_zen",
            title = "Bambú Sereno",
            subtitle = "Estética verde natural",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFF0FDF4, 0xFFDCFCE7, 0xFFBBF7D0),
            accentPatternColor = 0xFF15803D,
            isDarkBackdrop = false,
            patternKind = "bamboo",
            category = WallpaperStyleCategory.NATURE
        ),
        ChatWallpaperOption(
            id = "nat_deep_canopy",
            title = "Selva Nocturna",
            subtitle = "Follaje profundo de alto contraste",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF062C24, 0xFF0B3B31, 0xFF115E59),
            accentPatternColor = 0xFF5EEAD4,
            isDarkBackdrop = true,
            patternKind = "nature",
            category = WallpaperStyleCategory.NATURE
        )
    )

    val landscapeWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_landscape_dusk",
            title = "Paisaje Alpino",
            subtitle = "Montañas tranquilas al atardecer",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFEF3C7, 0xFFFDE68A, 0xFFE0E7FF),
            accentPatternColor = 0xFF4F46E5,
            isDarkBackdrop = false,
            patternKind = "landscape",
            category = WallpaperStyleCategory.LANDSCAPES
        ),
        ChatWallpaperOption(
            id = "land_aurora_night",
            title = "Aurora Boreal",
            subtitle = "Cielo ártico luminoso nocturno",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF07111F, 0xFF0F2942, 0xFF134E4A),
            accentPatternColor = 0xFF34D399,
            isDarkBackdrop = true,
            patternKind = "aurora",
            category = WallpaperStyleCategory.LANDSCAPES
        ),
        ChatWallpaperOption(
            id = "land_desert_dunes",
            title = "Dunas del Ocaso",
            subtitle = "Relieve cálido del desierto",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFF7ED, 0xFFFED7AA, 0xFFFDBA74),
            accentPatternColor = 0xFFC2410C,
            isDarkBackdrop = false,
            patternKind = "dunes",
            category = WallpaperStyleCategory.LANDSCAPES
        ),
        ChatWallpaperOption(
            id = "land_ocean_horizon",
            title = "Horizonte Marino",
            subtitle = "Olas suaves y brisa costera",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFE0F2FE, 0xFFBAE6FD, 0xFF7DD3FC),
            accentPatternColor = 0xFF0369A1,
            isDarkBackdrop = false,
            patternKind = "ocean_horizon",
            category = WallpaperStyleCategory.LANDSCAPES
        ),
        ChatWallpaperOption(
            id = "land_starry_valley",
            title = "Valle Estrellado",
            subtitle = "Siluetas nocturnas bajo estrellas",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF0B1026, 0xFF1E1B4B, 0xFF312E81),
            accentPatternColor = 0xFFE2E8F0,
            isDarkBackdrop = true,
            patternKind = "starry_valley",
            category = WallpaperStyleCategory.LANDSCAPES
        )
    )

    val abstractWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_abstract_waves",
            title = "Ondas Abstractas",
            subtitle = "Trazos geométricos relajantes",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFF5F3FF, 0xFFEDE9FE),
            accentPatternColor = 0xFF7C3AED,
            isDarkBackdrop = false,
            patternKind = "waves",
            category = WallpaperStyleCategory.ABSTRACTS
        ),
        ChatWallpaperOption(
            id = "abs_organic_blobs",
            title = "Formas Orgánicas",
            subtitle = "Curvas fluidas pastel",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFAF5FF, 0xFFF3E8FF, 0xFFE0E7FF),
            accentPatternColor = 0xFF9333EA,
            isDarkBackdrop = false,
            patternKind = "blobs",
            category = WallpaperStyleCategory.ABSTRACTS
        ),
        ChatWallpaperOption(
            id = "abs_bauhaus_art",
            title = "Arte Bauhaus",
            subtitle = "Bloques y arcos modernos",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFEFCE8, 0xFFFEF9C3, 0xFFF3F4F6),
            accentPatternColor = 0xFFEA580C,
            isDarkBackdrop = false,
            patternKind = "bauhaus",
            category = WallpaperStyleCategory.ABSTRACTS
        ),
        ChatWallpaperOption(
            id = "abs_dark_prism",
            title = "Prisma Nocturno",
            subtitle = "Facetas oscuras elegantes",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF0F172A, 0xFF1E293B, 0xFF312E81),
            accentPatternColor = 0xFFA855F7,
            isDarkBackdrop = true,
            patternKind = "prism",
            category = WallpaperStyleCategory.ABSTRACTS
        ),
        ChatWallpaperOption(
            id = "abs_terracotta_arcs",
            title = "Arcos Terracota",
            subtitle = "Composición cálida contemporánea",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFFBF7, 0xFFFDECE2),
            accentPatternColor = 0xFFC2410C,
            isDarkBackdrop = false,
            patternKind = "arcs",
            category = WallpaperStyleCategory.ABSTRACTS
        )
    )

    val minimalistWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_minimal_dots",
            title = "Minimalista Nocturno",
            subtitle = "Trama fina de contraste alto",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF0F172A, 0xFF1E293B),
            accentPatternColor = 0xFF38BDF8,
            isDarkBackdrop = true,
            patternKind = "minimal",
            category = WallpaperStyleCategory.MINIMALIST
        ),
        ChatWallpaperOption(
            id = "min_zen_ripples",
            title = "Círculos Zen",
            subtitle = "Ondas concéntricas sutiles",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFF8FAFC, 0xFFF1F5F9),
            accentPatternColor = 0xFF64748B,
            isDarkBackdrop = false,
            patternKind = "zen_ripples",
            category = WallpaperStyleCategory.MINIMALIST
        ),
        ChatWallpaperOption(
            id = "min_nordic_lines",
            title = "Líneas Nórdicas",
            subtitle = "Trazo diagonal limpio",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFF9FAFB, 0xFFEFF6FF),
            accentPatternColor = 0xFF3B82F6,
            isDarkBackdrop = false,
            patternKind = "nordic_lines",
            category = WallpaperStyleCategory.MINIMALIST
        ),
        ChatWallpaperOption(
            id = "min_slate_grid",
            title = "Cuadrícula Fina",
            subtitle = "Malla milimétrica oscura",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF111827, 0xFF1F2937),
            accentPatternColor = 0xFF94A3B8,
            isDarkBackdrop = true,
            patternKind = "fine_grid",
            category = WallpaperStyleCategory.MINIMALIST
        ),
        ChatWallpaperOption(
            id = "min_warm_paper",
            title = "Papel Cálido",
            subtitle = "Textura mínima descansada",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFAF8F5, 0xFFF5F0E8),
            accentPatternColor = 0xFF9A7B56,
            isDarkBackdrop = false,
            patternKind = "minimal",
            category = WallpaperStyleCategory.MINIMALIST
        )
    )

    val solidColors: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption("solid_white", "Blanco puro", "Claridad máxima", ChatWallpaperType.SOLID_COLOR, listOf(0xFFFFFFFF), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_soft_gray", "Gris suave", "Neutro descansado", ChatWallpaperType.SOLID_COLOR, listOf(0xFFF1F5F9), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_sky", "Azul sereno", "Tono cielo limpio", ChatWallpaperType.SOLID_COLOR, listOf(0xFFE0F2FE), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_mint", "Verde menta", "Frescura saludable", ChatWallpaperType.SOLID_COLOR, listOf(0xFFDCFCE7), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_warm_sand", "Arena cálida", "Beige suave", ChatWallpaperType.SOLID_COLOR, listOf(0xFFFEF3C7), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_sage", "Salvia pastel", "Verde botánico claro", ChatWallpaperType.SOLID_COLOR, listOf(0xFFE6EFE9), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_lavender_soft", "Lavanda suave", "Lila calmante", ChatWallpaperType.SOLID_COLOR, listOf(0xFFF3E8FF), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_rose_blush", "Rosa empolvado", "Suave y cálido", ChatWallpaperType.SOLID_COLOR, listOf(0xFFFFE4E6), isDarkBackdrop = false, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_slate_dark", "Gris pizarra", "Modo oscuro legible", ChatWallpaperType.SOLID_COLOR, listOf(0xFF1E293B), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_midnight", "Azul medianoche", "Oscuro profundo", ChatWallpaperType.SOLID_COLOR, listOf(0xFF0F2942), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_deep_teal", "Verde petróleo", "Oscuro clínico sereno", ChatWallpaperType.SOLID_COLOR, listOf(0xFF134E4A), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_plum_dark", "Ciruela nocturna", "Oscuro elegante", ChatWallpaperType.SOLID_COLOR, listOf(0xFF2E1065), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_espresso", "Espresso cálido", "Café oscuro suave", ChatWallpaperType.SOLID_COLOR, listOf(0xFF271C19), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS),
        ChatWallpaperOption("solid_black", "Negro carbón", "Alto contraste oscuro", ChatWallpaperType.SOLID_COLOR, listOf(0xFF090D16), isDarkBackdrop = true, category = WallpaperStyleCategory.COLORS)
    )

    val gradients: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "grad_sunrise_v",
            title = "Amanecer Cálido",
            subtitle = "Gradiente vertical",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFFFF7ED, 0xFFFFEDD5, 0xFFFDE68A),
            gradientDirection = GradientDirection.VERTICAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_ocean_d",
            title = "Brisa Oceánica",
            subtitle = "Gradiente diagonal",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFE0F2FE, 0xFFDBEAFE, 0xFFE0E7FF),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_mint_h",
            title = "Vitalidad Menta",
            subtitle = "Gradiente horizontal",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFECFDF5, 0xFFD1FAE5, 0xFFCCFBF1),
            gradientDirection = GradientDirection.HORIZONTAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_lavender_d",
            title = "Lavanda Pastel",
            subtitle = "Gradiente diagonal",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFF3E8FF, 0xFFFCE7F3, 0xFFE0E7FF),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_coral_dusk",
            title = "Ocaso Coral",
            subtitle = "Rosado y durazno suave",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFFFF1F2, 0xFFFFE4E6, 0xFFFED7AA),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_arctic_ice",
            title = "Hielo Ártico",
            subtitle = "Azules cristalinos luminosos",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFF0F9FF, 0xFFE0F2FE, 0xFFBAE6FD),
            gradientDirection = GradientDirection.VERTICAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_peach_cream",
            title = "Durazno y Crema",
            subtitle = "Degradado cálido horizontal",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFFFFFBEB, 0xFFFEF3C7, 0xFFFDE68A),
            gradientDirection = GradientDirection.HORIZONTAL,
            isDarkBackdrop = false,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_night_v",
            title = "Noche Serena",
            subtitle = "Gradiente vertical oscuro",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFF0F172A, 0xFF1E1B4B, 0xFF312E81),
            gradientDirection = GradientDirection.VERTICAL,
            isDarkBackdrop = true,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_forest_d",
            title = "Bosque Profundo",
            subtitle = "Gradiente diagonal oscuro",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFF064E3B, 0xFF0F172A),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = true,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_emerald_silk",
            title = "Seda Esmeralda",
            subtitle = "Oscuro verdoso armónico",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFF042F2E, 0xFF0F766E, 0xFF115E59),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = true,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_cosmic_indigo",
            title = "Índigo Cósmico",
            subtitle = "Azul y violeta nocturno",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFF090D16, 0xFF172554, 0xFF3B0764),
            gradientDirection = GradientDirection.DIAGONAL,
            isDarkBackdrop = true,
            category = WallpaperStyleCategory.GRADIENTS
        ),
        ChatWallpaperOption(
            id = "grad_obsidian_gold",
            title = "Obsidiana Cálida",
            subtitle = "Pizarra oscura y ámbar",
            type = ChatWallpaperType.GRADIENT,
            colors = listOf(0xFF111827, 0xFF1F2937, 0xFF451A03),
            gradientDirection = GradientDirection.VERTICAL,
            isDarkBackdrop = true,
            category = WallpaperStyleCategory.GRADIENTS
        )
    )

    val patternWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_medical_pattern",
            title = "Salud y Cuidado",
            subtitle = "Patrón clínico suave MedFamily",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFF0F9FF, 0xFFE0F2FE),
            accentPatternColor = 0xFF0284C7,
            isDarkBackdrop = false,
            patternKind = "medical",
            category = WallpaperStyleCategory.PATTERNS
        ),
        ChatWallpaperOption(
            id = "pat_terrazzo",
            title = "Terrazo Moderno",
            subtitle = "Piedra decorativa pastel",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFAF9F6, 0xFFF3EFEA),
            accentPatternColor = 0xFFD97706,
            isDarkBackdrop = false,
            patternKind = "terrazzo",
            category = WallpaperStyleCategory.PATTERNS
        ),
        ChatWallpaperOption(
            id = "pat_honeycomb",
            title = "Panal Geométrico",
            subtitle = "Malla hexagonal limpia",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFFBEB, 0xFFFEF3C7),
            accentPatternColor = 0xFFB45309,
            isDarkBackdrop = false,
            patternKind = "honeycomb",
            category = WallpaperStyleCategory.PATTERNS
        ),
        ChatWallpaperOption(
            id = "pat_origami",
            title = "Mosaico Origami",
            subtitle = "Triángulos suaves pastel",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFECFEFF, 0xFFCFFAFE),
            accentPatternColor = 0xFF0891B2,
            isDarkBackdrop = false,
            patternKind = "origami",
            category = WallpaperStyleCategory.PATTERNS
        ),
        ChatWallpaperOption(
            id = "pat_dark_diamond",
            title = "Rombos Oscuros",
            subtitle = "Trama elegante para noche",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF0F172A, 0xFF1E293B),
            accentPatternColor = 0xFF60A5FA,
            isDarkBackdrop = true,
            patternKind = "diamonds",
            category = WallpaperStyleCategory.PATTERNS
        )
    )

    val technologyWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "tech_circuit_blue",
            title = "Circuitos Azules",
            subtitle = "Pistas y nodos electrónicos",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF09152B, 0xFF0F2942),
            accentPatternColor = 0xFF38BDF8,
            isDarkBackdrop = true,
            patternKind = "circuit",
            category = WallpaperStyleCategory.TECHNOLOGY
        ),
        ChatWallpaperOption(
            id = "tech_cyber_mesh",
            title = "Red Neuronal",
            subtitle = "Conexiones y constelación digital",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF0B1120, 0xFF1E1B4B),
            accentPatternColor = 0xFFA78BFA,
            isDarkBackdrop = true,
            patternKind = "neural_mesh",
            category = WallpaperStyleCategory.TECHNOLOGY
        ),
        ChatWallpaperOption(
            id = "tech_matrix_hex",
            title = "Hexágonos Tech",
            subtitle = "Panel futurista esmeralda",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF042F2E, 0xFF0F172A),
            accentPatternColor = 0xFF2DD4BF,
            isDarkBackdrop = true,
            patternKind = "honeycomb",
            category = WallpaperStyleCategory.TECHNOLOGY
        ),
        ChatWallpaperOption(
            id = "tech_isometric_grid",
            title = "Blueprint Tecnológico",
            subtitle = "Retícula técnica clara",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFEFF6FF, 0xFFDBEAFE),
            accentPatternColor = 0xFF2563EB,
            isDarkBackdrop = false,
            patternKind = "fine_grid",
            category = WallpaperStyleCategory.TECHNOLOGY
        ),
        ChatWallpaperOption(
            id = "tech_dark_terminal",
            title = "Matriz Minimal",
            subtitle = "Puntos de datos sobre grafito",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF111827, 0xFF030712),
            accentPatternColor = 0xFF10B981,
            isDarkBackdrop = true,
            patternKind = "minimal",
            category = WallpaperStyleCategory.TECHNOLOGY
        )
    )

    val otherWallpapers: List<ChatWallpaperOption> = listOf(
        ChatWallpaperOption(
            id = "preset_family_care",
            title = "Familia Unida",
            subtitle = "Hogar y bienestar familiar",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFF1F2, 0xFFFFE4E6),
            accentPatternColor = 0xFFE11D48,
            isDarkBackdrop = false,
            patternKind = "family",
            category = WallpaperStyleCategory.OTHER
        ),
        ChatWallpaperOption(
            id = "oth_constellation",
            title = "Constelaciones",
            subtitle = "Cielo nocturno conectado",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF090D16, 0xFF1E293B),
            accentPatternColor = 0xFFFDE047,
            isDarkBackdrop = true,
            patternKind = "neural_mesh",
            category = WallpaperStyleCategory.OTHER
        ),
        ChatWallpaperOption(
            id = "oth_warm_hearts",
            title = "Luz del Hogar",
            subtitle = "Destellos cálidos acogedores",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFFFFF7ED, 0xFFFFEDD5),
            accentPatternColor = 0xFFF97316,
            isDarkBackdrop = false,
            patternKind = "bokeh",
            category = WallpaperStyleCategory.OTHER
        ),
        ChatWallpaperOption(
            id = "oth_sunburst_hope",
            title = "Brillo Sereno",
            subtitle = "Bokeh nocturno suave",
            type = ChatWallpaperType.PRESET_IMAGE,
            colors = listOf(0xFF1E1B4B, 0xFF312E81),
            accentPatternColor = 0xFFF472B6,
            isDarkBackdrop = true,
            patternKind = "bokeh",
            category = WallpaperStyleCategory.OTHER
        )
    )

    val presetImages: List<ChatWallpaperOption> =
        natureWallpapers +
            landscapeWallpapers +
            abstractWallpapers +
            minimalistWallpapers +
            patternWallpapers +
            technologyWallpapers +
            otherWallpapers

    val allOptions: List<ChatWallpaperOption> = presetImages + solidColors + gradients

    /**
     * Categorías exclusivamente orientadas a imágenes (tanto predeterminadas como galería en línea).
     * Los colores sólidos y degradados viven únicamente dentro de "Locales".
     */
    val imageStyleCategories: List<WallpaperStyleCategory> = listOf(
        WallpaperStyleCategory.NATURE,
        WallpaperStyleCategory.LANDSCAPES,
        WallpaperStyleCategory.ABSTRACTS,
        WallpaperStyleCategory.MINIMALIST,
        WallpaperStyleCategory.PATTERNS,
        WallpaperStyleCategory.TECHNOLOGY,
        WallpaperStyleCategory.OTHER
    )

    val onlineCategories: List<WallpaperStyleCategory> = imageStyleCategories

    fun findById(id: String): ChatWallpaperOption? =
        if (id.isBlank()) null else allOptions.firstOrNull { it.id == id }

    fun byCategory(category: WallpaperStyleCategory?): List<ChatWallpaperOption> =
        if (category == null) allOptions else allOptions.filter { it.category == category }

    fun searchLocal(
        category: WallpaperStyleCategory? = null,
        query: String = ""
    ): List<ChatWallpaperOption> = searchLocalBySection(
        section = LocalWallpaperSection.ALL,
        imageStyle = category,
        query = query
    )

    fun searchLocalBySection(
        section: LocalWallpaperSection,
        imageStyle: WallpaperStyleCategory? = null,
        query: String = ""
    ): List<ChatWallpaperOption> {
        val cleanQ = query.trim().lowercase()
        val bySection = when (section) {
            LocalWallpaperSection.ALL -> allOptions
            LocalWallpaperSection.SOLID_COLORS -> solidColors
            LocalWallpaperSection.GRADIENTS -> gradients
            LocalWallpaperSection.PRESET_IMAGES -> presetImages
        }
        val byStyle = if (imageStyle != null && section == LocalWallpaperSection.PRESET_IMAGES) {
            bySection.filter { it.category == imageStyle }
        } else if (imageStyle != null && section == LocalWallpaperSection.ALL) {
            bySection.filter { it.category == imageStyle }
        } else {
            bySection
        }
        if (cleanQ.isBlank()) return byStyle
        return byStyle.filter { opt ->
            opt.title.lowercase().contains(cleanQ) ||
                opt.subtitle.lowercase().contains(cleanQ) ||
                opt.type.label.lowercase().contains(cleanQ) ||
                opt.category.label.lowercase().contains(cleanQ)
        }
    }

    fun resolveForPrefs(prefs: ChatUserPrefs): ChatWallpaperOption? {
        if (prefs.wallpaperType == ChatWallpaperType.DEFAULT.name || prefs.wallpaperValue.isBlank()) {
            return null
        }
        if (prefs.wallpaperType == ChatWallpaperType.REMOTE_IMAGE.name) {
            val remoteUrl = prefs.wallpaperValue.trim()
            if (!ChatOnlineLinkParser.isSafeWebUrl(remoteUrl)) return null
            val thumbUrl = prefs.wallpaperThumbnailUrl
                .trim()
                .takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
                ?: remoteUrl
            return ChatWallpaperOption(
                id = remoteUrl,
                title = prefs.wallpaperTitle.ifBlank { "Fondo en línea" },
                subtitle = buildRemoteSubtitle(prefs.wallpaperAuthor, prefs.wallpaperLicense, prefs.wallpaperSource),
                type = ChatWallpaperType.REMOTE_IMAGE,
                colors = listOf(0xFF0F172A),
                isDarkBackdrop = true,
                remoteImageUrl = remoteUrl,
                remoteThumbnailUrl = thumbUrl,
                author = prefs.wallpaperAuthor,
                licenseLabel = prefs.wallpaperLicense,
                sourcePlatform = prefs.wallpaperSource,
                sourceLandingUrl = prefs.wallpaperLandingUrl
            )
        }
        return findById(prefs.wallpaperValue)
    }

    fun buildRemoteSubtitle(author: String, license: String, source: String): String {
        val parts = listOfNotNull(
            author.trim().takeIf { it.isNotBlank() }?.let { "Por $it" },
            license.trim().takeIf { it.isNotBlank() },
            source.trim().takeIf { it.isNotBlank() }
        )
        return if (parts.isEmpty()) "Imagen en línea" else parts.joinToString(" · ")
    }

    fun readableChipColors(option: ChatWallpaperOption?, fallbackDarkTheme: Boolean): Pair<Color, Color> {
        val isDark = option?.isDarkBackdrop ?: fallbackDarkTheme
        return if (isDark) {
            Color(0xFF0F172A).copy(alpha = 0.82f) to Color(0xFFF8FAFC)
        } else {
            Color(0xFFFFFFFF).copy(alpha = 0.88f) to Color(0xFF0F172A)
        }
    }

    fun readableEmptyStateColor(option: ChatWallpaperOption?, fallbackDarkTheme: Boolean): Color {
        val isDark = option?.isDarkBackdrop ?: fallbackDarkTheme
        return if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    }
}
