package com.feliz.medfamilia.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Identidad cromática oficial del logotipo de MedFamily
val MedBrandDeepBlue = Color(0xFF0054A6)
val MedBrandBlue = Color(0xFF008FE8)
val MedBrandSky = Color(0xFF00A9F4)
val MedBrandEmerald = Color(0xFF00A884)
val MedBrandTurquoise = Color(0xFF1CCBA2)
val MedBrandGreen = Color(0xFF10B981)
val MedBrandSlateBlue = Color(0xFF405570)

// Neutros y escalas derivadas para estilo Clinical Serenity
val MedInk = Color(0xFF0F1C2E)
val MedMist = Color(0xFFF5F8FC)
val MedCloud = Color(0xFFD7E2EE)
val MedOutlineLight = Color(0xFF9FB2C8)
val MedSurfaceVariantLight = Color(0xFFEAF1F8)

val MedNightBg = Color(0xFF0A1322)
val MedNightSurfaceLowest = Color(0xFF070E1A)
val MedNightSurfaceLow = Color(0xFF0E1829)
val MedNightSurface = Color(0xFF111D30)
val MedNightSurfaceContainer = Color(0xFF142136)
val MedNightSurfaceHigh = Color(0xFF192942)
val MedNightSurfaceHighest = Color(0xFF203350)
val MedNightSurfaceVariant = Color(0xFF1B2B44)
val MedNightOnSurface = Color(0xFFE8EFF7)
val MedNightOnSurfaceVariant = Color(0xFFB5C4D8)
val MedNightDisabledText = Color(0xFF7B8FA8)
val MedNightOutline = Color(0xFF5B7290)
val MedNightOutlineVariant = Color(0xFF283A54)

val MedLightSurfaceLow = Color(0xFFF8FBFF)
val MedLightSurfaceContainer = Color(0xFFF0F5FB)
val MedLightSurfaceHigh = Color(0xFFE8F0F8)
val MedLightSurfaceHighest = Color(0xFFE0EAF4)
val MedLightDisabledText = Color(0xFF7A8CA3)

val WhatsAppBrandGreen = Color(0xFF25D366)
val OnWhatsAppBrand = Color(0xFF062914)
val TelegramBrandBlue = Color(0xFF229ED9)
val OnTelegramBrand = Color(0xFF042130)
val InstagramBrandLight = Color(0xFFC2185B)
val InstagramBrandDark = Color(0xFFF472B6)
val TherapyAccentLight = Color(0xFF007A60)

// Alias históricos mantenidos por compatibilidad con módulos existentes
val MedBlue = MedBrandDeepBlue
val MedBlueDark = MedBrandSky
val CareTeal = MedBrandEmerald
val CareCoral = Color(0xFFC62828)
val Ink = MedInk
val Slate = MedBrandSlateBlue
val Mist = MedMist
val Cloud = MedCloud

// Material 3 Light ColorScheme
val md_theme_light_primary = MedBrandDeepBlue
val md_theme_light_onPrimary = Color.White
val md_theme_light_primaryContainer = Color(0xFFD9EEFF)
val md_theme_light_onPrimaryContainer = Color(0xFF003266)
val md_theme_light_secondary = TherapyAccentLight
val md_theme_light_onSecondary = Color.White
val md_theme_light_secondaryContainer = Color(0xFFD2F7EE)
val md_theme_light_onSecondaryContainer = Color(0xFF003D30)
val md_theme_light_tertiary = Color(0xFF006FB8)
val md_theme_light_onTertiary = Color.White
val md_theme_light_tertiaryContainer = Color(0xFFDDF3FF)
val md_theme_light_onTertiaryContainer = Color(0xFF003859)
val md_theme_light_error = CareCoral
val md_theme_light_onError = Color.White
val md_theme_light_errorContainer = Color(0xFFFEE4E2)
val md_theme_light_onErrorContainer = Color(0xFF7A271A)
val md_theme_light_background = MedMist
val md_theme_light_onBackground = MedInk
val md_theme_light_surface = Color.White
val md_theme_light_onSurface = MedInk
val md_theme_light_surfaceVariant = MedSurfaceVariantLight
val md_theme_light_onSurfaceVariant = MedBrandSlateBlue
val md_theme_light_outline = Color(0xFF6E8299)
val md_theme_light_outlineVariant = MedCloud
val md_theme_light_inverseSurface = MedInk
val md_theme_light_inverseOnSurface = Color(0xFFF9FAFB)
val md_theme_light_inversePrimary = Color(0xFF9ECAFF)
val md_theme_light_surfaceBright = Color.White
val md_theme_light_surfaceDim = Color(0xFFDCE6F2)
val md_theme_light_surfaceTint = MedBrandDeepBlue
val md_theme_light_scrim = Color(0xFF000000)

