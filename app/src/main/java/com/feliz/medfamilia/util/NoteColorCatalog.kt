package com.feliz.medfamilia.util

import androidx.compose.ui.graphics.Color

data class NoteColorOption(
    val key: String,
    val label: String,
    val lightBackground: Color,
    val lightBorder: Color,
    val lightContent: Color,
    val darkBackground: Color,
    val darkBorder: Color,
    val darkContent: Color
) {
    fun backgroundFor(isDark: Boolean): Color = if (isDark) darkBackground else lightBackground
    fun borderFor(isDark: Boolean): Color = if (isDark) darkBorder else lightBorder
    fun contentFor(isDark: Boolean): Color = if (isDark) darkContent else lightContent
}

/**
 * Accessible note and group color palette designed with WCAG-friendly foreground contrast
 * for both Light and Dark Material3 themes.
 */
object NoteColorCatalog {

    val options: List<NoteColorOption> = listOf(
        NoteColorOption(
            key = "DEFAULT",
            label = "Predeterminado",
            lightBackground = Color(0xFFFFFFFF),
            lightBorder = Color(0xFFE2E8F0),
            lightContent = Color(0xFF0F172A),
            darkBackground = Color(0xFF1E293B),
            darkBorder = Color(0xFF334155),
            darkContent = Color(0xFFF8FAFC)
        ),
        NoteColorOption(
            key = "SKY",
            label = "Azul cielo",
            lightBackground = Color(0xFFE0F2FE),
            lightBorder = Color(0xFF7DD3FC),
            lightContent = Color(0xFF0C4A6E),
            darkBackground = Color(0xFF0C354E),
            darkBorder = Color(0xFF0284C7),
            darkContent = Color(0xFFE0F2FE)
        ),
        NoteColorOption(
            key = "MINT",
            label = "Verde menta",
            lightBackground = Color(0xFFDCFCE7),
            lightBorder = Color(0xFF86EFAC),
            lightContent = Color(0xFF14532D),
            darkBackground = Color(0xFF0F3B26),
            darkBorder = Color(0xFF16A34A),
            darkContent = Color(0xFFDCFCE7)
        ),
        NoteColorOption(
            key = "AMBER",
            label = "Ámbar cálido",
            lightBackground = Color(0xFFFEF3C7),
            lightBorder = Color(0xFFFCD34D),
            lightContent = Color(0xFF78350F),
            darkBackground = Color(0xFF422C08),
            darkBorder = Color(0xFFD97706),
            darkContent = Color(0xFFFEF3C7)
        ),
        NoteColorOption(
            key = "ROSE",
            label = "Rosa suave",
            lightBackground = Color(0xFFFFE4E6),
            lightBorder = Color(0xFFFDA4AF),
            lightContent = Color(0xFF881337),
            darkBackground = Color(0xFF481625),
            darkBorder = Color(0xFFE11D48),
            darkContent = Color(0xFFFFE4E6)
        ),
        NoteColorOption(
            key = "LAVENDER",
            label = "Lavanda",
            lightBackground = Color(0xFFF3E8FF),
            lightBorder = Color(0xFFD8B4FE),
            lightContent = Color(0xFF4C1D95),
            darkBackground = Color(0xFF2E164E),
            darkBorder = Color(0xFF9333EA),
            darkContent = Color(0xFFF3E8FF)
        ),
        NoteColorOption(
            key = "TEAL",
            label = "Turquesa clínico",
            lightBackground = Color(0xFFCCFBF1),
            lightBorder = Color(0xFF5EEAD4),
            lightContent = Color(0xFF134E4A),
            darkBackground = Color(0xFF0E3A38),
            darkBorder = Color(0xFF0D9488),
            darkContent = Color(0xFFCCFBF1)
        ),
        NoteColorOption(
            key = "PEACH",
            label = "Durazno",
            lightBackground = Color(0xFFFFEDD5),
            lightBorder = Color(0xFFFDBA74),
            lightContent = Color(0xFF7C2D12),
            darkBackground = Color(0xFF46220D),
            darkBorder = Color(0xFFEA580C),
            darkContent = Color(0xFFFFEDD5)
        ),
        NoteColorOption(
            key = "LIME",
            label = "Lima fresco",
            lightBackground = Color(0xFFECFCCB),
            lightBorder = Color(0xFFBEF264),
            lightContent = Color(0xFF365314),
            darkBackground = Color(0xFF253A0F),
            darkBorder = Color(0xFF65A30D),
            darkContent = Color(0xFFECFCCB)
        ),
        NoteColorOption(
            key = "SLATE",
            label = "Gris neutro",
            lightBackground = Color(0xFFF1F5F9),
            lightBorder = Color(0xFFCBD5E1),
            lightContent = Color(0xFF1E293B),
            darkBackground = Color(0xFF263143),
            darkBorder = Color(0xFF64748B),
            darkContent = Color(0xFFF1F5F9)
        )
    )

    fun resolve(colorKey: String?): NoteColorOption {
        val clean = colorKey?.trim()?.uppercase().orEmpty()
        return options.firstOrNull { it.key == clean } ?: options.first()
    }
}
