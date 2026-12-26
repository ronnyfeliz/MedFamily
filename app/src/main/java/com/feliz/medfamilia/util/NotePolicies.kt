package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteFilterState
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteLinkAttachment
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteRevision
import com.feliz.medfamilia.data.model.NoteRevisionType
import com.feliz.medfamilia.data.model.NoteSortOption
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.model.Treatment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

/**
 * Pure JVM policy, access-control, validation, audit-diff, sorting, and trash retention engine
 * for MedFamilyApp's unified Notes system.
 */
object NotePolicies {

    const val MAX_TITLE_LENGTH = 140
    const val MAX_CONTENT_LENGTH = 8_000
    const val MAX_GROUP_NAME_LENGTH = 80
    const val MAX_ATTACHED_LINKS = 10
    const val TRASH_RETENTION_DAYS = 30
    const val TRASH_RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L
    const val UNDO_WINDOW_MILLIS = 8_500L
    const val UNGROUPED_FILTER_TOKEN = "__UNGROUPED__"

    fun parseContext(raw: String): NoteContextType =
        runCatching { NoteContextType.valueOf(raw) }.getOrDefault(NoteContextType.GENERAL)

    fun parsePrivacy(raw: String): NotePrivacyMode =
        runCatching { NotePrivacyMode.valueOf(raw) }.getOrDefault(NotePrivacyMode.PRIVATE_OWNER)

    fun parseStatus(raw: String): NoteStatus =
        runCatching { NoteStatus.valueOf(raw) }.getOrDefault(NoteStatus.ACTIVE)

    fun computeTrashExpiryMillis(deletedAtMillis: Long): Long =
        deletedAtMillis + TRASH_RETENTION_MILLIS

    fun isTrashExpired(deletedAtMillis: Long?, expiresAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val del = deletedAtMillis ?: return false
        val exp = expiresAtMillis ?: (del + TRASH_RETENTION_MILLIS)
        return nowMillis >= exp
    }

