package com.feliz.medfamilia.ui.components.help

import androidx.compose.ui.graphics.vector.ImageVector
import com.feliz.medfamilia.ui.theme.MedIcons

/**
 * Identificadores únicos para cada ayuda contextual de MedFamily.
 * Cada valor corresponde a una pantalla, sección o acción real implementada en la aplicación.
 */
enum class HelpTopic {
    // Inicio y navegación
    HOME_DASHBOARD,
    NAVIGATION_DRAWER,

    // Autenticación y cuenta
    LOGIN,
    REGISTER,
    EMAIL_VERIFICATION,
    ACCOUNT_SECURITY,

    // Tratamientos
    TREATMENTS_LIST,
    TREATMENT_DETAIL,
    TREATMENT_FORM,
    TREATMENT_ARCHIVE_ACTION,
    REVERT_DOSE_ACTION,

    // Terapias
    THERAPIES_LIST,
    THERAPY_DETAIL,
    THERAPY_FORM,
    THERAPY_ARCHIVE_ACTION,

    // Chats familiares
    CHAT_DIRECTORY,
    CHAT_CONVERSATION,
    CHAT_DELETE_ACTION,
    CHAT_PIN_STAR_ACTION,
    CHAT_TEMP_AND_SCHEDULE,
    CHAT_MEDIA_LINKS,

    // Sistema de notas y papelera
    NOTES_BOARD,
    NOTE_PRIVACY_AND_REVISIONS,
    NOTE_EXPORT,
    TRASH_BIN,
    TRASH_PERMANENT_DELETE,

    // Familia, permisos e invitaciones
    FAMILY_GOVERNANCE,
    FAMILY_PERMISSIONS_ADMIN,
    FAMILY_LEAVE_ACTION,
    JOIN_FAMILY,

    // Otros módulos
    PATIENTS,
    APPOINTMENTS,
    CALENDAR_CONSOLIDATED,
    MEDICAL_DIRECTORY,
    STOCK_INVENTORY,
    SHOPPING_LIST,
    NOTIFICATIONS,
    REPORTS,
    MEDICAL_HISTORY,
    SETTINGS_PRIVACY,
    USER_PROFILE
}

data class ContextualHelpExample(
    val title: String,
    val detail: String
)

/**
 * Contenido inmutable y exclusivamente informativo de una ventana de ayuda contextual.
 */
data class ContextualHelpContent(
    val topic: HelpTopic,
    val moduleBadge: String,
    val title: String,
    val purpose: String,
    val howToUse: String,
    val steps: List<String> = emptyList(),
    val permissionsAndLimits: String,
    val warning: String? = null,
    val examples: List<ContextualHelpExample> = emptyList(),
    val icon: ImageVector = MedIcons.Help
)