// Material 3 Dark ColorScheme
val md_theme_dark_primary = MedBrandSky
val md_theme_dark_onPrimary = Color(0xFF00274D)
val md_theme_dark_primaryContainer = Color(0xFF00458A)
val md_theme_dark_onPrimaryContainer = Color(0xFFD9EEFF)
val md_theme_dark_secondary = MedBrandTurquoise
val md_theme_dark_onSecondary = Color(0xFF002E24)
val md_theme_dark_secondaryContainer = Color(0xFF005C49)
val md_theme_dark_onSecondaryContainer = Color(0xFFD2F7EE)
val md_theme_dark_tertiary = Color(0xFF60C3FF)
val md_theme_dark_onTertiary = Color(0xFF002C47)
val md_theme_dark_tertiaryContainer = Color(0xFF004F82)
val md_theme_dark_onTertiaryContainer = Color(0xFFDDF3FF)
val md_theme_dark_error = Color(0xFFFF8A80)
val md_theme_dark_onError = Color(0xFF5F0A0A)
val md_theme_dark_errorContainer = Color(0xFF7F1D1D)
val md_theme_dark_onErrorContainer = Color(0xFFFFDAD6)
val md_theme_dark_background = MedNightBg
val md_theme_dark_onBackground = MedNightOnSurface
val md_theme_dark_surface = MedNightSurface
val md_theme_dark_onSurface = MedNightOnSurface
val md_theme_dark_surfaceVariant = MedNightSurfaceVariant
val md_theme_dark_onSurfaceVariant = MedNightOnSurfaceVariant
val md_theme_dark_outline = MedNightOutline
val md_theme_dark_outlineVariant = MedNightOutlineVariant
val md_theme_dark_inverseSurface = MedNightOnSurface
val md_theme_dark_inverseOnSurface = MedInk
val md_theme_dark_inversePrimary = MedBrandDeepBlue
val md_theme_dark_surfaceBright = Color(0xFF263B59)
val md_theme_dark_surfaceDim = MedNightBg
val md_theme_dark_surfaceTint = MedBrandSky
val md_theme_dark_scrim = Color(0xFF000000)

@Immutable
data class MedSemanticColors(
    val brandDeepBlue: Color,
    val brandBlue: Color,
    val brandSky: Color,
    val brandEmerald: Color,
    val brandTurquoise: Color,
    val brandGreen: Color,
    val brandSlateBlue: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val badgePrimaryBg: Color,
    val badgePrimaryFg: Color,
    val badgeAlertBg: Color,
    val badgeAlertFg: Color,
    val badgeChatBg: Color,
    val badgeChatFg: Color,
    val badgeWarningBg: Color,
    val badgeWarningFg: Color,
    val badgeTealBg: Color,
    val badgeTealFg: Color,
    val cardBorder: Color,
    val subtleDivider: Color,
    val surfaceElevated: Color,
    val inputBackground: Color,
    val disabledText: Color,
    val chatOwnBubble: Color,
    val onChatOwnBubble: Color,
    val chatOtherBubble: Color,
    val onChatOtherBubble: Color,
    val chatReadTick: Color,
    val socialInstagram: Color,
    val scrimDark: Color
)

