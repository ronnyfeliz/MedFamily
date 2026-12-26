package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.feliz.medfamilia.data.model.NoteSortOption
import com.feliz.medfamilia.data.model.NoteViewMode
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.NoteRepository
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.NotePolicies
import com.feliz.medfamilia.util.NotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ReversibleNoteAction {
    abstract val label: String
    abstract val actionId: String
    abstract val expiresAtMillis: Long

    data class RevertNoteMutation(
        override val actionId: String,
        override val label: String,
        override val expiresAtMillis: Long,
        val previousNote: MedicalOrPersonalNote,
        val expectedVersionAfterAction: Int
    ) : ReversibleNoteAction()
}

data class NoteContextScopeConfig(
    val mode: ScopeMode = ScopeMode.GENERAL,
    val treatmentId: String = "",
    val familyId: String = ""
) {
    enum class ScopeMode { GENERAL, MY_NOTES, TREATMENT, FAMILY_CHAT }
}

data class NoteUiState(
    val isLoading: Boolean = false,
    val currentUid: String = "",
    val scopeConfig: NoteContextScopeConfig = NoteContextScopeConfig(),
    val activeTreatment: Treatment? = null,
    val activeTreatmentPermCtx: EffectiveFamilyPermissionContext? = null,
    val activeFamily: Family? = null,
    val activeFamilyMember: FamilyMember? = null,
    val activeMembers: List<FamilyMember> = emptyList(),
    val memberProfiles: Map<String, User> = emptyMap(),
    val allTreatmentsMap: Map<String, Treatment> = emptyMap(),
    val allTreatmentPermsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
    val allFamiliesMap: Map<String, Family> = emptyMap(),
    val allMembersByFamily: Map<String, FamilyMember?> = emptyMap(),
    val rawNotes: List<MedicalOrPersonalNote> = emptyList(),
    val visibleNotes: List<MedicalOrPersonalNote> = emptyList(),
    val groups: List<NoteGroup> = emptyList(),
    val viewMode: NoteViewMode = NoteViewMode.GRID,
    val sortOption: NoteSortOption = NoteSortOption.UPDATED_DESC,
    val filterState: NoteFilterState = NoteFilterState(),
    val selectedNoteRevisions: List<NoteRevision> = emptyList(),
    val isLoadingRevisions: Boolean = false,
    val undoAction: ReversibleNoteAction? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val loadErrorMessage: String? = null
)

