package com.feliz.medfamilia.data.repository

import android.util.Log
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteDeleteScope
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteLinkAttachment
import com.feliz.medfamilia.data.model.NotePrivacyMode
import com.feliz.medfamilia.data.model.NoteRevision
import com.feliz.medfamilia.data.model.NoteRevisionType
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.util.NotePolicies
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class NoteQueryResult<T>(
    val items: List<T>,
    val error: Throwable? = null,
    val failedQueries: Int = 0
)

class NoteRepository(
    private val mainRepo: FirebaseRepository = FirebaseRepository()
) {
    companion object {
        fun describeNoteError(error: Throwable?, fallback: String): String {
            val code = (error as? FirebaseFirestoreException)?.code
            return when (code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Sin permisos en Firestore para $fallback. Verifica tu acceso o el rol en la familia."
                FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                    "La consulta de $fallback requiere un índice compuesto en Firestore."
                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    "Servicio de notas temporalmente no disponible. Reintenta en unos segundos."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Tu sesión expiró. Inicia sesión nuevamente."
                else -> error?.message?.takeIf { it.isNotBlank() } ?: "No se pudo $fallback."
            }
        }
    }

    private val db = FirebaseFirestore.getInstance()
    private fun notesCol() = db.collection("notes")
    private fun revisionsCol(noteId: String) = notesCol().document(noteId).collection("revisions")
    private fun groupsCol() = db.collection("note_groups")

    private fun logNoteError(
        collection: String,
        operation: String,
        error: Throwable,
        contextInfo: String = ""
    ) {
        val code = (error as? FirebaseFirestoreException)?.code?.name ?: "NON_FIRESTORE"
        val suffix = if (contextInfo.isNotBlank()) " [$contextInfo]" else ""
        Log.e(
            "NoteRepo",
            "Firestore error | collection=$collection op=$operation type=${error.javaClass.simpleName} code=$code$suffix",
            error
        )
    }

    suspend fun getCurrentUserId(): String? = mainRepo.getCurrentUserId()

    suspend fun getCurrentActorName(uid: String): String =
        runCatching { mainRepo.getUserName(uid) }.getOrDefault("").ifBlank { "Usuario" }

    // ==================== LECTURAS SEGURAS POR CONTEXTO ====================

    suspend fun getGeneralNotes(includeTrash: Boolean = false): List<MedicalOrPersonalNote> =
        getGeneralNotesDetailed(includeTrash).items

    suspend fun getGeneralNotesDetailed(includeTrash: Boolean = false): NoteQueryResult<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return NoteQueryResult(emptyList())
        return runCatching {
            val docs = notesCol()
                .whereEqualTo("contextType", NoteContextType.GENERAL.name)
                .whereEqualTo("creatorUid", uid)
                .whereEqualTo("privacyMode", NotePrivacyMode.PRIVATE_OWNER.name)
                .whereEqualTo("familyId", "")
                .get()
                .await()
                .documents
            val items = docs.mapNotNull { it.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = it.id) }
                .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
                .filter { NotePolicies.canViewNote(it, uid) }
            NoteQueryResult(items = items)
        }.getOrElse { err ->
            logNoteError("notes", "getGeneralNotes", err, "context=GENERAL")
            NoteQueryResult(items = emptyList(), error = err, failedQueries = 1)
        }
    }

    suspend fun getTreatmentNotes(
        treatment: Treatment,
        permCtx: EffectiveFamilyPermissionContext? = null,
        includeTrash: Boolean = false
    ): List<MedicalOrPersonalNote> =
        getTreatmentNotesDetailed(treatment, permCtx, includeTrash).items

    suspend fun getTreatmentNotesDetailed(
        treatment: Treatment,
        permCtx: EffectiveFamilyPermissionContext? = null,
        includeTrash: Boolean = false
    ): NoteQueryResult<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return NoteQueryResult(emptyList())
        if (treatment.treatmentId.isBlank()) return NoteQueryResult(emptyList())
        val tid = treatment.treatmentId
        val famId = treatment.familyId
        var firstError: Throwable? = null
        var failedCount = 0

        suspend fun runSubQuery(label: String, query: Query): Pair<List<com.google.firebase.firestore.DocumentSnapshot>, Throwable?> {
            return runCatching {
                query.get().await().documents to null
            }.getOrElse { err ->
                logNoteError("notes", "getTreatmentNotes_$label", err, "context=TREATMENT treatmentId=$tid familyId=$famId")
                emptyList<com.google.firebase.firestore.DocumentSnapshot>() to err
            }
        }

        val docs = if (famId.isBlank()) {
            val (res, err) = runSubQuery(
                "personal",
                notesCol()
                    .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                    .whereEqualTo("treatmentId", tid)
                    .whereEqualTo("familyId", "")
                    .whereEqualTo("creatorUid", uid)
                    .whereEqualTo("privacyMode", NotePrivacyMode.PRIVATE_OWNER.name)
            )
            if (err != null) {
                firstError = err
                failedCount++
            }
            res
        } else {
            coroutineScope {
                val mineDeferred = async {
                    runSubQuery(
                        "mine",
                        notesCol()
                            .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                            .whereEqualTo("treatmentId", tid)
                            .whereEqualTo("familyId", famId)
                            .whereEqualTo("creatorUid", uid)
                    )
                }
                val publicDeferred = async {
                    runSubQuery(
                        "public",
                        notesCol()
                            .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                            .whereEqualTo("treatmentId", tid)
                            .whereEqualTo("familyId", famId)
                            .whereEqualTo("privacyMode", NotePrivacyMode.FAMILY_PUBLIC.name)
                    )
                }
                val customDeferred = async {
                    runSubQuery(
                        "custom",
                        notesCol()
                            .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                            .whereEqualTo("treatmentId", tid)
                            .whereEqualTo("familyId", famId)
                            .whereEqualTo("privacyMode", NotePrivacyMode.FAMILY_CUSTOM.name)
                            .whereArrayContains("allowedUserIds", uid)
                    )
                }
                val results = listOf(mineDeferred.await(), publicDeferred.await(), customDeferred.await())
                results.forEach { (_, err) ->
                    if (err != null) {
                        if (firstError == null) firstError = err
                        failedCount++
                    }
                }
                results.flatMap { it.first }
            }
        }
        val items = docs
            .mapNotNull { it.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = it.id) }
            .distinctBy { it.noteId }
            .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
            .filter { NotePolicies.canViewNote(it, uid, treatment = treatment, treatmentPermCtx = permCtx) }
        return NoteQueryResult(items = items, error = firstError, failedQueries = failedCount)
    }

    suspend fun getFamilyChatNotes(
        family: Family,
        member: FamilyMember?,
        includeTrash: Boolean = false
    ): List<MedicalOrPersonalNote> =
        getFamilyChatNotesDetailed(family, member, includeTrash).items

    suspend fun getFamilyChatNotesDetailed(
        family: Family,
        member: FamilyMember?,
        includeTrash: Boolean = false
    ): NoteQueryResult<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return NoteQueryResult(emptyList())
        if (family.familyId.isBlank() || family.deleted || !family.chatActive) return NoteQueryResult(emptyList())
        val fid = family.familyId

        suspend fun runSubQuery(label: String, query: Query): Pair<List<com.google.firebase.firestore.DocumentSnapshot>, Throwable?> {
            return runCatching {
                query.get().await().documents to null
            }.getOrElse { err ->
                logNoteError("notes", "getFamilyChatNotes_$label", err, "context=FAMILY_CHAT familyId=$fid")
                emptyList<com.google.firebase.firestore.DocumentSnapshot>() to err
            }
        }

        var firstError: Throwable? = null
        var failedCount = 0
        val docs = coroutineScope {
            val mineDeferred = async {
                runSubQuery(
                    "mine",
                    notesCol()
                        .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                        .whereEqualTo("familyId", fid)
                        .whereEqualTo("creatorUid", uid)
                )
            }
            val publicDeferred = async {
                runSubQuery(
                    "public",
                    notesCol()
                        .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                        .whereEqualTo("familyId", fid)
                        .whereEqualTo("privacyMode", NotePrivacyMode.FAMILY_PUBLIC.name)
                )
            }
            val customDeferred = async {
                runSubQuery(
                    "custom",
                    notesCol()
                        .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                        .whereEqualTo("familyId", fid)
                        .whereEqualTo("privacyMode", NotePrivacyMode.FAMILY_CUSTOM.name)
                        .whereArrayContains("allowedUserIds", uid)
                )
            }
            val results = listOf(mineDeferred.await(), publicDeferred.await(), customDeferred.await())
            results.forEach { (_, err) ->
                if (err != null) {
                    if (firstError == null) firstError = err
                    failedCount++
                }
            }
            results.flatMap { it.first }
        }
        val items = docs
            .mapNotNull { it.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = it.id) }
            .distinctBy { it.noteId }
            .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
            .filter { NotePolicies.canViewNote(it, uid, family = family, familyMember = member) }
        return NoteQueryResult(items = items, error = firstError, failedQueries = failedCount)
    }

    /**
     * Consulta unificada para "Mis notas": exclusivamente notas creadas por el usuario autenticado
     * en los contextos a los que sigue teniendo acceso vigente.
     */
    suspend fun getMyAuthoredNotes(
        treatments: List<Treatment>,
        treatmentPerms: Map<String, EffectiveFamilyPermissionContext>,
        families: List<Family>,
        membersByFamily: Map<String, FamilyMember?>,
        includeTrash: Boolean = false
    ): List<MedicalOrPersonalNote> =
        getMyAuthoredNotesDetailed(treatments, treatmentPerms, families, membersByFamily, includeTrash).items

    suspend fun getMyAuthoredNotesDetailed(
        treatments: List<Treatment>,
        treatmentPerms: Map<String, EffectiveFamilyPermissionContext>,
        families: List<Family>,
        membersByFamily: Map<String, FamilyMember?>,
        includeTrash: Boolean = false
    ): NoteQueryResult<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return NoteQueryResult(emptyList())
        return coroutineScope {
            val generalDeferred = async { getGeneralNotesDetailed(includeTrash = includeTrash) }
            val treatmentDeferreds = treatments.filter { it.deletedAt == null && it.treatmentId.isNotBlank() }.map { tr ->
                async {
                    runCatching {
                        var query: Query = notesCol()
                            .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                            .whereEqualTo("treatmentId", tr.treatmentId)
                            .whereEqualTo("familyId", tr.familyId)
                            .whereEqualTo("creatorUid", uid)
                        if (tr.familyId.isBlank()) {
                            query = query.whereEqualTo("privacyMode", NotePrivacyMode.PRIVATE_OWNER.name)
                        }
                        val items = query.get().await().documents
                            .mapNotNull { it.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = it.id) }
                            .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
                            .filter {
                                val ctx = tr.familyId.takeIf { f -> f.isNotBlank() }?.let { treatmentPerms[it] }
                                NotePolicies.canViewNote(it, uid, treatment = tr, treatmentPermCtx = ctx)
                            }
                        NoteQueryResult(items = items)
                    }.getOrElse { err ->
                        logNoteError("notes", "getMyAuthoredNotes_treatment", err, "treatmentId=${tr.treatmentId} familyId=${tr.familyId}")
                        NoteQueryResult(items = emptyList(), error = err, failedQueries = 1)
                    }
                }
            }
            val chatDeferreds = families.filter { !it.deleted && it.chatActive && it.familyId.isNotBlank() }.map { fam ->
                async {
                    runCatching {
                        val items = notesCol()
                            .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                            .whereEqualTo("familyId", fam.familyId)
                            .whereEqualTo("creatorUid", uid)
                            .get().await().documents
                            .mapNotNull { it.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = it.id) }
                            .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
                            .filter { NotePolicies.canViewNote(it, uid, family = fam, familyMember = membersByFamily[fam.familyId]) }
                        NoteQueryResult(items = items)
                    }.getOrElse { err ->
                        logNoteError("notes", "getMyAuthoredNotes_chat", err, "familyId=${fam.familyId}")
                        NoteQueryResult(items = emptyList(), error = err, failedQueries = 1)
                    }
                }
            }

            val allResults = listOf(generalDeferred.await()) +
                treatmentDeferreds.awaitAll() +
                chatDeferreds.awaitAll()
            val firstError = allResults.firstOrNull { it.error != null }?.error
            val totalFailed = allResults.sumOf { it.failedQueries }
            val all = allResults.flatMap { it.items }
                .distinctBy { it.noteId }
                .filter { it.creatorUid == uid }
            NoteQueryResult(items = all, error = firstError, failedQueries = totalFailed)
        }
    }

    suspend fun getGroupsForContext(
        contextType: NoteContextType,
        treatmentId: String = "",
        familyId: String = "",
        includeTrash: Boolean = false
    ): List<NoteGroup> =
        getGroupsForContextDetailed(contextType, treatmentId, familyId, includeTrash).items

    suspend fun getGroupsForContextDetailed(
        contextType: NoteContextType,
        treatmentId: String = "",
        familyId: String = "",
        includeTrash: Boolean = false
    ): NoteQueryResult<NoteGroup> {
        val uid = getCurrentUserId() ?: return NoteQueryResult(emptyList())
        if (contextType == NoteContextType.TREATMENT && treatmentId.isBlank()) return NoteQueryResult(emptyList())
        if (contextType == NoteContextType.FAMILY_CHAT && familyId.isBlank()) return NoteQueryResult(emptyList())
        return runCatching {
            val snap = when (contextType) {
                NoteContextType.GENERAL -> groupsCol()
                    .whereEqualTo("contextType", NoteContextType.GENERAL.name)
                    .whereEqualTo("creatorUid", uid)
                    .whereEqualTo("familyId", "")
                    .get().await()
                NoteContextType.TREATMENT -> groupsCol()
                    .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                    .whereEqualTo("treatmentId", treatmentId)
                    .get().await()
                NoteContextType.FAMILY_CHAT -> groupsCol()
                    .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                    .whereEqualTo("familyId", familyId)
                    .get().await()
            }
            val items = snap.documents
                .mapNotNull { it.toObject(NoteGroup::class.java)?.copy(groupId = it.id) }
                .filter { includeTrash || NotePolicies.parseStatus(it.status) == NoteStatus.ACTIVE }
                .sortedWith(compareBy<NoteGroup> { it.archived }.thenBy { it.sortOrder }.thenBy { it.name.lowercase() })
            NoteQueryResult(items = items)
        }.getOrElse { err ->
            logNoteError("note_groups", "getGroupsForContext", err, "context=${contextType.name} treatmentId=$treatmentId familyId=$familyId")
            NoteQueryResult(items = emptyList(), error = err, failedQueries = 1)
        }
    }

    suspend fun getAllAccessibleGroups(
        treatments: List<Treatment>,
        families: List<Family>,
        includeTrash: Boolean = false
    ): List<NoteGroup> =
        getAllAccessibleGroupsDetailed(treatments, families, includeTrash).items

    suspend fun getAllAccessibleGroupsDetailed(
        treatments: List<Treatment>,
        families: List<Family>,
        includeTrash: Boolean = false
    ): NoteQueryResult<NoteGroup> {
        return coroutineScope {
            val gen = async { getGroupsForContextDetailed(NoteContextType.GENERAL, includeTrash = includeTrash) }
            val trs = treatments.filter { it.deletedAt == null && it.treatmentId.isNotBlank() }.map { tr ->
                async { getGroupsForContextDetailed(NoteContextType.TREATMENT, treatmentId = tr.treatmentId, familyId = tr.familyId, includeTrash = includeTrash) }
            }
            val chs = families.filter { !it.deleted && it.chatActive && it.familyId.isNotBlank() }.map { fam ->
                async { getGroupsForContextDetailed(NoteContextType.FAMILY_CHAT, familyId = fam.familyId, includeTrash = includeTrash) }
            }
            val allResults = listOf(gen.await()) + trs.awaitAll() + chs.awaitAll()
            val items = allResults.flatMap { it.items }.distinctBy { it.groupId }
            NoteQueryResult(
                items = items,
                error = allResults.firstOrNull { it.error != null }?.error,
                failedQueries = allResults.sumOf { it.failedQueries }
            )
        }
    }

    suspend fun getNoteRevisions(noteId: String): List<NoteRevision> =
        getNoteRevisionsDetailed(noteId).items

    suspend fun getNoteRevisionsDetailed(noteId: String): NoteQueryResult<NoteRevision> {
        if (noteId.isBlank()) return NoteQueryResult(emptyList())
        return runCatching {
            val items = revisionsCol(noteId)
                .orderBy("timestampMillis", Query.Direction.DESCENDING)
                .limit(100L)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(NoteRevision::class.java)?.copy(revisionId = it.id) }
            NoteQueryResult(items = items)
        }.getOrElse { err ->
            logNoteError("notes/$noteId/revisions", "getNoteRevisions", err, "noteId=$noteId")
            NoteQueryResult(items = emptyList(), error = err, failedQueries = 1)
        }
    }

    // ==================== CREACIÓN Y EDICIÓN ATÓMICA ====================

    suspend fun createNote(
        contextType: NoteContextType,
        title: String,
        content: String,
        colorKey: String = "DEFAULT",
        groupId: String = "",
        requestedPrivacyMode: NotePrivacyMode = NotePrivacyMode.PRIVATE_OWNER,
        requestedAllowedUserIds: List<String> = emptyList(),
        attachedLinks: List<NoteLinkAttachment> = emptyList(),
        reminderEnabled: Boolean = false,
        reminderAtMillis: Long? = null,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null,
        validMemberUids: Set<String> = emptySet()
    ): Result<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        NotePolicies.validateNoteDraft(title, content, attachedLinks)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        if (!NotePolicies.canCreateNoteInContext(uid, contextType, treatment, treatmentPermCtx, family, familyMember)) {
            return Result.failure(SecurityException("No tienes permiso para crear notas en este contexto."))
        }
        val (effectivePrivacy, cleanAllowed) = NotePolicies.enforceContextualPrivacy(
            context = contextType,
            requestedMode = requestedPrivacyMode,
            requestedAllowedUids = requestedAllowedUserIds,
            creatorUid = uid,
            treatment = treatment,
            validMemberUids = validMemberUids
        )
        val actorName = getCurrentActorName(uid)
        val now = System.currentTimeMillis()
        val noteId = notesCol().document().id
        val revId = "rev_${now}_${UUID.randomUUID().toString().take(6)}"

        val effectiveFamilyId = when (contextType) {
            NoteContextType.GENERAL -> ""
            NoteContextType.TREATMENT -> treatment?.familyId.orEmpty()
            NoteContextType.FAMILY_CHAT -> family?.familyId.orEmpty()
        }
        val effectiveFamilyName = when (contextType) {
            NoteContextType.GENERAL -> ""
            NoteContextType.FAMILY_CHAT -> family?.name.orEmpty()
            NoteContextType.TREATMENT -> if (effectiveFamilyId.isNotBlank()) family?.name.orEmpty() else ""
        }
        val note = MedicalOrPersonalNote(
            noteId = noteId,
            title = title.trim(),
            content = content.trim(),
            contextType = contextType.name,
            treatmentId = if (contextType == NoteContextType.TREATMENT) treatment?.treatmentId.orEmpty() else "",
            treatmentName = if (contextType == NoteContextType.TREATMENT) treatment?.nombre.orEmpty() else "",
            familyId = effectiveFamilyId,
            familyName = effectiveFamilyName,
            creatorUid = uid,
            creatorName = actorName,
            lastModifiedByUid = uid,
            lastModifiedByName = actorName,
            createdAt = now,
            updatedAt = now,
            privacyMode = effectivePrivacy.name,
            allowedUserIds = cleanAllowed,
            colorKey = colorKey.ifBlank { "DEFAULT" },
            groupId = groupId.trim(),
            previousGroupId = groupId.trim(),
            attachedLinks = attachedLinks,
            status = NoteStatus.ACTIVE.name,
            reminderEnabled = reminderEnabled && reminderAtMillis != null,
            reminderAtMillis = if (reminderEnabled) reminderAtMillis else null,
            reminderNotificationId = noteId.hashCode(),
            version = 1
        )
        val initialRevision = NoteRevision(
            revisionId = revId,
            noteId = noteId,
            versionNumber = 1,
            revisionType = NoteRevisionType.CREATED.name,
            actorUid = uid,
            actorName = actorName,
            timestampMillis = now,
            newTitle = note.title,
            newContent = note.content,
            newColorKey = note.colorKey,
            newGroupId = note.groupId,
            newPrivacyMode = note.privacyMode,
            newAllowedUserIds = note.allowedUserIds,
            summary = "Nota creada"
        )

        return try {
            val batch = db.batch()
            batch.set(notesCol().document(noteId), note)
            batch.set(revisionsCol(noteId).document(revId), initialRevision)
            batch.commit().await()
            mainRepo.saveAuditLog(
                action = "create_note",
                entityType = "note",
                entityId = noteId,
                entityName = if (effectivePrivacy == NotePrivacyMode.PRIVATE_OWNER) "Nota privada" else note.title,
                familyId = effectiveFamilyId,
                details = "Nota creada en ${contextType.label}"
            )
            Result.success(note)
        } catch (e: Exception) {
            logNoteError("notes", "createNote", e, "context=${contextType.name} familyId=$effectiveFamilyId treatmentId=${note.treatmentId}")
            Result.failure(IllegalStateException(describeNoteError(e, "crear la nota"), e))
        }
    }

    suspend fun updateNoteWithRevisions(
        noteId: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null,
        validMemberUids: Set<String> = emptySet(),
        transform: (MedicalOrPersonalNote, Long, String, String) -> MedicalOrPersonalNote
    ): Result<Pair<MedicalOrPersonalNote, MedicalOrPersonalNote>> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val noteRef = notesCol().document(noteId)

        return try {
            val pair = db.runTransaction { tx ->
                val snap = tx.get(noteRef)
                val current = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                    ?: throw IllegalStateException("La nota no existe.")
                if (!NotePolicies.canEditNote(current, uid, treatment, treatmentPermCtx, family, familyMember)) {
                    throw SecurityException("No tienes permiso para modificar esta nota.")
                }
                val now = System.currentTimeMillis()
                val draft = transform(current, now, uid, actorName)
                NotePolicies.validateNoteDraft(draft.title, draft.content, draft.attachedLinks)?.let {
                    throw IllegalArgumentException(it)
                }

                val requestedPrivacy = NotePolicies.parsePrivacy(draft.privacyMode)
                val (finalPrivacy, finalAllowed) = if (
                    draft.privacyMode != current.privacyMode || draft.allowedUserIds != current.allowedUserIds
                ) {
                    if (!NotePolicies.canChangePrivacy(current, uid, treatment)) {
                        throw SecurityException("Solo el creador puede modificar la privacidad de esta nota.")
                    }
                    NotePolicies.enforceContextualPrivacy(
                        context = NotePolicies.parseContext(current.contextType),
                        requestedMode = requestedPrivacy,
                        requestedAllowedUids = draft.allowedUserIds,
                        creatorUid = current.creatorUid,
                        treatment = treatment,
                        validMemberUids = validMemberUids
                    )
                } else {
                    NotePolicies.parsePrivacy(current.privacyMode) to current.allowedUserIds
                }

                val nextNote = draft.copy(
                    noteId = current.noteId,
                    contextType = current.contextType,
                    treatmentId = current.treatmentId,
                    familyId = current.familyId,
                    creatorUid = current.creatorUid,
                    creatorName = current.creatorName,
                    createdAt = current.createdAt,
                    createdAtServer = current.createdAtServer,
                    privacyMode = finalPrivacy.name,
                    allowedUserIds = finalAllowed,
                    title = draft.title.trim(),
                    content = draft.content.trim(),
                    updatedAt = now,
                    updatedAtServer = null,
                    lastModifiedByUid = uid,
                    lastModifiedByName = actorName,
                    version = current.version + 1
                )

                val revs = NotePolicies.buildUpdateRevisions(
                    before = current,
                    after = nextNote,
                    actorUid = uid,
                    actorName = actorName,
                    nowMillis = now
                )

                tx.set(noteRef, nextNote)
                revs.forEach { rev ->
                    tx.set(revisionsCol(noteId).document(rev.revisionId), rev)
                }
                current to nextNote
            }.await()
            Result.success(pair)
        } catch (e: Exception) {
            logNoteError("notes", "updateNoteWithRevisions", e, "noteId=$noteId")
            Result.failure(IllegalStateException(describeNoteError(e, "actualizar la nota"), e))
        }
    }

    suspend fun restoreVersion(
        noteId: String,
        revision: NoteRevision,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Result<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val noteRef = notesCol().document(noteId)
        return try {
            val restored = db.runTransaction { tx ->
                val snap = tx.get(noteRef)
                val current = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                    ?: throw IllegalStateException("La nota no existe.")
                if (!NotePolicies.canEditNote(current, uid, treatment, treatmentPermCtx, family, familyMember)) {
                    throw SecurityException("No tienes permiso para restaurar versiones de esta nota.")
                }
                val targetTitle = revision.previousTitle.ifBlank { revision.newTitle }.ifBlank { current.title }
                val targetContent = revision.previousContent.ifBlank { revision.newContent }
                val targetColor = revision.previousColorKey.ifBlank { current.colorKey }
                val now = System.currentTimeMillis()
                val nextNote = current.copy(
                    title = targetTitle,
                    content = targetContent,
                    colorKey = targetColor,
                    updatedAt = now,
                    updatedAtServer = null,
                    lastModifiedByUid = uid,
                    lastModifiedByName = actorName,
                    version = current.version + 1
                )
                val revDoc = NoteRevision(
                    revisionId = "rev_${now}_restore",
                    noteId = noteId,
                    versionNumber = nextNote.version,
                    revisionType = NoteRevisionType.VERSION_RESTORED.name,
                    actorUid = uid,
                    actorName = actorName,
                    timestampMillis = now,
                    previousTitle = current.title,
                    newTitle = nextNote.title,
                    previousContent = current.content,
                    newContent = nextNote.content,
                    previousColorKey = current.colorKey,
                    newColorKey = nextNote.colorKey,
                    summary = "Restaurada versión #${revision.versionNumber}"
                )
                tx.set(noteRef, nextNote)
                tx.set(revisionsCol(noteId).document(revDoc.revisionId), revDoc)
                nextNote
            }.await()
            Result.success(restored)
        } catch (e: Exception) {
            logNoteError("notes", "restoreVersion", e, "noteId=$noteId")
            Result.failure(IllegalStateException(describeNoteError(e, "restaurar la versión"), e))
        }
    }

    // ==================== PAPELERA, DESHACER Y PRIVATIZACIÓN ====================

    suspend fun moveToTrash(
        noteId: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Result<Pair<MedicalOrPersonalNote, MedicalOrPersonalNote>> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val noteRef = notesCol().document(noteId)
        return try {
            val resultPair = db.runTransaction { tx ->
                val snap = tx.get(noteRef)
                val current = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                    ?: throw IllegalStateException("La nota no existe.")
                if (!NotePolicies.canMoveToTrash(current, uid, treatment, treatmentPermCtx, family, familyMember)) {
                    throw SecurityException("No tienes permiso para eliminar esta nota.")
                }
                val now = System.currentTimeMillis()
                val scope = if (NotePolicies.parsePrivacy(current.privacyMode) == NotePrivacyMode.PRIVATE_OWNER) {
                    NoteDeleteScope.PERSONAL.name
                } else {
                    NoteDeleteScope.CONTEXT_SHARED.name
                }
                val trashed = current.copy(
                    status = NoteStatus.IN_TRASH.name,
                    previousGroupId = current.groupId,
                    deletedAt = now,
                    deletedByUid = uid,
                    deletedByName = actorName,
                    deleteScope = scope,
                    trashExpiresAt = NotePolicies.computeTrashExpiryMillis(now),
                    reminderEnabled = false,
                    updatedAt = now,
                    updatedAtServer = null,
                    lastModifiedByUid = uid,
                    lastModifiedByName = actorName,
                    version = current.version + 1
                )
                val rev = NoteRevision(
                    revisionId = "rev_${now}_trash",
                    noteId = noteId,
                    versionNumber = trashed.version,
                    revisionType = NoteRevisionType.MOVED_TO_TRASH.name,
                    actorUid = uid,
                    actorName = actorName,
                    timestampMillis = now,
                    summary = "Enviada a papelera (${if (scope == NoteDeleteScope.PERSONAL.name) "personal" else "compartida"})"
                )
                tx.set(noteRef, trashed)
                tx.set(revisionsCol(noteId).document(rev.revisionId), rev)
                current to trashed
            }.await()
            Result.success(resultPair)
        } catch (e: Exception) {
            logNoteError("notes", "moveToTrash", e, "noteId=$noteId")
            Result.failure(IllegalStateException(describeNoteError(e, "mover la nota a la papelera"), e))
        }
    }

    suspend fun restoreFromTrash(
        noteId: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Result<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val noteRef = notesCol().document(noteId)
        return try {
            // Comprobar si el grupo original sigue activo
            val existingSnap = noteRef.get().await()
            val existing = existingSnap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = existingSnap.id)
                ?: return Result.failure(IllegalStateException("La nota no existe en papelera."))
            val candidateGroupId = existing.previousGroupId.ifBlank { existing.groupId }
            val keepGroupId = if (candidateGroupId.isNotBlank()) {
                val grpSnap = runCatching { groupsCol().document(candidateGroupId).get().await() }.getOrNull()
                val grp = grpSnap?.toObject(NoteGroup::class.java)
                if (grp != null && NotePolicies.parseStatus(grp.status) == NoteStatus.ACTIVE) candidateGroupId else ""
            } else ""

            val restored = db.runTransaction { tx ->
                val snap = tx.get(noteRef)
                val current = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                    ?: throw IllegalStateException("La nota no existe.")
                if (!NotePolicies.canRestoreOrPurgeFromTrash(current, uid, treatment, treatmentPermCtx, family, familyMember)) {
                    throw SecurityException("No tienes permisos vigentes para restaurar esta nota.")
                }
                val now = System.currentTimeMillis()
                val next = current.copy(
                    status = NoteStatus.ACTIVE.name,
                    groupId = keepGroupId,
                    deletedAt = null,
                    deletedByUid = "",
                    deletedByName = "",
                    deleteScope = NoteDeleteScope.NONE.name,
                    trashExpiresAt = null,
                    updatedAt = now,
                    updatedAtServer = null,
                    lastModifiedByUid = uid,
                    lastModifiedByName = actorName,
                    version = current.version + 1
                )
                val rev = NoteRevision(
                    revisionId = "rev_${now}_untrash",
                    noteId = noteId,
                    versionNumber = next.version,
                    revisionType = NoteRevisionType.RESTORED_FROM_TRASH.name,
                    actorUid = uid,
                    actorName = actorName,
                    timestampMillis = now,
                    previousGroupId = current.groupId,
                    newGroupId = keepGroupId,
                    summary = "Restaurada desde papelera"
                )
                tx.set(noteRef, next)
                tx.set(revisionsCol(noteId).document(rev.revisionId), rev)
                next
            }.await()
            Result.success(restored)
        } catch (e: Exception) {
            logNoteError("notes", "restoreFromTrash", e, "noteId=$noteId")
            Result.failure(IllegalStateException(describeNoteError(e, "restaurar la nota desde la papelera"), e))
        }
    }

    suspend fun undoNoteSnapshot(
        previousNote: MedicalOrPersonalNote,
        expectedVersionAfterAction: Int
    ): Result<MedicalOrPersonalNote> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val noteRef = notesCol().document(previousNote.noteId)
        return try {
            val reverted = db.runTransaction { tx ->
                val snap = tx.get(noteRef)
                val current = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                    ?: throw IllegalStateException("La nota ya no existe.")
                if (current.version != expectedVersionAfterAction) {
                    throw IllegalStateException("Otro cambio más reciente impide deshacer esta acción.")
                }
                val now = System.currentTimeMillis()
                val restored = previousNote.copy(
                    updatedAt = now,
                    updatedAtServer = null,
                    lastModifiedByUid = uid,
                    lastModifiedByName = actorName,
                    version = current.version + 1
                )
                val rev = NoteRevision(
                    revisionId = "rev_${now}_undo",
                    noteId = previousNote.noteId,
                    versionNumber = restored.version,
                    revisionType = NoteRevisionType.VERSION_RESTORED.name,
                    actorUid = uid,
                    actorName = actorName,
                    timestampMillis = now,
                    previousTitle = current.title,
                    newTitle = restored.title,
                    previousContent = current.content,
                    newContent = restored.content,
                    previousColorKey = current.colorKey,
                    newColorKey = restored.colorKey,
                    previousGroupId = current.groupId,
                    newGroupId = restored.groupId,
                    summary = "Operación revertida con Deshacer"
                )
                tx.set(noteRef, restored)
                tx.set(revisionsCol(previousNote.noteId).document(rev.revisionId), rev)
                restored
            }.await()
            Result.success(reverted)
        } catch (e: Exception) {
            logNoteError("notes", "undoNoteSnapshot", e, "noteId=${previousNote.noteId}")
            Result.failure(IllegalStateException(describeNoteError(e, "deshacer el cambio"), e))
        }
    }

    suspend fun permanentlyDeleteNote(
        noteId: String,
        treatment: Treatment? = null,
        treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        family: Family? = null,
        familyMember: FamilyMember? = null
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val snap = notesCol().document(noteId).get().await()
            val note = snap.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = snap.id)
                ?: return Result.success(Unit)
            if (!NotePolicies.canRestoreOrPurgeFromTrash(note, uid, treatment, treatmentPermCtx, family, familyMember)) {
                throw SecurityException("No tienes permiso para eliminar definitivamente esta nota.")
            }
            val revDocs = revisionsCol(noteId).get().await().documents
            revDocs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { d -> batch.delete(d.reference) }
                batch.commit().await()
            }
            notesCol().document(noteId).delete().await()
            mainRepo.saveAuditLog(
                action = "purge_note",
                entityType = "note",
                entityId = noteId,
                entityName = "Nota eliminada definitivamente",
                familyId = note.familyId,
                details = "Eliminación definitiva desde papelera (${note.contextType})."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logNoteError("notes", "permanentlyDeleteNote", e, "noteId=$noteId")
            Result.failure(IllegalStateException(describeNoteError(e, "eliminar definitivamente la nota"), e))
        }
    }

    /**
     * Garantiza que al pasar un tratamiento de familiar -> privado todas sus notas
     * queden restringidas inmediatamente al propietario y registren auditoría.
     */
    suspend fun privatizeNotesForTreatment(
        treatmentId: String,
        previousFamilyId: String = ""
    ): Int {
        val uid = getCurrentUserId() ?: return 0
        if (treatmentId.isBlank()) return 0
        val actorName = getCurrentActorName(uid)
        val now = System.currentTimeMillis()
        var updatedCount = 0
        val docs = runCatching {
            var query: Query = notesCol()
                .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("creatorUid", uid)
            if (previousFamilyId.isNotBlank()) {
                query = query.whereEqualTo("familyId", previousFamilyId)
            }
            query.get().await().documents
        }.onFailure { err ->
            logNoteError("notes", "privatizeNotesForTreatment_query", err, "treatmentId=$treatmentId prevFamilyId=$previousFamilyId")
        }.getOrDefault(emptyList())

        docs.forEach { doc ->
            val note = doc.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = doc.id) ?: return@forEach
            val needsPrivatization = note.familyId.isNotBlank() ||
                note.privacyMode != NotePrivacyMode.PRIVATE_OWNER.name ||
                note.allowedUserIds.isNotEmpty()
            if (!needsPrivatization) return@forEach
            runCatching {
                val nextVersion = note.version + 1
                doc.reference.update(
                    mapOf(
                        "familyId" to "",
                        "familyName" to "",
                        "privacyMode" to NotePrivacyMode.PRIVATE_OWNER.name,
                        "allowedUserIds" to emptyList<String>(),
                        "updatedAt" to now,
                        "lastModifiedByUid" to uid,
                        "lastModifiedByName" to actorName,
                        "version" to nextVersion
                    )
                ).await()
                val rev = NoteRevision(
                    revisionId = "rev_${now}_priv",
                    noteId = doc.id,
                    versionNumber = nextVersion,
                    revisionType = NoteRevisionType.PRIVATIZED_BY_TREATMENT.name,
                    actorUid = uid,
                    actorName = actorName,
                    timestampMillis = now,
                    previousPrivacyMode = note.privacyMode,
                    newPrivacyMode = NotePrivacyMode.PRIVATE_OWNER.name,
                    previousAllowedUserIds = note.allowedUserIds,
                    newAllowedUserIds = emptyList(),
                    summary = "Nota restringida a privada al desvincular tratamiento de familia"
                )
                revisionsCol(doc.id).document(rev.revisionId).set(rev).await()
                updatedCount++
            }.onFailure { err ->
                Log.w("NoteRepo", "Failed to privatize note ${doc.id}: ${err.message}")
            }
        }
        return updatedCount
    }

    // ==================== GRUPOS DE NOTAS ====================

    suspend fun createGroup(
        contextType: NoteContextType,
        name: String,
        colorKey: String = "DEFAULT",
        treatmentId: String = "",
        familyId: String = ""
    ): Result<NoteGroup> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        NotePolicies.validateGroupName(name)?.let {
            return Result.failure(IllegalArgumentException(it))
        }
        val actorName = getCurrentActorName(uid)
        val now = System.currentTimeMillis()
        val groupId = groupsCol().document().id
        val group = NoteGroup(
            groupId = groupId,
            name = name.trim(),
            colorKey = colorKey.ifBlank { "DEFAULT" },
            contextType = contextType.name,
            treatmentId = if (contextType == NoteContextType.TREATMENT) treatmentId else "",
            familyId = when (contextType) {
                NoteContextType.GENERAL -> ""
                NoteContextType.FAMILY_CHAT -> familyId
                NoteContextType.TREATMENT -> familyId
            },
            creatorUid = uid,
            creatorName = actorName,
            lastModifiedByUid = uid,
            archived = false,
            status = NoteStatus.ACTIVE.name,
            createdAt = now,
            updatedAt = now
        )
        return try {
            groupsCol().document(groupId).set(group).await()
            Result.success(group)
        } catch (e: Exception) {
            logNoteError("note_groups", "createGroup", e, "context=${contextType.name} familyId=$familyId treatmentId=$treatmentId")
            Result.failure(IllegalStateException(describeNoteError(e, "crear el grupo de notas"), e))
        }
    }

    suspend fun updateGroup(
        groupId: String,
        newName: String? = null,
        newColorKey: String? = null,
        archived: Boolean? = null
    ): Result<NoteGroup> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        if (newName != null) {
            NotePolicies.validateGroupName(newName)?.let { return Result.failure(IllegalArgumentException(it)) }
        }
        val ref = groupsCol().document(groupId)
        return try {
            val updated = db.runTransaction { tx ->
                val snap = tx.get(ref)
                val current = snap.toObject(NoteGroup::class.java)?.copy(groupId = snap.id)
                    ?: throw IllegalStateException("El grupo no existe.")
                val now = System.currentTimeMillis()
                val next = current.copy(
                    name = newName?.trim() ?: current.name,
                    colorKey = newColorKey ?: current.colorKey,
                    archived = archived ?: current.archived,
                    lastModifiedByUid = uid,
                    updatedAt = now
                )
                tx.set(ref, next)
                next
            }.await()
            Result.success(updated)
        } catch (e: Exception) {
            logNoteError("note_groups", "updateGroup", e, "groupId=$groupId")
            Result.failure(IllegalStateException(describeNoteError(e, "actualizar el grupo de notas"), e))
        }
    }

    /**
     * Envía un grupo a papelera y desvincula sus notas activas hacia "Sin grupo"
     * SIN eliminar automáticamente ninguna nota.
     */
    suspend fun moveGroupToTrash(groupId: String): Result<NoteGroup> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val now = System.currentTimeMillis()
        return try {
            val snap = groupsCol().document(groupId).get().await()
            val grp = snap.toObject(NoteGroup::class.java)?.copy(groupId = snap.id)
                ?: return Result.failure(IllegalStateException("Grupo no encontrado."))
            val trashed = grp.copy(
                status = NoteStatus.IN_TRASH.name,
                deletedAt = now,
                deletedByUid = uid,
                deletedByName = actorName,
                trashExpiresAt = NotePolicies.computeTrashExpiryMillis(now),
                lastModifiedByUid = uid,
                updatedAt = now
            )
            groupsCol().document(groupId).set(trashed).await()
            unassignNotesFromGroup(trashed, uid, actorName, now)
            Result.success(trashed)
        } catch (e: Exception) {
            logNoteError("note_groups", "moveGroupToTrash", e, "groupId=$groupId")
            Result.failure(IllegalStateException(describeNoteError(e, "mover el grupo a la papelera"), e))
        }
    }

    suspend fun restoreGroupFromTrash(groupId: String): Result<NoteGroup> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val now = System.currentTimeMillis()
        return try {
            val snap = groupsCol().document(groupId).get().await()
            val grp = snap.toObject(NoteGroup::class.java)?.copy(groupId = snap.id)
                ?: return Result.failure(IllegalStateException("Grupo no encontrado."))
            val restored = grp.copy(
                status = NoteStatus.ACTIVE.name,
                deletedAt = null,
                deletedByUid = "",
                deletedByName = "",
                trashExpiresAt = null,
                lastModifiedByUid = uid,
                updatedAt = now
            )
            groupsCol().document(groupId).set(restored).await()
            Result.success(restored)
        } catch (e: Exception) {
            logNoteError("note_groups", "restoreGroupFromTrash", e, "groupId=$groupId")
            Result.failure(IllegalStateException(describeNoteError(e, "restaurar el grupo"), e))
        }
    }

    suspend fun permanentlyDeleteGroup(groupId: String): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val actorName = getCurrentActorName(uid)
        val now = System.currentTimeMillis()
        return try {
            val snap = groupsCol().document(groupId).get().await()
            val grp = snap.toObject(NoteGroup::class.java)?.copy(groupId = snap.id)
            if (grp != null) {
                unassignNotesFromGroup(grp, uid, actorName, now)
            }
            groupsCol().document(groupId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            logNoteError("note_groups", "permanentlyDeleteGroup", e, "groupId=$groupId")
            Result.failure(IllegalStateException(describeNoteError(e, "eliminar definitivamente el grupo"), e))
        }
    }

    private suspend fun unassignNotesFromGroup(group: NoteGroup, uid: String, actorName: String, now: Long) {
        val contextType = NotePolicies.parseContext(group.contextType)
        val baseQuery: Query = when (contextType) {
            NoteContextType.GENERAL -> notesCol()
                .whereEqualTo("contextType", NoteContextType.GENERAL.name)
                .whereEqualTo("creatorUid", uid)
                .whereEqualTo("privacyMode", NotePrivacyMode.PRIVATE_OWNER.name)
                .whereEqualTo("familyId", "")
                .whereEqualTo("groupId", group.groupId)
            NoteContextType.TREATMENT -> {
                if (group.treatmentId.isBlank()) return
                notesCol()
                    .whereEqualTo("contextType", NoteContextType.TREATMENT.name)
                    .whereEqualTo("treatmentId", group.treatmentId)
                    .whereEqualTo("familyId", group.familyId)
                    .whereEqualTo("creatorUid", uid)
                    .whereEqualTo("groupId", group.groupId)
            }
            NoteContextType.FAMILY_CHAT -> {
                if (group.familyId.isBlank()) return
                notesCol()
                    .whereEqualTo("contextType", NoteContextType.FAMILY_CHAT.name)
                    .whereEqualTo("familyId", group.familyId)
                    .whereEqualTo("creatorUid", uid)
                    .whereEqualTo("groupId", group.groupId)
            }
        }
        val linkedNotes = runCatching {
            baseQuery.get().await().documents
        }.onFailure { err ->
            logNoteError("notes", "unassignNotesFromGroup_query", err, "groupId=${group.groupId} context=${contextType.name}")
        }.getOrDefault(emptyList())
        linkedNotes.forEach { d ->
            val n = d.toObject(MedicalOrPersonalNote::class.java)?.copy(noteId = d.id) ?: return@forEach
            runCatching {
                val nextVer = n.version + 1
                d.reference.update(
                    mapOf(
                        "groupId" to "",
                        "previousGroupId" to group.groupId,
                        "updatedAt" to now,
                        "lastModifiedByUid" to uid,
                        "lastModifiedByName" to actorName,
                        "version" to nextVer
                    )
                ).await()
            }.onFailure { err ->
                logNoteError("notes", "unassignNotesFromGroup_update", err, "noteId=${d.id} groupId=${group.groupId}")
            }
        }
    }
}