val LightMedSemanticColors = MedSemanticColors(
    brandDeepBlue = MedBrandDeepBlue,
    brandBlue = MedBrandBlue,
    brandSky = MedBrandSky,
    brandEmerald = MedBrandEmerald,
    brandTurquoise = MedBrandTurquoise,
    brandGreen = MedBrandGreen,
    brandSlateBlue = MedBrandSlateBlue,
    success = Color(0xFF047857),
    onSuccess = Color.White,
    successContainer = Color(0xFFD1FAE5),
    onSuccessContainer = Color(0xFF064E3B),
    warning = Color(0xFFB45309),
    onWarning = Color.White,
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    danger = CareCoral,
    onDanger = Color.White,
    dangerContainer = Color(0xFFFEE4E2),
    onDangerContainer = Color(0xFF7A271A),
    info = MedBrandBlue,
    onInfo = Color.White,
    infoContainer = Color(0xFFDDF3FF),
    onInfoContainer = Color(0xFF003859),
    badgePrimaryBg = MedBrandDeepBlue,
    badgePrimaryFg = Color.White,
    badgeAlertBg = CareCoral,
    badgeAlertFg = Color.White,
    badgeChatBg = Color(0xFF047857),
    badgeChatFg = Color.White,
    badgeWarningBg = Color(0xFFB45309),
    badgeWarningFg = Color.White,
    badgeTealBg = TherapyAccentLight,
    badgeTealFg = Color.White,
    cardBorder = MedCloud,
    subtleDivider = Color(0xFFE6EEF6),
    surfaceElevated = MedLightSurfaceContainer,
    inputBackground = Color.White,
    disabledText = MedLightDisabledText,
    chatOwnBubble = Color(0xFFD9EEFF),
    onChatOwnBubble = MedInk,
    chatOtherBubble = Color.White,
    onChatOtherBubble = MedInk,
    chatReadTick = MedBrandDeepBlue,
    socialInstagram = InstagramBrandLight,
    scrimDark = Color(0xB30A1322)
)

val DarkMedSemanticColors = MedSemanticColors(
    brandDeepBlue = MedBrandSky,
    brandBlue = MedBrandBlue,
    brandSky = MedBrandSky,
    brandEmerald = MedBrandEmerald,
    brandTurquoise = MedBrandTurquoise,
    brandGreen = MedBrandGreen,
    brandSlateBlue = MedNightOnSurfaceVariant,
    success = MedBrandTurquoise,
    onSuccess = Color(0xFF002E24),
    successContainer = Color(0xFF064E3B),
    onSuccessContainer = Color(0xFFD1FAE5),
    warning = Color(0xFFFBBF24),
    onWarning = Color(0xFF422006),
    warningContainer = Color(0xFF78350F),
    onWarningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFFF8A80),
    onDanger = Color(0xFF5F0A0A),
    dangerContainer = Color(0xFF7F1D1D),
    onDangerContainer = Color(0xFFFFDAD6),
    info = MedBrandSky,
    onInfo = Color(0xFF00274D),
    infoContainer = Color(0xFF00458A),
    onInfoContainer = Color(0xFFDDF3FF),
    badgePrimaryBg = Color(0xFF60C3FF),
    badgePrimaryFg = Color(0xFF00274D),
    badgeAlertBg = CareCoral,
    badgeAlertFg = Color.White,
    badgeChatBg = MedBrandGreen,
    badgeChatFg = Color(0xFF032318),
    badgeWarningBg = Color(0xFFF59E0B),
    badgeWarningFg = Color(0xFF2B1602),
    badgeTealBg = MedBrandTurquoise,
    badgeTealFg = Color(0xFF002E24),
    cardBorder = MedNightOutlineVariant,
    subtleDivider = Color(0xFF22334D),
    surfaceElevated = MedNightSurfaceHigh,
    inputBackground = MedNightSurfaceLow,
    disabledText = MedNightDisabledText,
    chatOwnBubble = Color(0xFF00458A),
    onChatOwnBubble = MedNightOnSurface,
    chatOtherBubble = Color(0xFF18263D),
    onChatOtherBubble = MedNightOnSurface,
    chatReadTick = Color(0xFF7DD3FC),
    socialInstagram = InstagramBrandDark,
    scrimDark = Color(0xCC050B14)
)