class NoteViewModel(
    private val appContext: Context
) : ViewModel() {

    private val mainRepo = FirebaseRepository()
    private val noteRepo = NoteRepository(mainRepo)
    private val _uiState = MutableStateFlow(NoteUiState())
    val uiState: StateFlow<NoteUiState> = _uiState

    private fun lctx(): Context = AppLocaleManager.localizedContext(appContext)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)
    private fun describeNoteLoadError(error: Throwable?, fallbackOp: String): String {
        return when ((error as? FirebaseFirestoreException)?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> str(R.string.vm_perm_denied_fmt, fallbackOp)
            FirebaseFirestoreException.Code.FAILED_PRECONDITION -> str(R.string.vm_index_required_fmt, fallbackOp)
            FirebaseFirestoreException.Code.UNAVAILABLE -> str(R.string.vm_service_unavailable)
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> str(R.string.vm_session_expired)
            else -> error?.message?.takeIf { it.isNotBlank() } ?: str(R.string.vm_could_not_op_fmt, fallbackOp)
        }
    }

    fun loadGeneralNotes() {
        loadScope(NoteContextScopeConfig(mode = NoteContextScopeConfig.ScopeMode.GENERAL))
    }

    fun loadMyNotes() {
        loadScope(NoteContextScopeConfig(mode = NoteContextScopeConfig.ScopeMode.MY_NOTES))
    }

    fun loadTreatmentNotes(treatmentId: String) {
        loadScope(NoteContextScopeConfig(mode = NoteContextScopeConfig.ScopeMode.TREATMENT, treatmentId = treatmentId))
    }

    fun loadFamilyChatNotes(familyId: String) {
        loadScope(NoteContextScopeConfig(mode = NoteContextScopeConfig.ScopeMode.FAMILY_CHAT, familyId = familyId))
    }

    fun reloadCurrentScope() {
        loadScope(_uiState.value.scopeConfig)
    }

    private fun loadScope(scopeConfig: NoteContextScopeConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, scopeConfig = scopeConfig, errorMessage = null, loadErrorMessage = null) }
            try {
                val uid = withContext(Dispatchers.IO) { noteRepo.getCurrentUserId() } ?: ""
                if (uid.isBlank()) {
                    _uiState.update { it.copy(isLoading = false, currentUid = "", rawNotes = emptyList(), visibleNotes = emptyList(), loadErrorMessage = str(R.string.vm_err_unauthenticated)) }
                    return@launch
                }

                when (scopeConfig.mode) {
                    NoteContextScopeConfig.ScopeMode.GENERAL -> {
                        val notesRes = withContext(Dispatchers.IO) { noteRepo.getGeneralNotesDetailed() }
                        val groupsRes = withContext(Dispatchers.IO) { noteRepo.getGroupsForContextDetailed(NoteContextType.GENERAL) }
                        val loadErr = (notesRes.error ?: groupsRes.error)?.let {
                            describeNoteLoadError(it, str(R.string.vm_note_op_general))
                        }
                        _uiState.update { state ->
                            val filtered = NotePolicies.filterAndSortNotes(notesRes.items, state.filterState, state.sortOption, groupsRes.items.associateBy { it.groupId })
                            state.copy(
                                isLoading = false,
                                currentUid = uid,
                                rawNotes = notesRes.items,
                                visibleNotes = filtered,
                                groups = groupsRes.items,
                                loadErrorMessage = loadErr
                            )
                        }
                    }

                    NoteContextScopeConfig.ScopeMode.TREATMENT -> {
                        val tr = withContext(Dispatchers.IO) { mainRepo.getTreatment(scopeConfig.treatmentId) }
                        if (tr == null) {
                            _uiState.update { it.copy(isLoading = false, currentUid = uid, loadErrorMessage = str(R.string.vm_note_tr_not_found)) }
                            return@launch
                        }
                        val fams = withContext(Dispatchers.IO) { mainRepo.getUserFamilies() }
                        val permsMap = withContext(Dispatchers.IO) { mainRepo.getAllMyFamilyPermissions() }
                        val fam = tr.familyId.takeIf { it.isNotBlank() }?.let { fid -> fams.firstOrNull { it.familyId == fid } }
                        val permCtx = tr.familyId.takeIf { it.isNotBlank() }?.let { permsMap[it] }
                        val members = if (fam != null) withContext(Dispatchers.IO) { mainRepo.getFamilyMembers(fam.familyId) } else emptyList()
                        val profiles = members.mapNotNull { m ->
                            withContext(Dispatchers.IO) { runCatching { mainRepo.getUser(m.uid) }.getOrNull() }?.let { m.uid to it }
                        }.toMap()
                        val notesRes = withContext(Dispatchers.IO) { noteRepo.getTreatmentNotesDetailed(tr, permCtx) }
                        val groupsRes = withContext(Dispatchers.IO) {
                            noteRepo.getGroupsForContextDetailed(NoteContextType.TREATMENT, treatmentId = tr.treatmentId, familyId = tr.familyId)
                        }
                        val loadErr = (notesRes.error ?: groupsRes.error)?.let {
                            describeNoteLoadError(it, str(R.string.vm_note_op_treatment))
                        }
                        _uiState.update { state ->
                            val filtered = NotePolicies.filterAndSortNotes(notesRes.items, state.filterState, state.sortOption, groupsRes.items.associateBy { it.groupId })
                            state.copy(
                                isLoading = false,
                                currentUid = uid,
                                activeTreatment = tr,
                                activeTreatmentPermCtx = permCtx,
                                activeFamily = fam,
                                activeMembers = members,
                                memberProfiles = profiles,
                                rawNotes = notesRes.items,
                                visibleNotes = filtered,
                                groups = groupsRes.items,
                                loadErrorMessage = loadErr
                            )
                        }
                    }

                    NoteContextScopeConfig.ScopeMode.FAMILY_CHAT -> {
                        val families = withContext(Dispatchers.IO) { mainRepo.getAuthorizedFamiliesForChat() }
                        val fam = families.firstOrNull { it.familyId == scopeConfig.familyId }
                        if (fam == null) {
                            _uiState.update { it.copy(isLoading = false, currentUid = uid, loadErrorMessage = str(R.string.vm_note_fam_unauthorized)) }
                            return@launch
                        }
                        val members = withContext(Dispatchers.IO) { mainRepo.getFamilyMembers(fam.familyId) }
                        val myMember = members.firstOrNull { it.uid == uid }
                        val profiles = members.mapNotNull { m ->
                            withContext(Dispatchers.IO) { runCatching { mainRepo.getUser(m.uid) }.getOrNull() }?.let { m.uid to it }
                        }.toMap()
                        val notesRes = withContext(Dispatchers.IO) { noteRepo.getFamilyChatNotesDetailed(fam, myMember) }
                        val groupsRes = withContext(Dispatchers.IO) {
                            noteRepo.getGroupsForContextDetailed(NoteContextType.FAMILY_CHAT, familyId = fam.familyId)
                        }
                        val loadErr = (notesRes.error ?: groupsRes.error)?.let {
                            describeNoteLoadError(it, str(R.string.vm_note_op_family_chat))
                        }
                        _uiState.update { state ->
                            val filtered = NotePolicies.filterAndSortNotes(notesRes.items, state.filterState, state.sortOption, groupsRes.items.associateBy { it.groupId })
                            state.copy(
                                isLoading = false,
                                currentUid = uid,
                                activeFamily = fam,
                                activeFamilyMember = myMember,
                                activeMembers = members,
                                memberProfiles = profiles,
                                rawNotes = notesRes.items,
                                visibleNotes = filtered,
                                groups = groupsRes.items,
                                loadErrorMessage = loadErr
                            )
                        }
                    }

                    NoteContextScopeConfig.ScopeMode.MY_NOTES -> {
                        val fams = withContext(Dispatchers.IO) { mainRepo.getUserFamilies() }
                        val permsMap = withContext(Dispatchers.IO) { mainRepo.getAllMyFamilyPermissions() }
                        val personalTrs = withContext(Dispatchers.IO) { mainRepo.getTreatments("") }
                        val familyTrs = fams.flatMap { f ->
                            withContext(Dispatchers.IO) { runCatching { mainRepo.getTreatments(f.familyId) }.getOrDefault(emptyList()) }
                        }
                        val allTrs = (personalTrs + familyTrs).distinctBy { it.treatmentId }
                        val membersByFam = fams.associate { f ->
                            val list = withContext(Dispatchers.IO) { runCatching { mainRepo.getFamilyMembers(f.familyId) }.getOrDefault(emptyList()) }
                            f.familyId to list.firstOrNull { it.uid == uid }
                        }
                        val notesRes = withContext(Dispatchers.IO) {
                            noteRepo.getMyAuthoredNotesDetailed(allTrs, permsMap, fams, membersByFam)
                        }
                        val groupsRes = withContext(Dispatchers.IO) {
                            noteRepo.getAllAccessibleGroupsDetailed(allTrs, fams)
                        }
                        val loadErr = (notesRes.error ?: groupsRes.error)?.let {
                            describeNoteLoadError(it, str(R.string.vm_note_op_mine))
                        }
                        _uiState.update { state ->
                            val filtered = NotePolicies.filterAndSortNotes(notesRes.items, state.filterState, state.sortOption, groupsRes.items.associateBy { it.groupId })
                            state.copy(
                                isLoading = false,
                                currentUid = uid,
                                allTreatmentsMap = allTrs.associateBy { it.treatmentId },
                                allTreatmentPermsMap = permsMap,
                                allFamiliesMap = fams.associateBy { it.familyId },
                                allMembersByFamily = membersByFam,
                                rawNotes = notesRes.items,
                                visibleNotes = filtered,
                                groups = groupsRes.items,
                                loadErrorMessage = loadErr
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                val msg = describeNoteLoadError(e, str(R.string.vm_note_op_all))
                _uiState.update { it.copy(isLoading = false, loadErrorMessage = msg, errorMessage = msg) }
            }
        }
    }

    fun setViewMode(mode: NoteViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setSortOption(option: NoteSortOption) {
        _uiState.update { state ->
            val filtered = NotePolicies.filterAndSortNotes(state.rawNotes, state.filterState, option, state.groups.associateBy { it.groupId })
            state.copy(sortOption = option, visibleNotes = filtered)
        }
    }

    fun updateFilter(filter: NoteFilterState) {
        _uiState.update { state ->
            val filtered = NotePolicies.filterAndSortNotes(state.rawNotes, filter, state.sortOption, state.groups.associateBy { it.groupId })
            state.copy(filterState = filter, visibleNotes = filtered)
        }
    }

    fun createNote(
        contextType: NoteContextType,
        title: String,
        content: String,
        colorKey: String,
        groupId: String,
        privacyMode: NotePrivacyMode,
        allowedUserIds: List<String>,
        attachedLinks: List<NoteLinkAttachment>,
        reminderEnabled: Boolean = false,
        reminderAtMillis: Long? = null,
        onDone: () -> Unit = {}
    ) {
        val state = _uiState.value
        val validUids = state.activeMembers.map { it.uid }.toSet()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                noteRepo.createNote(
                    contextType = contextType,
                    title = title,
                    content = content,
                    colorKey = colorKey,
                    groupId = groupId,
                    requestedPrivacyMode = privacyMode,
                    requestedAllowedUserIds = allowedUserIds,
                    attachedLinks = attachedLinks,
                    reminderEnabled = reminderEnabled,
                    reminderAtMillis = reminderAtMillis,
                    treatment = state.activeTreatment,
                    treatmentPermCtx = state.activeTreatmentPermCtx,
                    family = state.activeFamily,
                    familyMember = state.activeFamilyMember,
                    validMemberUids = validUids
                )
            }
            res.onSuccess { created ->
                NotificationHelper.scheduleNoteReminder(appContext, created)
                _uiState.update { it.copy(statusBanner = str(R.string.vm_note_created)) }
                reloadCurrentScope()
                onDone()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_note_create_err)) }
            }
        }
    }

    fun editNote(
        note: MedicalOrPersonalNote,
        title: String,
        content: String,
        colorKey: String,
        groupId: String,
        privacyMode: NotePrivacyMode,
        allowedUserIds: List<String>,
        attachedLinks: List<NoteLinkAttachment>,
        reminderEnabled: Boolean = false,
        reminderAtMillis: Long? = null,
        onDone: () -> Unit = {}
    ) {
        val state = _uiState.value
        val resolvedTr = state.activeTreatment ?: state.allTreatmentsMap[note.treatmentId]
        val resolvedTrPerm = state.activeTreatmentPermCtx ?: resolvedTr?.familyId?.let { state.allTreatmentPermsMap[it] }
        val resolvedFam = state.activeFamily ?: state.allFamiliesMap[note.familyId]
        val resolvedMem = state.activeFamilyMember ?: state.allMembersByFamily[note.familyId]
        val validUids = state.activeMembers.map { it.uid }.toSet()

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                noteRepo.updateNoteWithRevisions(
                    noteId = note.noteId,
                    treatment = resolvedTr,
                    treatmentPermCtx = resolvedTrPerm,
                    family = resolvedFam,
                    familyMember = resolvedMem,
                    validMemberUids = validUids
                ) { cur, _, _, _ ->
                    cur.copy(
                        title = title,
                        content = content,
                        colorKey = colorKey,
                        groupId = groupId,
                        previousGroupId = groupId,
                        privacyMode = privacyMode.name,
                        allowedUserIds = allowedUserIds,
                        attachedLinks = attachedLinks,
                        reminderEnabled = reminderEnabled && reminderAtMillis != null,
                        reminderAtMillis = if (reminderEnabled) reminderAtMillis else null
                    )
                }
            }
            res.onSuccess { (before, after) ->
                NotificationHelper.scheduleNoteReminder(appContext, after)
                pushUndo(
                    ReversibleNoteAction.RevertNoteMutation(
                        actionId = "undo_${System.currentTimeMillis()}",
                        label = str(R.string.vm_note_updated),
                        expiresAtMillis = System.currentTimeMillis() + NotePolicies.UNDO_WINDOW_MILLIS,
                        previousNote = before,
                        expectedVersionAfterAction = after.version
                    )
                )
                reloadCurrentScope()
                onDone()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_note_save_err)) }
            }
        }
    }

    fun changeNoteColor(note: MedicalOrPersonalNote, colorKey: String) {
        editNote(
            note = note,
            title = note.title,
            content = note.content,
            colorKey = colorKey,
            groupId = note.groupId,
            privacyMode = NotePolicies.parsePrivacy(note.privacyMode),
            allowedUserIds = note.allowedUserIds,
            attachedLinks = note.attachedLinks,
            reminderEnabled = note.reminderEnabled,
            reminderAtMillis = note.reminderAtMillis
        )
    }

    fun moveNoteToGroup(note: MedicalOrPersonalNote, groupId: String) {
        editNote(
            note = note,
            title = note.title,
            content = note.content,
            colorKey = note.colorKey,
            groupId = groupId,
            privacyMode = NotePolicies.parsePrivacy(note.privacyMode),
            allowedUserIds = note.allowedUserIds,
            attachedLinks = note.attachedLinks,
            reminderEnabled = note.reminderEnabled,
            reminderAtMillis = note.reminderAtMillis
        )
    }

    fun assignNotesToGroup(notes: List<MedicalOrPersonalNote>, targetGroupId: String) {
        if (notes.isEmpty()) return
        val state = _uiState.value
        val validUids = state.activeMembers.map { it.uid }.toSet()
        viewModelScope.launch {
            var moved = 0
            var lastError: String? = null
            withContext(Dispatchers.IO) {
                for (note in notes) {
                    if (note.groupId == targetGroupId) continue
                    val resolvedTr = state.activeTreatment ?: state.allTreatmentsMap[note.treatmentId]
                    val resolvedTrPerm = state.activeTreatmentPermCtx ?: resolvedTr?.familyId?.let { state.allTreatmentPermsMap[it] }
                    val resolvedFam = state.activeFamily ?: state.allFamiliesMap[note.familyId]
                    val resolvedMem = state.activeFamilyMember ?: state.allMembersByFamily[note.familyId]
                    val res = noteRepo.updateNoteWithRevisions(
                        noteId = note.noteId,
                        treatment = resolvedTr,
                        treatmentPermCtx = resolvedTrPerm,
                        family = resolvedFam,
                        familyMember = resolvedMem,
                        validMemberUids = validUids
                    ) { cur, _, _, _ ->
                        cur.copy(
                            groupId = targetGroupId,
                            previousGroupId = cur.groupId
                        )
                    }
                    res.onSuccess { moved += 1 }
                        .onFailure { err -> lastError = err.message ?: str(R.string.vm_note_move_some_err) }
                }
            }
            _uiState.update {
                it.copy(
                    statusBanner = if (moved > 0) {
                        lctx().resources.getQuantityString(R.plurals.vm_note_added_to_group, moved, moved)
                    } else it.statusBanner,
                    errorMessage = lastError ?: it.errorMessage
                )
            }
            reloadCurrentScope()
        }
    }

    fun moveToTrash(note: MedicalOrPersonalNote, onDone: () -> Unit = {}) {
        val state = _uiState.value
        val resolvedTr = state.activeTreatment ?: state.allTreatmentsMap[note.treatmentId]
        val resolvedTrPerm = state.activeTreatmentPermCtx ?: resolvedTr?.familyId?.let { state.allTreatmentPermsMap[it] }
        val resolvedFam = state.activeFamily ?: state.allFamiliesMap[note.familyId]
        val resolvedMem = state.activeFamilyMember ?: state.allMembersByFamily[note.familyId]

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                noteRepo.moveToTrash(note.noteId, resolvedTr, resolvedTrPerm, resolvedFam, resolvedMem)
            }
            res.onSuccess { (before, after) ->
                NotificationHelper.cancelNoteReminder(appContext, after.noteId)
                pushUndo(
                    ReversibleNoteAction.RevertNoteMutation(
                        actionId = "undo_${System.currentTimeMillis()}",
                        label = str(R.string.vm_note_trashed),
                        expiresAtMillis = System.currentTimeMillis() + NotePolicies.UNDO_WINDOW_MILLIS,
                        previousNote = before,
                        expectedVersionAfterAction = after.version
                    )
                )
                reloadCurrentScope()
                onDone()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_note_trash_err)) }
            }
        }
    }

    fun performUndo(action: ReversibleNoteAction? = _uiState.value.undoAction) {
        val target = action ?: return
        if (System.currentTimeMillis() > target.expiresAtMillis) {
            _uiState.update { it.copy(undoAction = null, errorMessage = str(R.string.vm_note_undo_expired)) }
            return
        }
        viewModelScope.launch {
            when (target) {
                is ReversibleNoteAction.RevertNoteMutation -> {
                    val res = withContext(Dispatchers.IO) {
                        noteRepo.undoNoteSnapshot(target.previousNote, target.expectedVersionAfterAction)
                    }
                    res.onSuccess { reverted ->
                        NotificationHelper.scheduleNoteReminder(appContext, reverted)
                        _uiState.update { it.copy(undoAction = null, statusBanner = str(R.string.vm_note_undo_done)) }
                        reloadCurrentScope()
                    }.onFailure { err ->
                        _uiState.update { it.copy(undoAction = null, errorMessage = err.message ?: str(R.string.vm_note_undo_err)) }
                    }
                }
            }
        }
    }

    fun clearUndo() {
        _uiState.update { it.copy(undoAction = null) }
    }

    fun loadRevisions(noteId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRevisions = true, selectedNoteRevisions = emptyList()) }
            val revsRes = withContext(Dispatchers.IO) { noteRepo.getNoteRevisionsDetailed(noteId) }
            val errMsg = revsRes.error?.let { describeNoteLoadError(it, str(R.string.vm_note_op_revs)) }
            _uiState.update {
                it.copy(
                    isLoadingRevisions = false,
                    selectedNoteRevisions = revsRes.items,
                    errorMessage = errMsg ?: it.errorMessage
                )
            }
        }
    }

    fun restoreRevisionVersion(note: MedicalOrPersonalNote, revision: NoteRevision) {
        val state = _uiState.value
        val resolvedTr = state.activeTreatment ?: state.allTreatmentsMap[note.treatmentId]
        val resolvedTrPerm = state.activeTreatmentPermCtx ?: resolvedTr?.familyId?.let { state.allTreatmentPermsMap[it] }
        val resolvedFam = state.activeFamily ?: state.allFamiliesMap[note.familyId]
        val resolvedMem = state.activeFamilyMember ?: state.allMembersByFamily[note.familyId]

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                noteRepo.restoreVersion(note.noteId, revision, resolvedTr, resolvedTrPerm, resolvedFam, resolvedMem)
            }
            res.onSuccess { restored ->
                NotificationHelper.scheduleNoteReminder(appContext, restored)
                _uiState.update { it.copy(statusBanner = str(R.string.vm_note_rev_restored_fmt, revision.versionNumber)) }
                loadRevisions(note.noteId)
                reloadCurrentScope()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_note_rev_restore_err)) }
            }
        }
    }

    fun createGroup(name: String, colorKey: String) {
        val state = _uiState.value
        val contextType = when (state.scopeConfig.mode) {
            NoteContextScopeConfig.ScopeMode.TREATMENT -> NoteContextType.TREATMENT
            NoteContextScopeConfig.ScopeMode.FAMILY_CHAT -> NoteContextType.FAMILY_CHAT
            else -> NoteContextType.GENERAL
        }
        val fid = when (contextType) {
            NoteContextType.TREATMENT -> state.activeTreatment?.familyId.orEmpty()
            NoteContextType.FAMILY_CHAT -> state.activeFamily?.familyId.orEmpty()
            NoteContextType.GENERAL -> ""
        }
        val tid = if (contextType == NoteContextType.TREATMENT) state.activeTreatment?.treatmentId.orEmpty() else ""
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { noteRepo.createGroup(contextType, name, colorKey, tid, fid) }
            res.onSuccess {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_note_grp_created)) }
                reloadCurrentScope()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_note_grp_create_err)) }
            }
        }
    }

    fun renameOrRecolorGroup(groupId: String, newName: String?, newColorKey: String?, archived: Boolean? = null) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { noteRepo.updateGroup(groupId, newName, newColorKey, archived) }
            res.onSuccess {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_note_grp_updated)) }
                reloadCurrentScope()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun moveGroupToTrash(groupId: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { noteRepo.moveGroupToTrash(groupId) }
            res.onSuccess {
                _uiState.update {
                    val resetFilter = if (it.filterState.groupIdFilter == groupId) it.filterState.copy(groupIdFilter = "") else it.filterState
                    it.copy(statusBanner = str(R.string.vm_note_grp_trashed), filterState = resetFilter)
                }
                reloadCurrentScope()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }

    private fun pushUndo(action: ReversibleNoteAction) {
        _uiState.update { it.copy(undoAction = action, statusBanner = null) }
    }
}

class NoteViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return NoteViewModel(context.applicationContext) as T
    }
}
