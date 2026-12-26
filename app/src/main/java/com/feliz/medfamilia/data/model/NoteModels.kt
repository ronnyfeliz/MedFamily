package com.feliz.medfamilia.data.model

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

enum class NoteContextType(val label: String) {
    TREATMENT("Tratamiento"),
    FAMILY_CHAT("Chat familiar"),
    GENERAL("Notas generales")
}

enum class NotePrivacyMode(val label: String, val description: String) {
    PRIVATE_OWNER(
        "Privada",
        "Solo el creador puede consultarla, editarla o exportarla. Ni los administradores familiares tienen acceso."
    ),
    FAMILY_PUBLIC(
        "Pública",
        "Todos los integrantes autorizados de este contexto pueden consultarla."
    ),
    FAMILY_CUSTOM(
        "Personalizada",
        "Solo el creador y los integrantes seleccionados expresamente pueden consultarla."
    )
}

enum class NoteStatus(val label: String) {
    ACTIVE("Activa"),
    IN_TRASH("En papelera")
}

enum class NoteDeleteScope(val label: String) {
    NONE(""),
    PERSONAL("Eliminación personal"),
    CONTEXT_SHARED("Eliminación compartida")
}

enum class NoteRevisionType(val label: String) {
    CREATED("Creación"),
    CONTENT_EDITED("Contenido modificado"),
    TITLE_CHANGED("Título modificado"),
    COLOR_CHANGED("Color cambiado"),
    GROUP_CHANGED("Grupo cambiado"),
    PRIVACY_CHANGED("Privacidad modificada"),
    LINKS_CHANGED("Enlaces actualizados"),
    MOVED_TO_TRASH("Enviada a papelera"),
    RESTORED_FROM_TRASH("Restaurada desde papelera"),
    VERSION_RESTORED("Versión anterior restaurada"),
    PRIVATIZED_BY_TREATMENT("Privatizada al desvincular tratamiento"),
    REMINDER_CHANGED("Recordatorio actualizado")
}

enum class NoteViewMode(val label: String) {
    LIST("Lista"),
    GRID("Cuadrícula")
}

enum class NoteSortOption(val label: String) {
    UPDATED_DESC("Modificación más reciente"),
    UPDATED_ASC("Modificación más antigua"),
    CREATED_DESC("Creación más reciente"),
    CREATED_ASC("Creación más antigua"),
    TITLE_ASC("Título (A → Z)"),
    TITLE_DESC("Título (Z → A)")
}

enum class NoteExportFormat(val label: String, val extension: String, val mimeType: String) {
    TXT("TXT", "txt", "text/plain"),
    JSON("JSON", "json", "application/json"),
    PDF("PDF", "pdf", "application/pdf")
}

data class NoteLinkAttachment(
    val id: String = "",
    val url: String = "",
    val title: String = "",
    val platformOrType: String = "",
    val thumbnailUrl: String = "",
    // Preparado para futura integracion opcional con Firebase Storage sin romper compatibilidad
    val storageKind: String = "HTTPS_LINK"
)

data class MedicalOrPersonalNote(
    val noteId: String = "",
    val title: String = "",
    val content: String = "",
    val contextType: String = NoteContextType.GENERAL.name,
    val treatmentId: String = "",
    val treatmentName: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val lastModifiedByUid: String = "",
    val lastModifiedByName: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    @ServerTimestamp
    val createdAtServer: Date? = null,
    @ServerTimestamp
    val updatedAtServer: Date? = null,
    val privacyMode: String = NotePrivacyMode.PRIVATE_OWNER.name,
    val allowedUserIds: List<String> = emptyList(),
    val colorKey: String = "DEFAULT",
    val groupId: String = "",
    val previousGroupId: String = "",
    val sortOrder: Int = 0,
    val attachedLinks: List<NoteLinkAttachment> = emptyList(),
    val status: String = NoteStatus.ACTIVE.name,
    val archived: Boolean = false,
    val deletedAt: Long? = null,
    val deletedByUid: String = "",
    val deletedByName: String = "",
    val deleteScope: String = NoteDeleteScope.NONE.name,
    val trashExpiresAt: Long? = null,
    val reminderEnabled: Boolean = false,
    val reminderAtMillis: Long? = null,
    val reminderNotificationId: Int = 0,
    val version: Int = 1
) {
    fun effectiveCreatedAt(): Long = createdAtServer?.time ?: createdAt
    fun effectiveUpdatedAt(): Long = updatedAtServer?.time ?: updatedAt
}

data class NoteGroup(
    val groupId: String = "",
    val name: String = "",
    val colorKey: String = "DEFAULT",
    val contextType: String = NoteContextType.GENERAL.name,
    val treatmentId: String = "",
    val familyId: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val lastModifiedByUid: String = "",
    val archived: Boolean = false,
    val status: String = NoteStatus.ACTIVE.name,
    val deletedAt: Long? = null,
    val deletedByUid: String = "",
    val deletedByName: String = "",
    val trashExpiresAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    @ServerTimestamp
    val createdAtServer: Date? = null,
    @ServerTimestamp
    val updatedAtServer: Date? = null,
    val sortOrder: Int = 0
)

data class NoteRevision(
    val revisionId: String = "",
    val noteId: String = "",
    val versionNumber: Int = 1,
    val revisionType: String = NoteRevisionType.CONTENT_EDITED.name,
    val actorUid: String = "",
    val actorName: String = "",
    val timestampMillis: Long = 0L,
    @ServerTimestamp
    val serverTimestamp: Date? = null,
    val previousTitle: String = "",
    val newTitle: String = "",
    val previousContent: String = "",
    val newContent: String = "",
    val previousColorKey: String = "",
    val newColorKey: String = "",
    val previousGroupId: String = "",
    val newGroupId: String = "",
    val previousPrivacyMode: String = "",
    val newPrivacyMode: String = "",
    val previousAllowedUserIds: List<String> = emptyList(),
    val newAllowedUserIds: List<String> = emptyList(),
    val summary: String = ""
)

data class NoteFilterState(
    val query: String = "",
    val contextFilter: NoteContextType? = null,
    val treatmentIdFilter: String = "",
    val familyIdFilter: String = "",
    val privacyFilter: NotePrivacyMode? = null,
    val groupIdFilter: String = "",   // "" = todos, "__UNGROUPED__" = sin grupo, else groupId
    val colorKeyFilter: String = "",
    val includeArchivedGroups: Boolean = false,
    val dateFromIso: String = "",
    val dateToIso: String = ""
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            contextFilter,
            treatmentIdFilter.takeIf { it.isNotBlank() },
            familyIdFilter.takeIf { it.isNotBlank() },
            privacyFilter,
            groupIdFilter.takeIf { it.isNotBlank() },
            colorKeyFilter.takeIf { it.isNotBlank() },
            dateFromIso.takeIf { it.isNotBlank() } ?: dateToIso.takeIf { it.isNotBlank() }
        ).size
}