    fun computeTrashDaysRemaining(expiresAtMillis: Long?, deletedAtMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Int {
        val exp = expiresAtMillis ?: deletedAtMillis?.plus(TRASH_RETENTION_MILLIS) ?: return TRASH_RETENTION_DAYS
        val remaining = (exp - nowMillis).coerceAtLeast(0L)
        return ceil(remaining.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt()
    }

    fun resolveAllowedPrivacyModes(
        context: NoteContextType,
        treatment: Treatment? = null
    ): List<NotePrivacyMode> {
        return when (context) {
            NoteContextType.GENERAL -> listOf(NotePrivacyMode.PRIVATE_OWNER)
            NoteContextType.TREATMENT -> {
                if (treatment == null || treatment.familyId.isBlank()) {
                    listOf(NotePrivacyMode.PRIVATE_OWNER)
                } else {
                    listOf(
                        NotePrivacyMode.PRIVATE_OWNER,
                        NotePrivacyMode.FAMILY_PUBLIC,
                        NotePrivacyMode.FAMILY_CUSTOM
                    )
                }
            }
            NoteContextType.FAMILY_CHAT -> listOf(
                NotePrivacyMode.PRIVATE_OWNER,
                NotePrivacyMode.FAMILY_PUBLIC,
                NotePrivacyMode.FAMILY_CUSTOM
            )
        }
    }

    fun enforceContextualPrivacy(
        context: NoteContextType,
        requestedMode: NotePrivacyMode,
        requestedAllowedUids: List<String>,
        creatorUid: String,
        treatment: Treatment? = null,
        validMemberUids: Set<String> = emptySet()
    ): Pair<NotePrivacyMode, List<String>> {
        val allowedModes = resolveAllowedPrivacyModes(context, treatment)
        val effectiveMode = if (requestedMode in allowedModes) requestedMode else NotePrivacyMode.PRIVATE_OWNER
        val sanitizedAllowed = when (effectiveMode) {
            NotePrivacyMode.PRIVATE_OWNER, NotePrivacyMode.FAMILY_PUBLIC -> emptyList()
            NotePrivacyMode.FAMILY_CUSTOM -> requestedAllowedUids
                .map { it.trim() }
                .filter { it.isNotBlank() && it != creatorUid && (validMemberUids.isEmpty() || it in validMemberUids) }
                .distinct()
        }
        return effectiveMode to sanitizedAllowed
    }

    fun canCreateNoteInContext(
        uid: String,
        context: NoteContextType,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Boolean {
        if (uid.isBlank()) return false
        return when (context) {
            NoteContextType.GENERAL -> true
            NoteContextType.TREATMENT -> {
                if (treatment == null || treatment.deletedAt != null || treatment.archived) return false
                if (TreatmentPolicies.isFinalized(treatment)) return false
                if (treatment.familyId.isBlank()) {
                    TreatmentPolicies.isOwner(treatment, uid)
                } else {
                    val ctx = treatmentPermCtx ?: return false
                    !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatEdit || ctx.permissions.treatCreate)
                }
            }
            NoteContextType.FAMILY_CHAT -> {
                if (family == null || family.deleted || !family.chatActive) return false
                if (FamilyPermissionsPolicy.isPrimaryAdmin(family, uid)) return true
                if (familyMember == null || familyMember.uid != uid) return false
                val perms = FamilyPermissionsPolicy.resolveEffectivePermissions(family, familyMember)
                !perms.isSuspended && (perms.isPrimaryAdmin || perms.permissions.chatParticipate)
            }
        }
    }

    fun canViewNote(
        note: MedicalOrPersonalNote,
        uid: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Boolean {
        if (uid.isBlank()) return false
        val context = parseContext(note.contextType)
        val privacy = parsePrivacy(note.privacyMode)

        return when (context) {
            NoteContextType.GENERAL -> note.creatorUid == uid && privacy == NotePrivacyMode.PRIVATE_OWNER
            NoteContextType.TREATMENT -> {
                val tr = treatment ?: return false
                if (tr.deletedAt != null) return false
                if (tr.familyId.isBlank()) {
                    // Tratamiento privado: únicamente propietario del tratamiento & creador
                    return TreatmentPolicies.isOwner(tr, uid) && note.creatorUid == uid
                }
                val ctx = treatmentPermCtx ?: return false
                if (ctx.isSuspended) return false
                val hasTreatRead = ctx.isPrimaryAdmin || ctx.permissions.treatView
                if (!hasTreatRead) return false
                when (privacy) {
                    NotePrivacyMode.PRIVATE_OWNER -> note.creatorUid == uid
                    NotePrivacyMode.FAMILY_PUBLIC -> true
                    NotePrivacyMode.FAMILY_CUSTOM -> note.creatorUid == uid || uid in note.allowedUserIds
                }
            }
            NoteContextType.FAMILY_CHAT -> {
                val fam = family ?: return false
                if (fam.deleted || !fam.chatActive) return false
                val isPrim = FamilyPermissionsPolicy.isPrimaryAdmin(fam, uid)
                if (!isPrim) {
                    if (familyMember == null || familyMember.uid != uid) return false
                    val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, familyMember)
                    if (ctx.isSuspended) return false
                }
                when (privacy) {
                    // Regla crítica: ni los administradores acceden automáticamente a notas privadas
                    NotePrivacyMode.PRIVATE_OWNER -> note.creatorUid == uid
                    NotePrivacyMode.FAMILY_PUBLIC -> true
                    NotePrivacyMode.FAMILY_CUSTOM -> note.creatorUid == uid || uid in note.allowedUserIds
                }
            }
        }
    }

    fun canEditNote(
        note: MedicalOrPersonalNote,
        uid: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Boolean {
        if (parseStatus(note.status) != NoteStatus.ACTIVE) return false
        if (!canViewNote(note, uid, treatment, treatmentPermCtx, family, familyMember)) return false
        val context = parseContext(note.contextType)
        val privacy = parsePrivacy(note.privacyMode)

        return when (context) {
            NoteContextType.GENERAL -> note.creatorUid == uid
            NoteContextType.TREATMENT -> {
                val tr = treatment ?: return false
                if (TreatmentPolicies.isFinalized(tr)) return false
                if (tr.familyId.isBlank()) return TreatmentPolicies.isOwner(tr, uid) && note.creatorUid == uid
                if (privacy == NotePrivacyMode.PRIVATE_OWNER) return note.creatorUid == uid
                if (note.creatorUid == uid) return true
                val ctx = treatmentPermCtx ?: return false
                !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatEdit)
            }
            NoteContextType.FAMILY_CHAT -> {
                if (privacy == NotePrivacyMode.PRIVATE_OWNER) return note.creatorUid == uid
                if (note.creatorUid == uid) return true
                val fam = family ?: return false
                if (FamilyPermissionsPolicy.isPrimaryAdmin(fam, uid)) return true
                if (familyMember == null || familyMember.uid != uid) return false
                val perms = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, familyMember)
                !perms.isSuspended && (perms.isPrimaryAdmin || familyMember.role == "admin")
            }
        }
    }

    fun canChangePrivacy(note: MedicalOrPersonalNote, uid: String, treatment: Treatment? = null): Boolean {
        if (uid.isBlank() || note.creatorUid != uid) return false
        if (parseStatus(note.status) != NoteStatus.ACTIVE) return false
        return when (parseContext(note.contextType)) {
            NoteContextType.GENERAL -> false
            NoteContextType.TREATMENT -> {
                val tr = treatment ?: return false
                tr.familyId.isNotBlank() && !TreatmentPolicies.isFinalized(tr)
            }
            NoteContextType.FAMILY_CHAT -> true
        }
    }

    fun canMoveToTrash(
        note: MedicalOrPersonalNote,
        uid: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Boolean {
        if (parseStatus(note.status) != NoteStatus.ACTIVE) return false
        if (!canViewNote(note, uid, treatment, treatmentPermCtx, family, familyMember)) return false
        val context = parseContext(note.contextType)
        val privacy = parsePrivacy(note.privacyMode)

        return when (context) {
            NoteContextType.GENERAL -> note.creatorUid == uid
            NoteContextType.TREATMENT -> {
                val tr = treatment ?: return false
                if (TreatmentPolicies.isFinalized(tr)) return false
                if (tr.familyId.isBlank()) return TreatmentPolicies.isOwner(tr, uid) && note.creatorUid == uid
                if (privacy == NotePrivacyMode.PRIVATE_OWNER) return note.creatorUid == uid
                if (note.creatorUid == uid) return true
                val ctx = treatmentPermCtx ?: return false
                !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatDelete)
            }
            NoteContextType.FAMILY_CHAT -> {
                if (privacy == NotePrivacyMode.PRIVATE_OWNER) return note.creatorUid == uid
                if (note.creatorUid == uid) return true
                val fam = family ?: return false
                if (FamilyPermissionsPolicy.isPrimaryAdmin(fam, uid)) return true
                if (familyMember == null || familyMember.uid != uid) return false
                val ctx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, familyMember)
                !ctx.isSuspended && (ctx.isPrimaryAdmin || familyMember.role == "admin")
            }
        }
    }

