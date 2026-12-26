package com.feliz.medfamilia.data.repository

import android.util.Log
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalOrPersonalNote
import com.feliz.medfamilia.data.model.NoteContextType
import com.feliz.medfamilia.data.model.NoteDeleteScope
import com.feliz.medfamilia.data.model.NoteGroup
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.util.NotePolicies
import com.feliz.medfamilia.util.TreatmentPolicies
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class TrashItemType(val label: String) {
    NOTE("Nota"),
    NOTE_GROUP("Grupo de notas"),
    TREATMENT("Tratamiento"),
    THERAPY("Terapia")
}

data class TrashItem(
    val id: String,
    val type: TrashItemType,
    val title: String,
    val subtitle: String,
    val originLabel: String,
    val deleteScope: NoteDeleteScope,
    val deletedAtMillis: Long,
    val expiresAtMillis: Long,
    val daysRemaining: Int,
    val isExpired: Boolean,
    val deletedByUid: String,
    val deletedByName: String,
    val canRestore: Boolean,
    val canPermanentlyDelete: Boolean,
    val permanentDeleteSupported: Boolean,
    val noteRef: MedicalOrPersonalNote? = null,
    val groupRef: NoteGroup? = null,
    val treatmentRef: Treatment? = null,
    val therapyRef: Therapy? = null
)

data class TrashLoadResult(
    val items: List<TrashItem>,
    val autoPurgedExpiredCount: Int = 0
)

