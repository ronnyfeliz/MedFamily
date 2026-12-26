package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.NoteDeleteScope
import com.feliz.medfamilia.data.model.NoteStatus
import com.feliz.medfamilia.data.repository.TrashItem
import com.feliz.medfamilia.data.repository.TrashItemType
import com.feliz.medfamilia.data.repository.TrashRepository
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TrashUiState(
    val isLoading: Boolean = false,
    val isProcessing: Boolean = false,
    val rawItems: List<TrashItem> = emptyList(),
    val visibleItems: List<TrashItem> = emptyList(),
    val typeFilter: TrashItemType? = null,
    val scopeFilter: NoteDeleteScope? = null,
    val query: String = "",
    val autoPurgedCount: Int = 0,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

class TrashViewModel(
    private val appContext: Context
) : ViewModel() {

    private val repo = TrashRepository()
    private val _uiState = MutableStateFlow(TrashUiState())
    val uiState: StateFlow<TrashUiState> = _uiState

    private fun lctx(): Context = AppLocaleManager.localizedContext(appContext)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)
    private fun trashTypeLabel(type: TrashItemType): String = when (type) {
        TrashItemType.NOTE -> str(R.string.vm_trash_type_note)
        TrashItemType.NOTE_GROUP -> str(R.string.vm_trash_type_group)
        TrashItemType.TREATMENT -> str(R.string.vm_trash_type_treatment)
        TrashItemType.THERAPY -> str(R.string.vm_trash_type_therapy)
    }

    fun loadTrash(autoPurgeExpired: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val res = withContext(Dispatchers.IO) { repo.loadUnifiedTrash(autoPurgeExpired) }
                _uiState.update { state ->
                    val filtered = TrashRepository.filterItems(res.items, state.typeFilter, state.scopeFilter, state.query)
                    state.copy(
                        isLoading = false,
                        rawItems = res.items,
                        visibleItems = filtered,
                        autoPurgedCount = res.autoPurgedExpiredCount,
                        statusBanner = if (res.autoPurgedExpiredCount > 0) {
                            lctx().resources.getQuantityString(
                                R.plurals.vm_trash_auto_purged,
                                res.autoPurgedExpiredCount,
                                res.autoPurgedExpiredCount
                            )
                        } else state.statusBanner
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: str(R.string.vm_trash_load_err)) }
            }
        }
    }

    fun setTypeFilter(type: TrashItemType?) {
        _uiState.update { state ->
            val filtered = TrashRepository.filterItems(state.rawItems, type, state.scopeFilter, state.query)
            state.copy(typeFilter = type, visibleItems = filtered)
        }
    }

    fun setScopeFilter(scope: NoteDeleteScope?) {
        _uiState.update { state ->
            val filtered = TrashRepository.filterItems(state.rawItems, state.typeFilter, scope, state.query)
            state.copy(scopeFilter = scope, visibleItems = filtered)
        }
    }

    fun setQuery(query: String) {
        _uiState.update { state ->
            val filtered = TrashRepository.filterItems(state.rawItems, state.typeFilter, state.scopeFilter, query)
            state.copy(query = query, visibleItems = filtered)
        }
    }

    fun restoreItem(item: TrashItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) { repo.restoreItem(item) }
            res.onSuccess {
                item.noteRef?.let { note ->
                    NotificationHelper.scheduleNoteReminder(appContext, note.copy(status = NoteStatus.ACTIVE.name))
                }
                _uiState.update { it.copy(isProcessing = false, statusBanner = str(R.string.vm_trash_restored_fmt, trashTypeLabel(item.type), item.title)) }
                loadTrash(autoPurgeExpired = false)
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: str(R.string.vm_trash_restore_err)) }
            }
        }
    }

    fun permanentlyDeleteItem(item: TrashItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) { repo.permanentlyDeleteItem(item) }
            res.onSuccess {
                if (item.type == TrashItemType.NOTE) {
                    NotificationHelper.cancelNoteReminder(appContext, item.id)
                }
                _uiState.update { it.copy(isProcessing = false, statusBanner = str(R.string.vm_trash_deleted_fmt, trashTypeLabel(item.type))) }
                loadTrash(autoPurgeExpired = false)
            }.onFailure { err ->
                _uiState.update { it.copy(isProcessing = false, errorMessage = err.message ?: str(R.string.vm_trash_delete_err)) }
            }
        }
    }

    fun emptyEligibleTrash() {
        val eligible = _uiState.value.rawItems.filter { it.permanentDeleteSupported && it.canPermanentlyDelete }
        if (eligible.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            var purged = 0
            withContext(Dispatchers.IO) {
                eligible.forEach { item ->
                    if (repo.permanentlyDeleteItem(item).isSuccess) {
                        if (item.type == TrashItemType.NOTE) {
                            NotificationHelper.cancelNoteReminder(appContext, item.id)
                        }
                        purged++
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    statusBanner = lctx().resources.getQuantityString(R.plurals.vm_trash_emptied, purged, purged)
                )
            }
            loadTrash(autoPurgeExpired = false)
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }
}

class TrashViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TrashViewModel(context.applicationContext) as T
    }
}