    fun canRestoreOrPurgeFromTrash(
        note: MedicalOrPersonalNote,
        uid: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Boolean {
        if (parseStatus(note.status) != NoteStatus.IN_TRASH) return false
        if (!canViewNote(note, uid, treatment, treatmentPermCtx, family, familyMember)) return false
        val context = parseContext(note.contextType)
        val privacy = parsePrivacy(note.privacyMode)
        return when (context) {
            NoteContextType.GENERAL -> note.creatorUid == uid
            NoteContextType.TREATMENT -> {
                val tr = treatment ?: return false
                if (TreatmentPolicies.isFinalized(tr)) return false
                if (privacy == NotePrivacyMode.PRIVATE_OWNER || tr.familyId.isBlank()) {
                    note.creatorUid == uid
                } else {
                    note.creatorUid == uid || note.deletedByUid == uid ||
                        (treatmentPermCtx?.let { !it.isSuspended && (it.isPrimaryAdmin || it.permissions.treatDelete) } == true)
                }
            }
            NoteContextType.FAMILY_CHAT -> {
                if (privacy == NotePrivacyMode.PRIVATE_OWNER) note.creatorUid == uid
                else {
                    note.creatorUid == uid || note.deletedByUid == uid ||
                        (family != null && (
                            FamilyPermissionsPolicy.isPrimaryAdmin(family, uid) ||
                                (familyMember != null && familyMember.uid == uid &&
                                    !FamilyPermissionsPolicy.resolveEffectivePermissions(family, familyMember).isSuspended &&
                                    familyMember.role == "admin")
                            ))
                }
            }
        }
    }

    fun privatizeForTreatment(note: MedicalOrPersonalNote): MedicalOrPersonalNote {
        return note.copy(
            familyId = "",
            familyName = "",
            privacyMode = NotePrivacyMode.PRIVATE_OWNER.name,
            allowedUserIds = emptyList(),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun validateNoteDraft(
        title: String,
        content: String,
        attachedLinks: List<NoteLinkAttachment> = emptyList()
    ): String? {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isEmpty()) return "El título de la nota es obligatorio."
        if (cleanTitle.codePointCount(0, cleanTitle.length) > MAX_TITLE_LENGTH) {
            return "El título no puede superar $MAX_TITLE_LENGTH caracteres."
        }
        if (cleanContent.isEmpty() && attachedLinks.isEmpty()) {
            return "Escribe contenido en la nota o adjunta al menos un enlace HTTPS."
        }
        if (cleanContent.codePointCount(0, cleanContent.length) > MAX_CONTENT_LENGTH) {
            return "El contenido supera el límite de $MAX_CONTENT_LENGTH caracteres."
        }
        if (attachedLinks.size > MAX_ATTACHED_LINKS) {
            return "Máximo $MAX_ATTACHED_LINKS enlaces HTTPS por nota."
        }
        for (link in attachedLinks) {
            if (link.storageKind != "HTTPS_LINK") {
                return "Solo se admiten enlaces HTTPS en línea como adjuntos."
            }
            val check = ChatUrlValidator.validateAttachmentUrl(link.url, isFile = true, allowLegacyDataUri = false)
            if (check.isFailure) {
                return check.exceptionOrNull()?.message ?: "Enlace adjunto inválido: ${link.url}"
            }
        }
        return null
    }

    fun validateGroupName(name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return "El nombre del grupo es obligatorio."
        if (clean.codePointCount(0, clean.length) > MAX_GROUP_NAME_LENGTH) {
            return "El nombre del grupo no puede superar $MAX_GROUP_NAME_LENGTH caracteres."
        }
        return null
    }

    fun buildUpdateRevisions(
        before: MedicalOrPersonalNote,
        after: MedicalOrPersonalNote,
        actorUid: String,
        actorName: String,
        nowMillis: Long = System.currentTimeMillis(),
        idPrefix: String = "rev_${nowMillis}"
    ): List<NoteRevision> {
        val revisions = mutableListOf<NoteRevision>()
        var idx = 0
        fun addRev(type: NoteRevisionType, summary: String) {
            idx++
            revisions += NoteRevision(
                revisionId = "${idPrefix}_$idx",
                noteId = after.noteId,
                versionNumber = after.version,
                revisionType = type.name,
                actorUid = actorUid,
                actorName = actorName,
                timestampMillis = nowMillis,
                previousTitle = before.title,
                newTitle = after.title,
                previousContent = before.content,
                newContent = after.content,
                previousColorKey = before.colorKey,
                newColorKey = after.colorKey,
                previousGroupId = before.groupId,
                newGroupId = after.groupId,
                previousPrivacyMode = before.privacyMode,
                newPrivacyMode = after.privacyMode,
                previousAllowedUserIds = before.allowedUserIds,
                newAllowedUserIds = after.allowedUserIds,
                summary = summary
            )
        }

        if (before.title != after.title) addRev(NoteRevisionType.TITLE_CHANGED, "Título actualizado")
        if (before.content != after.content) addRev(NoteRevisionType.CONTENT_EDITED, "Contenido modificado")
        if (before.colorKey != after.colorKey) {
            val prevLabel = NoteColorCatalog.resolve(before.colorKey).label
            val newLabel = NoteColorCatalog.resolve(after.colorKey).label
            addRev(NoteRevisionType.COLOR_CHANGED, "Color cambiado de $prevLabel a $newLabel")
        }
        if (before.groupId != after.groupId) addRev(NoteRevisionType.GROUP_CHANGED, "Grupo actualizado")
        if (before.privacyMode != after.privacyMode || before.allowedUserIds != after.allowedUserIds) {
            addRev(
                NoteRevisionType.PRIVACY_CHANGED,
                "Privacidad cambiada a ${parsePrivacy(after.privacyMode).label}"
            )
        }
        if (before.attachedLinks != after.attachedLinks) addRev(NoteRevisionType.LINKS_CHANGED, "Enlaces actualizados")
        if (before.reminderEnabled != after.reminderEnabled || before.reminderAtMillis != after.reminderAtMillis) {
            addRev(
                NoteRevisionType.REMINDER_CHANGED,
                if (after.reminderEnabled) "Recordatorio programado" else "Recordatorio desactivado"
            )
        }
        if (revisions.isEmpty()) {
            addRev(NoteRevisionType.CONTENT_EDITED, "Nota actualizada")
        }
        return revisions
    }

    fun filterAndSortNotes(
        notes: List<MedicalOrPersonalNote>,
        filter: NoteFilterState,
        sort: NoteSortOption,
        groupsById: Map<String, NoteGroup> = emptyMap(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<MedicalOrPersonalNote> {
        val q = filter.query.trim().lowercase()
        val fromDate = filter.dateFromIso.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val toDate = filter.dateToIso.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        val filtered = notes.filter { note ->
            if (parseStatus(note.status) != NoteStatus.ACTIVE) return@filter false
            if (!filter.includeArchivedGroups && note.groupId.isNotBlank()) {
                val grp = groupsById[note.groupId]
                if (grp != null && grp.archived) return@filter false
            }
            if (filter.contextFilter != null && parseContext(note.contextType) != filter.contextFilter) return@filter false
            if (filter.treatmentIdFilter.isNotBlank() && note.treatmentId != filter.treatmentIdFilter) return@filter false
            if (filter.familyIdFilter.isNotBlank() && note.familyId != filter.familyIdFilter) return@filter false
            if (filter.privacyFilter != null && parsePrivacy(note.privacyMode) != filter.privacyFilter) return@filter false
            if (filter.groupIdFilter.isNotBlank()) {
                if (filter.groupIdFilter == UNGROUPED_FILTER_TOKEN) {
                    val hasKnownGroup = note.groupId.isNotBlank() &&
                        (groupsById.isEmpty() || groupsById.containsKey(note.groupId))
                    if (hasKnownGroup) return@filter false
                } else if (note.groupId != filter.groupIdFilter) {
                    return@filter false
                }
            }
            if (filter.colorKeyFilter.isNotBlank() && !note.colorKey.equals(filter.colorKeyFilter, ignoreCase = true)) {
                return@filter false
            }
            if (fromDate != null || toDate != null) {
                val noteDate = Instant.ofEpochMilli(note.effectiveUpdatedAt().coerceAtLeast(note.effectiveCreatedAt()))
                    .atZone(zoneId).toLocalDate()
                if (fromDate != null && noteDate.isBefore(fromDate)) return@filter false
                if (toDate != null && noteDate.isAfter(toDate)) return@filter false
            }
            if (q.isNotBlank()) {
                val matches = note.title.lowercase().contains(q) ||
                    note.content.lowercase().contains(q) ||
                    note.treatmentName.lowercase().contains(q) ||
                    note.familyName.lowercase().contains(q)
                if (!matches) return@filter false
            }
            true
        }

        val comparator = when (sort) {
            NoteSortOption.UPDATED_DESC -> compareByDescending<MedicalOrPersonalNote> { it.effectiveUpdatedAt() }
                .thenByDescending { it.effectiveCreatedAt() }
            NoteSortOption.UPDATED_ASC -> compareBy<MedicalOrPersonalNote> { it.effectiveUpdatedAt() }
                .thenBy { it.effectiveCreatedAt() }
            NoteSortOption.CREATED_DESC -> compareByDescending<MedicalOrPersonalNote> { it.effectiveCreatedAt() }
            NoteSortOption.CREATED_ASC -> compareBy<MedicalOrPersonalNote> { it.effectiveCreatedAt() }
            NoteSortOption.TITLE_ASC -> compareBy<MedicalOrPersonalNote> { it.title.lowercase() }
            NoteSortOption.TITLE_DESC -> compareByDescending<MedicalOrPersonalNote> { it.title.lowercase() }
        }
        return filtered.sortedWith(comparator)
    }
}