class TrashRepository(
    private val mainRepo: FirebaseRepository = FirebaseRepository(),
    private val noteRepo: NoteRepository = NoteRepository(mainRepo),
    private val therapyRepo: TherapyRepository = TherapyRepository(mainRepo)
) {

    suspend fun loadUnifiedTrash(autoPurgeExpired: Boolean = true): TrashLoadResult {
        val uid = mainRepo.getCurrentUserId() ?: return TrashLoadResult(emptyList(), 0)
        val now = System.currentTimeMillis()

        val families = mainRepo.getUserFamilies()
        val permsMap = mainRepo.getAllMyFamilyPermissions()
        val personalTreatments = mainRepo.getTreatments("")
        val familyTreatments = coroutineScope {
            families.map { fam ->
                async { runCatching { mainRepo.getTreatments(fam.familyId) }.getOrDefault(emptyList()) }
            }.awaitAll().flatten()
        }
        val allActiveTreatments = (personalTreatments + familyTreatments).distinctBy { it.treatmentId }
        val treatmentsMap = allActiveTreatments.associateBy { it.treatmentId }
        val membersByFam = coroutineScope {
            families.map { fam ->
                async {
                    val mems = runCatching { mainRepo.getFamilyMembers(fam.familyId) }.getOrDefault(emptyList())
                    fam.familyId to mems.firstOrNull { it.uid == uid }
                }
            }.awaitAll().toMap()
        }
        val familiesMap = families.associateBy { it.familyId }

        val authoredTrashNotes = noteRepo.getMyAuthoredNotes(
            treatments = allActiveTreatments,
            treatmentPerms = permsMap,
            families = families,
            membersByFamily = membersByFam,
            includeTrash = true
        )
        val treatmentSharedTrash = coroutineScope {
            allActiveTreatments.map { tr ->
                async {
                    val ctx = tr.familyId.takeIf { it.isNotBlank() }?.let { permsMap[it] }
                    runCatching { noteRepo.getTreatmentNotes(tr, ctx, includeTrash = true) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
        val chatSharedTrash = coroutineScope {
            families.map { fam ->
                async {
                    val mem = membersByFam[fam.familyId]
                    runCatching { noteRepo.getFamilyChatNotes(fam, mem, includeTrash = true) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

        val allCandidateNotes = (authoredTrashNotes + treatmentSharedTrash + chatSharedTrash)
            .distinctBy { it.noteId }
            .filter { NotePolicies.parseStatus(it.status) == NoteStatus.IN_TRASH }

        val candidateGroups = noteRepo.getAllAccessibleGroups(
            treatments = allActiveTreatments,
            families = families,
            includeTrash = true
        ).filter { NotePolicies.parseStatus(it.status) == NoteStatus.IN_TRASH }

        val archivedTreatments = collectArchivedTreatments(uid, families, permsMap)
        val deletedTherapies = therapyRepo.getSoftDeletedTherapies()
            .filter { it.deletedAt != null || it.archived }

        var autoPurgedCount = 0
        val survivingNoteItems = mutableListOf<TrashItem>()

        for (note in allCandidateNotes) {
            val tr = note.treatmentId.takeIf { it.isNotBlank() }?.let { treatmentsMap[it] }
            val trPerm = tr?.familyId?.takeIf { it.isNotBlank() }?.let { permsMap[it] }
            val fam = note.familyId.takeIf { it.isNotBlank() }?.let { familiesMap[it] }
            val famMem = note.familyId.takeIf { it.isNotBlank() }?.let { membersByFam[it] }
            val canAct = NotePolicies.canRestoreOrPurgeFromTrash(note, uid, tr, trPerm, fam, famMem)
            val delAt = note.deletedAt ?: note.updatedAt
            val expAt = note.trashExpiresAt ?: NotePolicies.computeTrashExpiryMillis(delAt)
            val expired = NotePolicies.isTrashExpired(delAt, expAt, now)

            if (autoPurgeExpired && expired && canAct) {
                val purged = noteRepo.permanentlyDeleteNote(note.noteId, tr, trPerm, fam, famMem).isSuccess
                if (purged) {
                    autoPurgedCount++
                    continue
                }
            }

            val scope = parseDeleteScope(note.deleteScope, NotePolicies.parseContext(note.contextType), note.privacyMode)
            val origin = when (NotePolicies.parseContext(note.contextType)) {
                NoteContextType.GENERAL -> "Notas generales"
                NoteContextType.TREATMENT -> "Tratamiento · ${note.treatmentName.ifBlank { tr?.nombre ?: "Tratamiento" }}"
                NoteContextType.FAMILY_CHAT -> "Chat familiar · ${note.familyName.ifBlank { fam?.name ?: "Familia" }}"
            }
            survivingNoteItems += TrashItem(
                id = note.noteId,
                type = TrashItemType.NOTE,
                title = note.title,
                subtitle = note.content.take(90).ifBlank { "Nota sin texto" },
                originLabel = origin,
                deleteScope = scope,
                deletedAtMillis = delAt,
                expiresAtMillis = expAt,
                daysRemaining = NotePolicies.computeTrashDaysRemaining(expAt, delAt, now),
                isExpired = expired,
                deletedByUid = note.deletedByUid,
                deletedByName = note.deletedByName.ifBlank { note.creatorName },
                canRestore = canAct,
                canPermanentlyDelete = canAct,
                permanentDeleteSupported = true,
                noteRef = note
            )
        }

        val survivingGroupItems = mutableListOf<TrashItem>()
        for (grp in candidateGroups) {
            val delAt = grp.deletedAt ?: grp.updatedAt
            val expAt = grp.trashExpiresAt ?: NotePolicies.computeTrashExpiryMillis(delAt)
            val expired = NotePolicies.isTrashExpired(delAt, expAt, now)
            val canAct = canActOnGroup(grp, uid, treatmentsMap, permsMap, familiesMap, membersByFam)
            if (autoPurgeExpired && expired && canAct) {
                val purged = noteRepo.permanentlyDeleteGroup(grp.groupId).isSuccess
                if (purged) {
                    autoPurgedCount++
                    continue
                }
            }
            val ctx = NotePolicies.parseContext(grp.contextType)
            val scope = if (ctx == NoteContextType.GENERAL || grp.familyId.isBlank()) {
                NoteDeleteScope.PERSONAL
            } else NoteDeleteScope.CONTEXT_SHARED
            val origin = when (ctx) {
                NoteContextType.GENERAL -> "Grupo de Notas generales"
                NoteContextType.TREATMENT -> "Grupo de Tratamiento"
                NoteContextType.FAMILY_CHAT -> "Grupo de Chat familiar"
            }
            survivingGroupItems += TrashItem(
                id = grp.groupId,
                type = TrashItemType.NOTE_GROUP,
                title = grp.name,
                subtitle = "Carpeta de agrupación de notas",
                originLabel = origin,
                deleteScope = scope,
                deletedAtMillis = delAt,
                expiresAtMillis = expAt,
                daysRemaining = NotePolicies.computeTrashDaysRemaining(expAt, delAt, now),
                isExpired = expired,
                deletedByUid = grp.deletedByUid,
                deletedByName = "",
                canRestore = canAct,
                canPermanentlyDelete = canAct,
                permanentDeleteSupported = true,
                groupRef = grp
            )
        }

        val treatmentItems = archivedTreatments.map { tr ->
            val delAt = tr.deletedAt ?: 0L
            val expAt = if (delAt > 0L) NotePolicies.computeTrashExpiryMillis(delAt) else (now + NotePolicies.TRASH_RETENTION_MILLIS)
            val expired = delAt > 0L && NotePolicies.isTrashExpired(delAt, expAt, now)
            val canRestore = TreatmentPolicies.ownerId(tr).isBlank() || TreatmentPolicies.canManage(tr, uid)
            val scope = if (tr.familyId.isBlank()) NoteDeleteScope.PERSONAL else NoteDeleteScope.CONTEXT_SHARED
            TrashItem(
                id = tr.treatmentId,
                type = TrashItemType.TREATMENT,
                title = tr.nombre,
                subtitle = "Paciente: ${tr.patientName.ifBlank { "Sin paciente" }} · Estado previo: ${tr.archivedFromEstado.ifBlank { "Activo" }}",
                originLabel = if (tr.familyId.isBlank()) "Tratamiento personal" else "Tratamiento familiar",
                deleteScope = scope,
                deletedAtMillis = delAt,
                expiresAtMillis = expAt,
                daysRemaining = if (delAt > 0L) NotePolicies.computeTrashDaysRemaining(expAt, delAt, now) else NotePolicies.TRASH_RETENTION_DAYS,
                isExpired = expired,
                deletedByUid = tr.deletedBy,
                deletedByName = "",
                canRestore = canRestore,
                canPermanentlyDelete = false,
                permanentDeleteSupported = false,
                treatmentRef = tr
            )
        }

        val therapyItems = deletedTherapies.map { th ->
            val delAt = th.deletedAt ?: th.updatedAt
            val expAt = NotePolicies.computeTrashExpiryMillis(delAt)
            val expired = NotePolicies.isTrashExpired(delAt, expAt, now)
            val canRestore = if (th.familyId.isBlank()) {
                th.ownerId == uid || th.userId == uid || th.createdBy == uid
            } else {
                val ctx = permsMap[th.familyId]
                ctx != null && !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.therapyDelete || ctx.permissions.therapyEdit)
            }
            val scope = if (th.familyId.isBlank()) NoteDeleteScope.PERSONAL else NoteDeleteScope.CONTEXT_SHARED
            TrashItem(
                id = th.therapyId,
                type = TrashItemType.THERAPY,
                title = th.nombre,
                subtitle = "${th.therapyType} · Paciente: ${th.patientName.ifBlank { "Sin paciente" }}",
                originLabel = if (th.familyId.isBlank()) "Terapia personal" else "Terapia familiar",
                deleteScope = scope,
                deletedAtMillis = delAt,
                expiresAtMillis = expAt,
                daysRemaining = NotePolicies.computeTrashDaysRemaining(expAt, delAt, now),
                isExpired = expired,
                deletedByUid = th.deletedBy,
                deletedByName = "",
                canRestore = canRestore,
                canPermanentlyDelete = false,
                permanentDeleteSupported = false,
                therapyRef = th
            )
        }

        val allItems = (survivingNoteItems + survivingGroupItems + treatmentItems + therapyItems)
            .sortedByDescending { it.deletedAtMillis }
        return TrashLoadResult(items = allItems, autoPurgedExpiredCount = autoPurgedCount)
    }

    suspend fun restoreItem(item: TrashItem): Result<Unit> {
        return when (item.type) {
            TrashItemType.NOTE -> {
                val note = item.noteRef ?: return Result.failure(IllegalArgumentException("Referencia inválida"))
                val ctx = resolveContextForNote(note)
                noteRepo.restoreFromTrash(note.noteId, ctx.treatment, ctx.treatmentPermCtx, ctx.family, ctx.familyMember).map { }
            }
            TrashItemType.NOTE_GROUP -> {
                noteRepo.restoreGroupFromTrash(item.id).map { }
            }
            TrashItemType.TREATMENT -> {
                val ok = mainRepo.restoreTreatment(item.id)
                if (ok) Result.success(Unit) else Result.failure(SecurityException("No se pudo restaurar el tratamiento."))
            }
            TrashItemType.THERAPY -> {
                therapyRepo.restoreTherapy(item.id)
            }
        }
    }

    suspend fun permanentlyDeleteItem(item: TrashItem): Result<Unit> {
        return when (item.type) {
            TrashItemType.NOTE -> {
                val note = item.noteRef ?: return Result.failure(IllegalArgumentException("Referencia inválida"))
                val ctx = resolveContextForNote(note)
                noteRepo.permanentlyDeleteNote(note.noteId, ctx.treatment, ctx.treatmentPermCtx, ctx.family, ctx.familyMember)
            }
            TrashItemType.NOTE_GROUP -> {
                noteRepo.permanentlyDeleteGroup(item.id)
            }
            TrashItemType.TREATMENT, TrashItemType.THERAPY -> {
                Result.failure(
                    UnsupportedOperationException(
                        "Por seguridad clínica y auditoría inmutable, los tratamientos y terapias archivados no se purgan físicamente desde la papelera."
                    )
                )
            }
        }
    }

    private suspend fun collectArchivedTreatments(
        uid: String,
        families: List<Family>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>
    ): List<Treatment> = coroutineScope {
        val personal = async { runCatching { mainRepo.getArchivedTreatments(uid, "") }.getOrDefault(emptyList()) }
        val famLists = families.filter { fam ->
            val ctx = permsMap[fam.familyId]
            ctx != null && !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatView)
        }.map { fam ->
            async { runCatching { mainRepo.getArchivedTreatments(uid, fam.familyId) }.getOrDefault(emptyList()) }
        }
        (personal.await() + famLists.awaitAll().flatten())
            .filter { it.archived }
            .distinctBy { it.treatmentId }
    }

    private fun canActOnGroup(
        group: NoteGroup,
        uid: String,
        treatmentsMap: Map<String, Treatment>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        familiesMap: Map<String, Family>,
        membersByFam: Map<String, FamilyMember?>
    ): Boolean {
        return when (NotePolicies.parseContext(group.contextType)) {
            NoteContextType.GENERAL -> group.creatorUid == uid
            NoteContextType.TREATMENT -> {
                val tr = treatmentsMap[group.treatmentId] ?: return false
                if (TreatmentPolicies.isFinalized(tr)) return false
                if (tr.familyId.isBlank()) TreatmentPolicies.isOwner(tr, uid)
                else {
                    val ctx = permsMap[tr.familyId] ?: return false
                    !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatEdit || group.creatorUid == uid)
                }
            }
            NoteContextType.FAMILY_CHAT -> {
                val fam = familiesMap[group.familyId] ?: return false
                val mem = membersByFam[group.familyId]
                NotePolicies.canCreateNoteInContext(uid, NoteContextType.FAMILY_CHAT, family = fam, familyMember = mem) ||
                    group.creatorUid == uid
            }
        }
    }

    private data class ResolvedNoteContext(
        val treatment: Treatment? = null,
        val treatmentPermCtx: EffectiveFamilyPermissionContext? = null,
        val family: Family? = null,
        val familyMember: FamilyMember? = null
    )

    private suspend fun resolveContextForNote(note: MedicalOrPersonalNote): ResolvedNoteContext {
        val uid = mainRepo.getCurrentUserId() ?: return ResolvedNoteContext()
        return when (NotePolicies.parseContext(note.contextType)) {
            NoteContextType.GENERAL -> ResolvedNoteContext()
            NoteContextType.TREATMENT -> {
                val tr = runCatching { mainRepo.getTreatment(note.treatmentId) }.getOrNull()
                val ctx = tr?.familyId?.takeIf { it.isNotBlank() }?.let { fid ->
                    runCatching { mainRepo.getAllMyFamilyPermissions()[fid] }.getOrNull()
                }
                ResolvedNoteContext(treatment = tr, treatmentPermCtx = ctx)
            }
            NoteContextType.FAMILY_CHAT -> {
                val fams = runCatching { mainRepo.getUserFamilies() }.getOrDefault(emptyList())
                val fam = fams.firstOrNull { it.familyId == note.familyId }
                val mem = if (fam != null) {
                    runCatching { mainRepo.getFamilyMembers(fam.familyId).firstOrNull { it.uid == uid } }.getOrNull()
                } else null
                ResolvedNoteContext(family = fam, familyMember = mem)
            }
        }
    }

    companion object {
        fun parseDeleteScope(rawScope: String, context: NoteContextType, privacyMode: String): NoteDeleteScope {
            runCatching { NoteDeleteScope.valueOf(rawScope) }.getOrNull()?.takeIf { it != NoteDeleteScope.NONE }?.let { return it }
            return if (context == NoteContextType.GENERAL || privacyMode == "PRIVATE_OWNER") {
                NoteDeleteScope.PERSONAL
            } else {
                NoteDeleteScope.CONTEXT_SHARED
            }
        }

        fun filterItems(
            items: List<TrashItem>,
            typeFilter: TrashItemType?,
            scopeFilter: NoteDeleteScope?,
            query: String
        ): List<TrashItem> {
            val q = query.trim().lowercase()
            return items.filter { item ->
                (typeFilter == null || item.type == typeFilter) &&
                    (scopeFilter == null || item.deleteScope == scopeFilter) &&
                    (q.isBlank() ||
                        item.title.lowercase().contains(q) ||
                        item.subtitle.lowercase().contains(q) ||
                        item.originLabel.lowercase().contains(q))
            }
        }
    }
}
