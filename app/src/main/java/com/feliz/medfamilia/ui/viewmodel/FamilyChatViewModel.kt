package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.ChatClearMarker
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPack
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.ChatWallpaperType
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc
import com.feliz.medfamilia.data.model.FamilyMemberProfileView
import com.feliz.medfamilia.data.model.FamilyPresenceSummary
import com.feliz.medfamilia.data.model.FamilyTypingSummary
import com.feliz.medfamilia.data.model.GlobalChatMessageHit
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.ScheduledChatMessage
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.repository.ChatRepository
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.ManualChatControlAction
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatBadgeStore
import com.feliz.medfamilia.util.ChatMediaLibraryPolicy
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatScheduleCoordinator
import com.feliz.medfamilia.util.ChatScheduleEvaluator
import com.feliz.medfamilia.util.ChatSettingsDraft
import com.feliz.medfamilia.util.ChatWallpaperOption
import com.feliz.medfamilia.util.PresenceEvaluator
import com.feliz.medfamilia.util.PresenceManager
import com.feliz.medfamilia.util.TypingIndicatorPolicy
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FamilyChatUiState(
    val isLoading: Boolean = false,
    val isDirectoryLoading: Boolean = true,
    val showFamilyDirectory: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val hasMoreOlder: Boolean = true,
    val authorizedFamilies: List<Family> = emptyList(),
    val directorySummaries: List<FamilyChatThreadSummary> = emptyList(),
    val directorySearchQuery: String = "",
    val globalSearchMessageHits: List<GlobalChatMessageHit> = emptyList(),
    val isGlobalSearchingMessages: Boolean = false,
    val globalSearchHasMoreOlder: Boolean = false,
    val directoryExportFamily: Family? = null,
    val openSearchOnEnter: Boolean = false,
    val activeFamily: Family? = null,
    val currentUid: String = "",
    val members: List<FamilyMember> = emptyList(),
    val memberProfiles: Map<String, User> = emptyMap(),
    val chatConfig: FamilyChatConfig = FamilyChatConfig(),
    val scheduleEvaluation: ChatScheduleEvaluation = ChatScheduleEvaluator.evaluate(FamilyChatConfig()),
    val presenceSummary: FamilyPresenceSummary = FamilyPresenceSummary(),
    val presenceByUid: Map<String, com.feliz.medfamilia.data.model.FamilyMemberPresenceDoc> = emptyMap(),
    val activeTypingSummary: FamilyTypingSummary = FamilyTypingSummary(),
    val directoryPresenceCounts: Map<String, Int> = emptyMap(),
    val myPresenceVisibility: PresenceVisibilityMode = PresenceManager.currentVisibility(),
    val myAwayMinutes: Int = PresenceManager.currentAwayMinutes(),
    val userPrefs: ChatUserPrefs = ChatUserPrefs(),
    val clearMarker: ChatClearMarker? = null,
    val visibleMessages: List<ChatMessage> = emptyList(),
    val pinnedMessages: List<ChatMessage> = emptyList(),
    val starredMessages: List<ChatMessage> = emptyList(),
    val hiddenMessageIds: Set<String> = emptySet(),
    val scheduledMessages: List<ScheduledChatMessage> = emptyList(),
    val searchResults: List<ChatMessage> = emptyList(),
    val isSearching: Boolean = false,
    val pendingScrollMessageId: String? = null,
    val unreadWhileScrolledCount: Int = 0,
    val scrollToBottomTrigger: Long = 0L,
    val inspectedProfile: FamilyMemberProfileView? = null,
    val latestGeneratedInvite: com.feliz.medfamilia.data.model.FamilyInvitation? = null,
    val isLoadingMediaGallery: Boolean = false,
    val mediaGallery: com.feliz.medfamilia.util.ChatMediaCategorized = com.feliz.medfamilia.util.ChatMediaCategorized(),
    val isExportingChat: Boolean = false,
    val exportProgressFraction: Float = 0f,
    val exportStatusMessage: String = "",
    val lastExportResult: com.feliz.medfamilia.util.ChatExportResult? = null,
    val mediaPrefs: ChatMediaPreferences = ChatMediaPreferences(),
    val isForwarding: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null
) {
    val currentMember: FamilyMember? get() = members.firstOrNull { it.uid == currentUid }
    val isAdmin: Boolean get() = activeFamily?.let { ChatPolicies.isAdmin(it, currentMember, currentUid) } == true
    val canSend: Boolean get() = activeFamily?.let { ChatPolicies.canSendMessage(it, currentMember, chatConfig, currentUid) } == true
    val canCreatePoll: Boolean get() = activeFamily?.let { ChatPolicies.canCreatePoll(it, currentMember, chatConfig, currentUid) } == true
    val canUseAllMention: Boolean get() = activeFamily?.let { ChatPolicies.canUseAllMention(it, currentMember, chatConfig, currentUid) } == true
    val canEditFamilyName: Boolean get() = activeFamily?.let { ChatPolicies.canEditFamilyName(it, currentMember, currentUid) } == true
    val canEditGroupInfo: Boolean get() = activeFamily?.let { ChatPolicies.canEditGroupInfo(it, currentMember, chatConfig, currentUid) } == true
    val canManageParticipants: Boolean get() = activeFamily?.let { ChatPolicies.canManageParticipants(it, currentMember, chatConfig, currentUid) } == true
    val canChangeGroupPhoto: Boolean get() = activeFamily?.let { ChatPolicies.canChangeGroupPhoto(it, currentMember, chatConfig, currentUid) } == true
    val archivedConversationsCount: Int get() = directorySummaries.count { it.userPrefs.archived }
    val currentUserName: String get() = memberProfiles[currentUid]?.nombre?.ifBlank { currentMember?.name.orEmpty() } ?: "Integrante"
    val mentionMessagesForMe: List<ChatMessage>
        get() = visibleMessages.filter {
            !it.deletedForAll &&
                !ChatPolicies.isSystemEvent(it) &&
                it.messageId !in hiddenMessageIds &&
                !ChatPolicies.isClearedForUser(it, clearMarker) &&
                (currentUid in it.mentionedUserIds || it.mentionAll)
        }
    val unreadMentionMessagesForMe: List<ChatMessage>
        get() = visibleMessages.filter {
            it.messageId !in hiddenMessageIds &&
                !ChatPolicies.isClearedForUser(it, clearMarker) &&
                ChatPolicies.isMentionUnreadForUser(it, currentUid)
        }
}

class FamilyChatViewModel(
    private val appContext: Context
) : ViewModel() {

    private val mainRepo = FirebaseRepository()
    private val chatRepo = ChatRepository(mainRepo)
    private val _uiState = MutableStateFlow(FamilyChatUiState())
    val uiState: StateFlow<FamilyChatUiState> = _uiState

    private fun lctx(): Context = AppLocaleManager.localizedContext(appContext)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)

    private val pageSize = 40
    private var liveMessages: List<ChatMessage> = emptyList()
    private var olderMessages: List<ChatMessage> = emptyList()
    private var pendingOutgoingMessages: List<ChatMessage> = emptyList()
    private var rawPinnedMessages: List<ChatMessage> = emptyList()
    private var rawStarredMessages: List<ChatMessage> = emptyList()
    private var rawHiddenMessageIds: Set<String> = emptySet()
    private var rawClearMarker: ChatClearMarker? = null
    private val clearingChatFamilyIds = mutableSetOf<String>()
    private var activeRawPresence: Map<String, FamilyMemberPresenceDoc> = emptyMap()
    private val directoryMembersCache = mutableMapOf<String, List<FamilyMember>>()
    private val directoryPresenceDocs = mutableMapOf<String, Map<String, FamilyMemberPresenceDoc>>()
    private val directoryTypingByFamily = mutableMapOf<String, FamilyTypingSummary>()
    private var typingFamilyId: String = ""
    private var isBroadcastingTyping: Boolean = false
    private var lastTypingSentAtMillis: Long = 0L
    private var typingIdleStopJob: kotlinx.coroutines.Job? = null
    private var activeTypingExpiryJob: kotlinx.coroutines.Job? = null
    private var directoryTypingExpiryJob: kotlinx.coroutines.Job? = null

    private data class GlobalSearchFamilyCache(
        val loadedAtMillis: Long,
        val messages: List<ChatMessage>,
        val hasMoreOlder: Boolean,
        val oldestTimestamp: Long?
    )
    private val globalSearchCache = mutableMapOf<String, GlobalSearchFamilyCache>()
    private var globalSearchJob: kotlinx.coroutines.Job? = null
    private val globalSearchCacheTtlMs = 60_000L

    private val registrations = mutableListOf<ListenerRegistration>()
    private val cancelingScheduledIds = mutableSetOf<String>()
    private val directoryRegistrations = mutableListOf<ListenerRegistration>()
    private var expiryJob: kotlinx.coroutines.Job? = null
    private var directoryRefreshJob: kotlinx.coroutines.Job? = null
    private var directoryPresenceTickJob: kotlinx.coroutines.Job? = null

    fun initialize(initialFamilyId: String = "", initialMessageId: String = "") {
        viewModelScope.launch {
            val openDirect = initialFamilyId.isNotBlank()
            _uiState.update {
                it.copy(
                    isLoading = openDirect,
                    isDirectoryLoading = true,
                    showFamilyDirectory = !openDirect,
                    errorMessage = null
                )
            }
            try {
                val uid = withContext(Dispatchers.IO) { chatRepo.getCurrentUserId() } ?: ""
                if (uid.isNotBlank()) {
                    val localMedia = ChatMediaService.loadLocalMediaPrefs(appContext, uid)
                    _uiState.update { it.copy(mediaPrefs = localMedia) }
                    viewModelScope.launch(Dispatchers.IO) {
                        val remote = chatRepo.loadUserMediaPrefs()
                        val latestLocal = _uiState.value.mediaPrefs
                        val chosen = if (remote.updatedAt > latestLocal.updatedAt) remote else latestLocal
                        ChatMediaService.saveLocalMediaPrefs(appContext, uid, chosen)
                        _uiState.update { it.copy(mediaPrefs = chosen) }
                    }
                }
                val families = withContext(Dispatchers.IO) { chatRepo.getAuthorizedFamilies() }
                if (families.isEmpty()) {
                    clearListeners()
                    clearDirectoryListeners()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isDirectoryLoading = false,
                            showFamilyDirectory = true,
                            currentUid = uid,
                            authorizedFamilies = emptyList(),
                            directorySummaries = emptyList(),
                            activeFamily = null
                        )
                    }
                    return@launch
                }
                val summaries = withContext(Dispatchers.IO) { chatRepo.loadFamilyChatSummaries(families) }
                attachDirectoryListeners(families, uid)

                if (openDirect) {
                    val chosen = families.firstOrNull { it.familyId == initialFamilyId } ?: families.first()
                    _uiState.update {
                        it.copy(
                            currentUid = uid,
                            authorizedFamilies = families,
                            directorySummaries = mergeDirectorySummaries(summaries, it.directoryPresenceCounts, directoryTypingByFamily),
                            myPresenceVisibility = PresenceManager.currentVisibility(),
                            myAwayMinutes = PresenceManager.currentAwayMinutes(),
                            isDirectoryLoading = false,
                            showFamilyDirectory = false,
                            pendingScrollMessageId = initialMessageId.takeIf { id -> id.isNotBlank() }
                        )
                    }
                    subscribeToFamily(chosen)
                } else {
                    clearListeners()
                    PresenceManager.setChatContext(inChatNow = true, familyId = "")
                    val merged = mergeDirectorySummaries(summaries, _uiState.value.directoryPresenceCounts, directoryTypingByFamily)
                    ChatBadgeStore.updateFromSummaries(merged)
                    _uiState.update { state ->
                        state.copy(
                            currentUid = uid,
                            authorizedFamilies = families,
                            directorySummaries = merged,
                            myPresenceVisibility = PresenceManager.currentVisibility(),
                            myAwayMinutes = PresenceManager.currentAwayMinutes(),
                            activeFamily = null,
                            visibleMessages = emptyList(),
                            pinnedMessages = emptyList(),
                            scheduledMessages = emptyList(),
                            isLoading = false,
                            isDirectoryLoading = false,
                            showFamilyDirectory = true
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isDirectoryLoading = false,
                        errorMessage = e.message ?: str(R.string.vm_chat_load_err)
                    )
                }
            }
        }
    }

    fun updateDirectorySearch(query: String) {
        _uiState.update { it.copy(directorySearchQuery = query) }
        globalSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    globalSearchMessageHits = emptyList(),
                    isGlobalSearchingMessages = false,
                    globalSearchHasMoreOlder = false
                )
            }
            return
        }
        globalSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isGlobalSearchingMessages = true) }
            delay(320L)
            executeGlobalMessageSearch(query = trimmed, loadOlderBatch = false)
        }
    }

    fun loadMoreOlderGlobalSearchResults() {
        val trimmed = _uiState.value.directorySearchQuery.trim()
        if (trimmed.length < 2 || _uiState.value.isGlobalSearchingMessages) return
        globalSearchJob?.cancel()
        globalSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isGlobalSearchingMessages = true) }
            executeGlobalMessageSearch(query = trimmed, loadOlderBatch = true)
        }
    }

    private suspend fun executeGlobalMessageSearch(query: String, loadOlderBatch: Boolean) {
        val families = _uiState.value.authorizedFamilies
        val summariesByFid = _uiState.value.directorySummaries.associateBy { it.family.familyId }
        if (families.isEmpty()) {
            _uiState.update {
                it.copy(
                    globalSearchMessageHits = emptyList(),
                    isGlobalSearchingMessages = false,
                    globalSearchHasMoreOlder = false
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        val authorizedIds = families.map { it.familyId }.toSet()
        globalSearchCache.keys.retainAll(authorizedIds)

        val fetchedHits = withContext(Dispatchers.IO) {
            var anyMoreOlder = false
            val allHits = mutableListOf<GlobalChatMessageHit>()
            for (family in families) {
                val fid = family.familyId
                val cached = globalSearchCache[fid]
                val cacheValid = cached != null && (now - cached.loadedAtMillis) < globalSearchCacheTtlMs
                val updatedCache = when {
                    !cacheValid -> {
                        val batch = chatRepo.fetchFamilyMessagesBatchForGlobalSearch(fid, limit = 250L)
                        GlobalSearchFamilyCache(
                            loadedAtMillis = now,
                            messages = batch.messages,
                            hasMoreOlder = batch.hasMoreOlder,
                            oldestTimestamp = batch.oldestTimestamp
                        )
                    }
                    loadOlderBatch && cached!!.hasMoreOlder && cached.oldestTimestamp != null -> {
                        val olderBatch = chatRepo.fetchFamilyMessagesBatchForGlobalSearch(
                            familyId = fid,
                            limit = 250L,
                            beforeTimestampMillis = cached.oldestTimestamp
                        )
                        val merged = (cached.messages + olderBatch.messages).distinctBy { it.messageId }
                        GlobalSearchFamilyCache(
                            loadedAtMillis = now,
                            messages = merged,
                            hasMoreOlder = olderBatch.hasMoreOlder,
                            oldestTimestamp = listOfNotNull(cached.oldestTimestamp, olderBatch.oldestTimestamp).minOrNull()
                        )
                    }
                    else -> cached!!
                }
                globalSearchCache[fid] = updatedCache
                if (updatedCache.hasMoreOlder) anyMoreOlder = true
                val matches = ChatPolicies.searchMessages(
                    messages = updatedCache.messages,
                    query = query,
                    nowMillis = now
                )
                val summary = summariesByFid[fid]
                val famName = summary?.config?.familyName?.ifBlank { family.name } ?: family.name
                val isArchived = summary?.userPrefs?.archived == true
                matches.forEach { msg ->
                    allHits += GlobalChatMessageHit(
                        familyId = fid,
                        familyName = famName.ifBlank { str(R.string.chat_family_word) },
                        message = msg,
                        snippet = ChatPolicies.extractSearchSnippet(lctx(), msg, query),
                        isArchived = isArchived
                    )
                }
            }
            val sorted = allHits.sortedByDescending { it.message.createdAt }.take(80)
            sorted to anyMoreOlder
        }
        // Only apply if query has not changed since search started
        if (_uiState.value.directorySearchQuery.trim().equals(query, ignoreCase = true)) {
            _uiState.update {
                it.copy(
                    globalSearchMessageHits = fetchedHits.first,
                    isGlobalSearchingMessages = false,
                    globalSearchHasMoreOlder = fetchedHits.second
                )
            }
        }
    }

    fun consumeOpenSearchOnEnter() {
        _uiState.update { it.copy(openSearchOnEnter = false) }
    }

    fun openFamilyChat(
        familyId: String,
        targetMessageId: String = "",
        openSearch: Boolean = false
    ) {
        val target = _uiState.value.authorizedFamilies.firstOrNull { it.familyId == familyId } ?: return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isLoading = true,
                    showFamilyDirectory = false,
                    openSearchOnEnter = openSearch,
                    pendingScrollMessageId = targetMessageId.takeIf { it.isNotBlank() },
                    errorMessage = null,
                    statusBanner = null,
                    searchResults = emptyList(),
                    inspectedProfile = null,
                    scrollToBottomTrigger = 0L
                )
            }
            subscribeToFamily(target)
            if (targetMessageId.isNotBlank()) {
                requestJumpToMessage(targetMessageId)
            }
        }
    }

    fun selectFamily(familyId: String) {
        if (_uiState.value.activeFamily?.familyId == familyId && !_uiState.value.showFamilyDirectory) return
        openFamilyChat(familyId)
    }

    fun backToDirectory() {
        val prevFamilyId = _uiState.value.activeFamily?.familyId.orEmpty()
        val uid = _uiState.value.currentUid
        stopTyping(prevFamilyId.ifBlank { typingFamilyId })
        clearListeners()
        activeRawPresence = emptyMap()
        rawClearMarker = null
        PresenceManager.setChatContext(inChatNow = true, familyId = "")
        com.feliz.medfamilia.util.ChatMessageNotifier.setActiveChat(null, null)
        _uiState.update {
            it.copy(
                showFamilyDirectory = true,
                activeFamily = null,
                presenceSummary = FamilyPresenceSummary(),
                presenceByUid = emptyMap(),
                activeTypingSummary = FamilyTypingSummary(),
                clearMarker = null,
                visibleMessages = emptyList(),
                pinnedMessages = emptyList(),
                scheduledMessages = emptyList(),
                searchResults = emptyList(),
                inspectedProfile = null,
                pendingScrollMessageId = null,
                scrollToBottomTrigger = 0L,
                openSearchOnEnter = false,
                directoryExportFamily = null,
                errorMessage = null,
                statusBanner = null,
                isLoading = false
            )
        }
        lastMarkedReadSignature = ""
        viewModelScope.launch {
            refreshDirectory(reloadFamilies = false)
        }
    }

    fun refreshDirectory(reloadFamilies: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDirectoryLoading = _uiState.value.directorySummaries.isEmpty()) }
            try {
                val families = if (reloadFamilies) {
                    globalSearchCache.clear()
                    val fresh = withContext(Dispatchers.IO) { chatRepo.getAuthorizedFamilies() }
                    attachDirectoryListeners(fresh)
                    fresh
                } else {
                    _uiState.value.authorizedFamilies
                }
                val summaries = withContext(Dispatchers.IO) { chatRepo.loadFamilyChatSummaries(families) }
                val merged = mergeDirectorySummaries(summaries, _uiState.value.directoryPresenceCounts, directoryTypingByFamily)
                ChatBadgeStore.updateFromSummaries(merged)
                _uiState.update {
                    it.copy(
                        isDirectoryLoading = false,
                        authorizedFamilies = families,
                        directorySummaries = merged
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isDirectoryLoading = false) }
            }
        }
    }

    private fun attachDirectoryListeners(families: List<Family>, actorUid: String = _uiState.value.currentUid) {
        clearDirectoryListeners()
        val ids = families.map { it.familyId }
        if (ids.isEmpty()) return
        directoryRegistrations += chatRepo.listenFamilyChatConfigs(ids, actorUid) {
            globalSearchCache.clear()
            directoryRefreshJob?.cancel()
            directoryRefreshJob = viewModelScope.launch {
                delay(200L)
                val currentFamilies = _uiState.value.authorizedFamilies
                if (currentFamilies.isNotEmpty()) {
                    val updated = withContext(Dispatchers.IO) {
                        chatRepo.loadFamilyChatSummaries(currentFamilies)
                    }
                    val merged = mergeDirectorySummaries(updated, _uiState.value.directoryPresenceCounts, directoryTypingByFamily)
                    ChatBadgeStore.updateFromSummaries(merged)
                    _uiState.update { it.copy(directorySummaries = merged) }
                }
            }
        }
        families.forEach { fam ->
            val fid = fam.familyId
            viewModelScope.launch(Dispatchers.IO) {
                val mems = runCatching { mainRepo.getFamilyMembers(fid) }.getOrDefault(emptyList())
                directoryMembersCache[fid] = mems
                publishDirectoryPresenceCounts()
            }
            directoryRegistrations += chatRepo.listenFamilyPresence(fid) { byUid ->
                directoryPresenceDocs[fid] = byUid
                publishDirectoryPresenceCounts()
            }
        }
        directoryPresenceTickJob = viewModelScope.launch {
            while (true) {
                delay(8_000L)
                if (_uiState.value.showFamilyDirectory && families.isNotEmpty()) {
                    publishDirectoryPresenceCounts()
                }
            }
        }
    }

    private fun mergeDirectorySummaries(
        summaries: List<FamilyChatThreadSummary>,
        counts: Map<String, Int>,
        typingMap: Map<String, FamilyTypingSummary>
    ): List<FamilyChatThreadSummary> = summaries.map { s ->
        val fid = s.family.familyId
        s.copy(
            onlineMembersCount = counts[fid] ?: s.onlineMembersCount,
            typingSummary = typingMap[fid] ?: FamilyTypingSummary(familyId = fid)
        )
    }

    private fun publishDirectoryPresenceCounts() {
        val now = System.currentTimeMillis()
        val counts = mutableMapOf<String, Int>()
        val typingMap = mutableMapOf<String, FamilyTypingSummary>()
        val currentUid = _uiState.value.currentUid
        val families = _uiState.value.authorizedFamilies
        families.forEach { fam ->
            val fid = fam.familyId
            val docs = directoryPresenceDocs[fid].orEmpty()
            val members = directoryMembersCache[fid].orEmpty()
            val resolvedCount = if (members.isNotEmpty()) {
                PresenceEvaluator.buildFamilyPresenceSummary(
                    familyId = fid,
                    members = members,
                    memberProfiles = emptyMap(),
                    presenceByUid = docs,
                    nowMillis = now
                ).onlineCount
            } else {
                docs.values.count { doc ->
                    val vis = PresenceEvaluator.parseVisibilityMode(doc.visibilityMode)
                    doc.sessions.values.any { PresenceEvaluator.isSessionLive(it, vis, fid, now) }
                }
            }
            counts[fid] = resolvedCount
            typingMap[fid] = TypingIndicatorPolicy.buildTypingSummary(
                familyId = fid,
                currentUid = currentUid,
                members = members,
                memberProfiles = emptyMap(),
                presenceByUid = docs,
                nowMillis = now
            )
        }
        directoryTypingByFamily.clear()
        directoryTypingByFamily.putAll(typingMap)
        _uiState.update { state ->
            state.copy(
                directoryPresenceCounts = counts,
                directorySummaries = mergeDirectorySummaries(state.directorySummaries, counts, typingMap)
            )
        }
        scheduleDirectoryTypingExpiry(typingMap.values, now)
    }

    private fun scheduleDirectoryTypingExpiry(
        summaries: Collection<FamilyTypingSummary>,
        nowMillis: Long
    ) {
        directoryTypingExpiryJob?.cancel()
        val delayMs = TypingIndicatorPolicy.nextExpiryDelayMillis(summaries, nowMillis) ?: return
        directoryTypingExpiryJob = viewModelScope.launch {
            delay(delayMs)
            publishDirectoryPresenceCounts()
        }
    }

    private fun publishActivePresence(nowMillis: Long = System.currentTimeMillis()) {
        val state = _uiState.value
        val fam = state.activeFamily ?: return
        val summary = PresenceEvaluator.buildFamilyPresenceSummary(
            familyId = fam.familyId,
            members = state.members,
            memberProfiles = state.memberProfiles,
            presenceByUid = activeRawPresence,
            nowMillis = nowMillis
        )
        val typingSummary = TypingIndicatorPolicy.buildTypingSummary(
            familyId = fam.familyId,
            currentUid = state.currentUid,
            members = state.members,
            memberProfiles = state.memberProfiles,
            presenceByUid = activeRawPresence,
            nowMillis = nowMillis
        )
        _uiState.update {
            it.copy(
                presenceSummary = summary,
                presenceByUid = activeRawPresence.toMap(),
                activeTypingSummary = typingSummary
            )
        }
        activeTypingExpiryJob?.cancel()
        val nextDelay = TypingIndicatorPolicy.nextExpiryDelayMillis(listOf(typingSummary), nowMillis)
        if (nextDelay != null) {
            activeTypingExpiryJob = viewModelScope.launch {
                delay(nextDelay)
                publishActivePresence(System.currentTimeMillis())
            }
        }
    }

    fun onComposerTextChanged(newText: String, isEditing: Boolean = false) {
        val state = _uiState.value
        val fid = state.activeFamily?.familyId.orEmpty()
        val uid = state.currentUid
        if (fid.isBlank() || uid.isBlank() || isEditing || !state.canSend) {
            if (isBroadcastingTyping) stopTyping(typingFamilyId.ifBlank { fid })
            return
        }
        val visibility = PresenceManager.currentVisibility()
        if (visibility == PresenceVisibilityMode.HIDDEN) {
            if (isBroadcastingTyping) stopTyping(typingFamilyId.ifBlank { fid })
            return
        }
        if (newText.isBlank()) {
            stopTyping(fid)
            return
        }

        val now = System.currentTimeMillis()
        if (typingFamilyId.isNotBlank() && typingFamilyId != fid) {
            stopTyping(typingFamilyId)
        }
        typingFamilyId = fid
        val shouldWrite = TypingIndicatorPolicy.shouldPublishTypingRefresh(
            isCurrentlyBroadcasting = isBroadcastingTyping,
            lastSentAtMillis = lastTypingSentAtMillis,
            nowMillis = now
        )
        if (shouldWrite) {
            isBroadcastingTyping = true
            lastTypingSentAtMillis = now
            val awayMs = PresenceManager.currentAwayMinutes() * 60_000L
            viewModelScope.launch(Dispatchers.IO) {
                chatRepo.updateTypingState(
                    familyId = fid,
                    uid = uid,
                    isTyping = true,
                    visibilityMode = visibility,
                    awayThresholdMillis = awayMs
                )
            }
        }
        typingIdleStopJob?.cancel()
        typingIdleStopJob = viewModelScope.launch {
            delay(TypingIndicatorPolicy.TYPING_IDLE_STOP_MS)
            stopTyping(fid)
        }
    }

    fun stopTyping(familyId: String = typingFamilyId) {
        typingIdleStopJob?.cancel()
        typingIdleStopJob = null
        val targetFid = familyId.ifBlank { typingFamilyId }
        val wasBroadcasting = isBroadcastingTyping
        if (targetFid == typingFamilyId || familyId.isBlank()) {
            isBroadcastingTyping = false
            lastTypingSentAtMillis = 0L
            typingFamilyId = ""
        }
        if (!wasBroadcasting || targetFid.isBlank()) return
        PresenceManager.clearTypingAsync(targetFid)
    }

    private suspend fun subscribeToFamily(family: Family) {
        val prevTypingFid = typingFamilyId
        if (prevTypingFid.isNotBlank() && prevTypingFid != family.familyId) {
            stopTyping(prevTypingFid)
        }
        clearListeners()
        liveMessages = emptyList()
        olderMessages = emptyList()
        pendingOutgoingMessages = emptyList()
        rawPinnedMessages = emptyList()
        rawStarredMessages = emptyList()
        rawHiddenMessageIds = emptySet()
        rawClearMarker = null
        // Reutiliza la caché de presencia del directorio para evitar parpadeos al entrar al chat.
        activeRawPresence = directoryPresenceDocs[family.familyId].orEmpty()

        val uid = _uiState.value.currentUid.ifBlank { withContext(Dispatchers.IO) { chatRepo.getCurrentUserId() }.orEmpty() }
        val (members, profiles) = withContext(Dispatchers.IO) {
            chatRepo.ensureChatExists(family)
            chatRepo.getMembersWithProfiles(family.familyId)
        }

        PresenceManager.setChatContext(inChatNow = true, familyId = family.familyId)
        com.feliz.medfamilia.util.ChatMessageNotifier.setActiveChat(appContext, family.familyId)

        _uiState.update {
            it.copy(
                activeFamily = family,
                members = members,
                memberProfiles = profiles,
                hasMoreOlder = true,
                unreadWhileScrolledCount = 0
            )
        }
        publishActivePresence()

        registrations += chatRepo.listenFamilyPresence(family.familyId) { presenceByUid ->
            activeRawPresence = presenceByUid
            directoryPresenceDocs[family.familyId] = presenceByUid
            publishActivePresence()
            publishDirectoryPresenceCounts()
        }

        val memberUids = (members.map { it.uid } + uid).filter { it.isNotBlank() }.distinct()
        registrations += chatRepo.listenMemberProfiles(memberUids) { updatedProfiles ->
            _uiState.update { state ->
                val mergedProfiles = state.memberProfiles + updatedProfiles
                val updatedInspected = state.inspectedProfile?.let { currentView ->
                    val fresh = updatedProfiles[currentView.uid]
                    if (fresh != null) {
                        val isSelf = currentView.uid == state.currentUid
                        val canShowAvatar = fresh.profilePublic || isSelf
                        currentView.copy(
                            displayName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = fresh.nombre,
                                knownUid = currentView.uid,
                                resolvedProfiles = mapOf(currentView.uid to currentView.displayName)
                            ),
                            username = if (canShowAvatar) fresh.username else "",
                            bio = if (canShowAvatar) fresh.bio else "",
                            isPublic = fresh.profilePublic,
                            userForAvatar = if (canShowAvatar) fresh else null
                        )
                    } else currentView
                }
                state.copy(
                    memberProfiles = mergedProfiles,
                    inspectedProfile = updatedInspected
                )
            }
            publishActivePresence()
        }

        registrations += chatRepo.listenChatConfig(family.familyId, family.name) { cfg ->
            val eval = ChatScheduleEvaluator.evaluate(cfg)
            ChatScheduleCoordinator.scheduleNextBoundary(appContext, family.familyId, eval)
            // No sobrescribir activeFamily (nombre/descripción/avatar) desde family_chats:
            // families es la fuente principal de nombre, descripción y avatar familiar.
            _uiState.update { cur ->
                val syncedDirs = cur.directorySummaries.map { s ->
                    if (s.family.familyId == family.familyId) {
                        s.copy(config = cfg)
                    } else s
                }
                cur.copy(
                    directorySummaries = syncedDirs,
                    chatConfig = cfg,
                    scheduleEvaluation = eval
                )
            }
        }
        registrations += chatRepo.listenUserPrefs(family.familyId, uid) { prefs ->
            _uiState.update { it.copy(userPrefs = prefs) }
        }
        registrations += chatRepo.listenHiddenMessageIds(family.familyId, uid) { ids ->
            rawHiddenMessageIds = ids
            _uiState.update { it.copy(hiddenMessageIds = ids) }
            publishActivePins()
            publishStarredMessages()
            mergeAndPublishMessages(family.familyId, uid)
        }
        registrations += chatRepo.listenChatClearMarker(family.familyId, uid) { marker ->
            rawClearMarker = marker
            _uiState.update { it.copy(clearMarker = marker) }
            publishActivePins()
            publishStarredMessages()
            mergeAndPublishMessages(family.familyId, uid)
        }
        registrations += chatRepo.listenPinnedMessages(
            familyId = family.familyId,
            onPinned = { activePinned ->
                rawPinnedMessages = activePinned
                publishActivePins()
            },
            onExpiredPinsDetected = { expiredPins ->
                viewModelScope.launch(Dispatchers.IO) {
                    chatRepo.cleanupExpiredPins(family.familyId, expiredPins)
                }
            }
        )
        registrations += chatRepo.listenStarredMessages(family.familyId) { activeStarred ->
            rawStarredMessages = activeStarred
            publishStarredMessages()
        }
        val currentMember = members.firstOrNull { it.uid == uid }
        val adminNow = ChatPolicies.isAdmin(family, currentMember, uid)
        registrations += chatRepo.listenScheduledMessages(
            familyId = family.familyId,
            uid = uid,
            isAdmin = adminNow
        ) { scheduled ->
            _uiState.update { it.copy(scheduledMessages = scheduled) }
        }
        registrations += chatRepo.listenLatestMessages(
            familyId = family.familyId,
            pageSize = pageSize,
            onMessages = { incoming ->
                liveMessages = incoming
                mergeAndPublishMessages(family.familyId, uid)
            },
            onError = { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err) }
            }
        )

        expiryJob?.cancel()
        expiryJob = viewModelScope.launch {
            while (true) {
                delay(5_000L)
                val currentFamily = _uiState.value.activeFamily?.familyId ?: continue
                val now = System.currentTimeMillis()
                publishActivePresence(now)
                val curCfg = _uiState.value.chatConfig
                val curEval = ChatScheduleEvaluator.evaluate(curCfg, now)
                if (curEval != _uiState.value.scheduleEvaluation) {
                    _uiState.update { it.copy(scheduleEvaluation = curEval) }
                    val activeFam = _uiState.value.activeFamily
                    if (activeFam != null) {
                        viewModelScope.launch(Dispatchers.IO) {
                            chatRepo.syncScheduleTransitionIfNeeded(appContext, activeFam, _uiState.value.currentMember)
                        }
                    }
                }
                val allRaw = (olderMessages + liveMessages).distinctBy { it.messageId }
                val hasExpiredMsgs = allRaw.any { ChatPolicies.isMessageExpired(it, now) }
                val expiredPins = (rawPinnedMessages + allRaw).distinctBy { it.messageId }
                    .filter { ChatPolicies.isPinExpired(it, now) }
                if (hasExpiredMsgs || expiredPins.isNotEmpty()) {
                    publishActivePins()
                    mergeAndPublishMessages(currentFamily, uid)
                    withContext(Dispatchers.IO) {
                        chatRepo.cleanupExpiredMessages(currentFamily, allRaw)
                        chatRepo.cleanupExpiredPins(currentFamily, expiredPins)
                    }
                }
            }
        }
    }

    private fun publishActivePins() {
        val now = System.currentTimeMillis()
        val active = rawPinnedMessages
            .filter {
                ChatPolicies.isActivelyPinned(it, now) &&
                    it.messageId !in rawHiddenMessageIds &&
                    !ChatPolicies.isClearedForUser(it, rawClearMarker)
            }
            .sortedByDescending { it.pinnedAt }
        _uiState.update { it.copy(pinnedMessages = active) }
    }

    private fun publishStarredMessages() {
        val now = System.currentTimeMillis()
        val active = rawStarredMessages
            .filter {
                !it.deletedForAll &&
                    !ChatPolicies.isMessageExpired(it, now) &&
                    it.messageId !in rawHiddenMessageIds &&
                    !ChatPolicies.isClearedForUser(it, rawClearMarker)
            }
            .sortedByDescending { it.starredAt }
        _uiState.update { it.copy(starredMessages = active) }
    }

    private fun mergeAndPublishMessages(familyId: String, uid: String) {
        val now = System.currentTimeMillis()
        val syncedIds = (olderMessages + liveMessages).map { it.messageId }.toSet()
        pendingOutgoingMessages = pendingOutgoingMessages.filter { it.messageId !in syncedIds }
        val combined = (olderMessages + liveMessages + pendingOutgoingMessages)
            .associateBy { it.messageId }
            .values
            .filter {
                !ChatPolicies.isMessageExpired(it, now) &&
                    it.messageId !in rawHiddenMessageIds &&
                    !ChatPolicies.isClearedForUser(it, rawClearMarker)
            }
            .map { msg ->
                if (ChatPolicies.isPinExpired(msg, now)) {
                    msg.copy(
                        pinned = false,
                        pinnedByUid = "",
                        pinnedByName = "",
                        pinnedAt = 0L,
                        pinMode = ChatPinMode.PERMANENT.name,
                        pinDurationSeconds = 0L,
                        pinExpiresAt = null
                    )
                } else msg
            }
            .let { com.feliz.medfamilia.util.ChatSystemEventPolicy.filterVisibleConversationMessages(it) }

        _uiState.update {
            it.copy(
                isLoading = false,
                visibleMessages = combined
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            // Solo se registra entrega (`deliveredTo`); `readBy` y `lastReadAt` se actualizan
            // únicamente cuando el usuario está al final o baja para ver los mensajes nuevos.
            chatRepo.acknowledgeDeliveryOnly(
                familyId = familyId,
                uid = uid,
                messages = combined.filter { !it.isLocalPending }.takeLast(30)
            )
            val rawAll = (olderMessages + liveMessages).distinctBy { it.messageId }
            chatRepo.cleanupExpiredMessages(familyId, rawAll)
        }
    }

    private var lastMarkedReadSignature: String = ""

    fun markVisibleMessagesAsRead(familyId: String, messages: List<ChatMessage>) {
        val uid = _uiState.value.currentUid
        if (familyId.isBlank() || uid.isBlank()) return
        val nonPending = messages.filter { !it.isLocalPending }
        val newestTs = nonPending.maxOfOrNull { it.createdAt } ?: 0L
        val unreadForMeCount = nonPending.count {
            it.senderId != uid && !it.deletedForAll && !ChatPolicies.isSystemEvent(it) && uid !in it.readBy
        }
        val sig = "$familyId|$newestTs|$unreadForMeCount|${_uiState.value.userPrefs.readReceiptsEnabled}"
        if (sig == lastMarkedReadSignature) return
        lastMarkedReadSignature = sig

        com.feliz.medfamilia.util.ChatMessageNotifier.clearChatNotification(appContext, familyId)
        _uiState.update { state ->
            val updatedSummaries = ChatPolicies.sortDirectorySummaries(
                state.directorySummaries.map { summary ->
                    if (summary.family.familyId == familyId) {
                        summary.copy(
                            unreadCount = 0,
                            userPrefs = summary.userPrefs.copy(markedUnread = false, markedUnreadAt = 0L)
                        )
                    } else summary
                }
            )
            ChatBadgeStore.updateFromSummaries(updatedSummaries)
            state.copy(
                unreadWhileScrolledCount = 0,
                directorySummaries = updatedSummaries
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            chatRepo.acknowledgeDeliveryAndRead(
                familyId = familyId,
                uid = uid,
                messages = nonPending.takeLast(30),
                readReceiptsEnabled = _uiState.value.userPrefs.readReceiptsEnabled
            )
        }
    }

    fun loadOlderMessages() {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId ?: return
        if (state.isLoadingOlder || !state.hasMoreOlder) return
        val oldestCreatedAt = state.visibleMessages.minOfOrNull { it.createdAt } ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlder = true) }
            val loaded = withContext(Dispatchers.IO) {
                chatRepo.loadOlderMessages(
                    familyId = famId,
                    beforeCreatedAt = oldestCreatedAt,
                    pageSize = pageSize,
                    afterClearedAt = rawClearMarker?.clearedAt ?: 0L,
                    lastClearedMessageId = rawClearMarker?.lastClearedMessageId.orEmpty()
                )
            }
            if (loaded.isEmpty()) {
                _uiState.update { it.copy(isLoadingOlder = false, hasMoreOlder = false) }
            } else {
                olderMessages = (loaded + olderMessages).distinctBy { it.messageId }.sortedBy { it.createdAt }
                _uiState.update { it.copy(isLoadingOlder = false, hasMoreOlder = loaded.size >= pageSize) }
                mergeAndPublishMessages(famId, state.currentUid)
            }
        }
    }

    fun sendMessage(
        type: ChatMessageType,
        text: String,
        mediaUrl: String = "",
        mediaThumbnailUrl: String = "",
        mediaTitle: String = "",
        replyTo: ChatMessage? = null,
        individualTtlSeconds: Long = 0L,
        poll: ChatPoll? = null,
        onSuccess: () -> Unit = {}
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        val localMsgId = java.util.UUID.randomUUID().toString()
        val nowLocal = System.currentTimeMillis()
        val pendingMsg = ChatMessage(
            messageId = localMsgId,
            familyId = family.familyId,
            senderId = state.currentUid,
            senderName = state.currentUserName,
            senderUsername = state.memberProfiles[state.currentUid]?.username.orEmpty(),
            senderRole = state.currentMember?.role ?: "cuidador",
            type = type.name,
            text = text.trim(),
            mediaUrl = mediaUrl,
            mediaThumbnailUrl = mediaThumbnailUrl.ifBlank { mediaUrl },
            mediaTitle = mediaTitle,
            createdAt = nowLocal,
            replyToMessageId = replyTo?.messageId.orEmpty(),
            replyToSenderName = replyTo?.senderName.orEmpty(),
            replyToPreview = replyTo?.text.orEmpty(),
            replyToType = replyTo?.type.orEmpty(),
            poll = poll,
            recipientIds = state.members.map { it.uid }.filter { it.isNotBlank() && it != state.currentUid }.distinct(),
            isLocalPending = true
        )
        pendingOutgoingMessages = pendingOutgoingMessages + pendingMsg
        _uiState.update { it.copy(scrollToBottomTrigger = it.scrollToBottomTrigger + 1L) }
        mergeAndPublishMessages(family.familyId, state.currentUid)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.sendMessage(
                    family = family,
                    member = state.currentMember,
                    config = state.chatConfig,
                    type = type,
                    text = text,
                    mediaUrl = mediaUrl,
                    mediaThumbnailUrl = mediaThumbnailUrl,
                    mediaTitle = mediaTitle,
                    replyTo = replyTo,
                    individualTtlSeconds = individualTtlSeconds,
                    poll = poll,
                    membersWithProfiles = state.members to state.memberProfiles,
                    explicitMessageId = localMsgId
                )
            }
            res.onSuccess {
                pendingOutgoingMessages = pendingOutgoingMessages.filter { it.messageId != localMsgId }
                if (type in setOf(
                        ChatMessageType.GIF,
                        ChatMessageType.STICKER,
                        ChatMessageType.IMAGE,
                        ChatMessageType.VIDEO,
                        ChatMessageType.FILE,
                        ChatMessageType.AUDIO
                    ) && mediaUrl.isNotBlank()
                ) {
                    recordMediaUsed(
                        ChatMediaItem(
                            id = "used_${mediaUrl.hashCode()}",
                            title = mediaTitle.ifBlank { type.name },
                            url = mediaUrl,
                            thumbnailUrl = mediaThumbnailUrl.ifBlank { mediaUrl },
                            kind = type,
                            source = "Reciente"
                        )
                    )
                }
                onSuccess()
            }.onFailure { err ->
                pendingOutgoingMessages = pendingOutgoingMessages.filter { it.messageId != localMsgId }
                mergeAndPublishMessages(family.familyId, state.currentUid)
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_send_err)) }
            }
        }
    }

    fun loadChatMediaGallery() {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMediaGallery = true) }
            val allMsgs = withContext(Dispatchers.IO) {
                runCatching {
                    chatRepo.loadAllConversationMessagesForExport(
                        familyId = family.familyId,
                        hiddenMessageIds = rawHiddenMessageIds,
                        clearedAt = rawClearMarker?.clearedAt ?: 0L,
                        lastClearedMessageId = rawClearMarker?.lastClearedMessageId.orEmpty()
                    )
                }.getOrDefault(state.visibleMessages)
            }
            val categorized = withContext(Dispatchers.Default) {
                com.feliz.medfamilia.util.ChatMediaService.categorizeConversationContent(allMsgs, rawHiddenMessageIds)
            }
            _uiState.update {
                it.copy(
                    isLoadingMediaGallery = false,
                    mediaGallery = categorized
                )
            }
        }
    }

    fun setConversationArchived(
        familyId: String,
        archived: Boolean,
        keepArchivedOnNewMessage: Boolean = true
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setConversationArchived(familyId, archived, keepArchivedOnNewMessage)
            }
            res.onSuccess {
                refreshDirectory(reloadFamilies = false)
                _uiState.update { state ->
                    val updatedPrefs = if (state.activeFamily?.familyId == familyId) {
                        state.userPrefs.copy(archived = archived, keepArchivedOnNewMessage = keepArchivedOnNewMessage)
                    } else state.userPrefs
                    state.copy(
                        userPrefs = updatedPrefs,
                        statusBanner = if (archived) str(R.string.vm_chat_archived_self) else str(R.string.vm_chat_unarchived)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_archive_err)) }
            }
        }
    }

    fun editMessage(messageId: String, newText: String, onDone: () -> Unit = {}) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        stopTyping(family.familyId)
        val handles = state.members.map { m -> m.uid to (state.memberProfiles[m.uid]?.username.orEmpty()) }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.editMessage(family, messageId, newText, handles, state.canUseAllMention)
            }
            res.onSuccess { onDone() }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun deleteForEveryone(messageId: String) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.deleteMessageForEveryone(family, state.currentMember, state.currentUserName, messageId)
            }
            res.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun pinMessage(
        message: ChatMessage,
        mode: ChatPinMode,
        durationSeconds: Long
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        val wasPinned = message.pinned
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setPinMessage(
                    family = family,
                    member = state.currentMember,
                    actorName = state.currentUserName,
                    config = state.chatConfig,
                    messageId = message.messageId,
                    pin = true,
                    mode = mode,
                    durationSeconds = durationSeconds
                )
            }
            res.onSuccess {
                val banner = when {
                    wasPinned -> str(R.string.vm_chat_pin_updated_fmt, ChatPolicies.formatPinDurationLabel(lctx(), if (mode == ChatPinMode.TEMPORARY) durationSeconds else 0L))
                    mode == ChatPinMode.TEMPORARY -> str(R.string.vm_chat_pin_temp_fmt, ChatPolicies.formatPinDurationLabel(lctx(), durationSeconds))
                    else -> str(R.string.vm_chat_pin_perm)
                }
                _uiState.update { it.copy(statusBanner = banner) }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun unpinMessage(message: ChatMessage) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setPinMessage(
                    family = family,
                    member = state.currentMember,
                    actorName = state.currentUserName,
                    config = state.chatConfig,
                    messageId = message.messageId,
                    pin = false
                )
            }
            res.onSuccess {
                _uiState.update { it.copy(statusBanner = str(R.string.vm_chat_unpinned)) }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun togglePin(message: ChatMessage) {
        if (message.pinned) unpinMessage(message)
        else pinMessage(message, ChatPinMode.PERMANENT, 0L)
    }

    fun toggleReaction(messageId: String, emoji: String) {
        val famId = _uiState.value.activeFamily?.familyId ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.toggleReaction(famId, messageId, emoji)
            }
            res.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_rxn_update_err)) }
            }
        }
    }

    fun removeMyReaction(messageId: String, onResult: ((Result<Unit>) -> Unit)? = null) {
        val famId = _uiState.value.activeFamily?.familyId ?: run {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_chat_no_active))))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.removeMyReaction(famId, messageId)
            }
            res.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_rxn_remove_err)) }
            }
            onResult?.invoke(res)
        }
    }

    fun votePoll(messageId: String, optionId: String) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.votePoll(family, state.currentMember, state.chatConfig, messageId, optionId)
            }
            res.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun updateAdminConfig(
        updates: Map<String, Any>,
        auditDetails: String,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: run {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_chat_no_active))))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.updateChatConfig(family, state.currentMember, updates, auditDetails, state.chatConfig)
            }
            res.onSuccess {
                val updatedPhoto = updates["photoUrl"] as? String
                _uiState.update { cur ->
                    val nextCfg = if (updatedPhoto != null) cur.chatConfig.copy(photoUrl = updatedPhoto.trim()) else cur.chatConfig
                    val nextDirs = if (updatedPhoto != null) {
                        cur.directorySummaries.map { s ->
                            if (s.family.familyId == family.familyId) s.copy(config = s.config.copy(photoUrl = updatedPhoto.trim())) else s
                        }
                    } else cur.directorySummaries
                    cur.copy(
                        chatConfig = nextCfg,
                        directorySummaries = nextDirs,
                        statusBanner = if (updatedPhoto != null) str(R.string.vm_chat_photo_updated) else str(R.string.vm_chat_cfg_updated)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_cfg_err)) }
            }
            onResult?.invoke(res)
        }
    }

    fun deleteForMe(message: ChatMessage) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.hideMessageForMe(family, state.currentMember, message.messageId)
            }
            res.onSuccess {
                rawHiddenMessageIds = rawHiddenMessageIds + message.messageId
                _uiState.update { it.copy(hiddenMessageIds = rawHiddenMessageIds, statusBanner = str(R.string.vm_chat_deleted_for_me)) }
                publishActivePins()
                publishStarredMessages()
                mergeAndPublishMessages(family.familyId, state.currentUid)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun toggleStar(message: ChatMessage) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        val nextStar = !message.starred
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setStarMessage(
                    family = family,
                    member = state.currentMember,
                    actorName = state.currentUserName,
                    config = state.chatConfig,
                    messageId = message.messageId,
                    star = nextStar
                )
            }
            res.onSuccess {
                _uiState.update {
                    it.copy(statusBanner = if (nextStar) str(R.string.vm_chat_starred) else str(R.string.vm_chat_unstarred))
                }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun updateGroupInfo(
        newName: String,
        newDescription: String,
        newPhotoUrl: String? = null,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: run {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_chat_no_active))))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.updateGroupInfo(
                    family = family,
                    member = state.currentMember,
                    config = state.chatConfig,
                    newName = newName,
                    newDescription = newDescription,
                    newPhotoUrl = newPhotoUrl
                )
            }
            res.onSuccess {
                val cleanName = newName.trim()
                val cleanDesc = newDescription.trim()
                val nextPhoto = newPhotoUrl?.trim() ?: state.chatConfig.photoUrl
                val nameChanged = cleanName != family.name.trim() && state.canEditFamilyName
                // Nunca modificar descripción ni avatar de Familia al editar el Chat Familiar.
                val updatedFam = if (nameChanged) family.copy(name = cleanName) else family
                val syncedName = updatedFam.name.ifBlank { state.chatConfig.familyName }
                _uiState.update { cur ->
                    val nextCfg = cur.chatConfig.copy(
                        familyName = syncedName,
                        groupDescription = cleanDesc,
                        photoUrl = nextPhoto
                    )
                    cur.copy(
                        activeFamily = updatedFam,
                        authorizedFamilies = cur.authorizedFamilies.map { if (it.familyId == updatedFam.familyId) updatedFam else it },
                        directorySummaries = cur.directorySummaries.map { s ->
                            if (s.family.familyId == updatedFam.familyId) {
                                s.copy(family = updatedFam, config = s.config.copy(familyName = syncedName, groupDescription = cleanDesc, photoUrl = nextPhoto))
                            } else s
                        },
                        chatConfig = nextCfg,
                        statusBanner = str(R.string.vm_chat_group_info_updated)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_group_info_err)) }
            }
            onResult?.invoke(res)
        }
    }

    fun generateInviteFromChat() {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.createGroupInviteFromChat(family, state.currentMember, state.chatConfig)
            }
            res.onSuccess { inv ->
                _uiState.update {
                    it.copy(
                        latestGeneratedInvite = inv,
                        activeFamily = family.copy(inviteCode = inv.code, inviteToken = inv.token, inviteLink = inv.link),
                        statusBanner = str(R.string.vm_chat_invite_created_fmt, inv.code)
                    )
                }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun removeParticipantFromChat(target: FamilyMember) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.removeParticipantFromChat(family, state.currentMember, state.chatConfig, target)
            }
            res.onSuccess {
                val (mems, profs) = withContext(Dispatchers.IO) { chatRepo.getMembersWithProfiles(family.familyId) }
                _uiState.update {
                    it.copy(
                        members = mems,
                        memberProfiles = profs,
                        statusBanner = str(R.string.vm_chat_participant_removed)
                    )
                }
                publishActivePresence()
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun setConversationPinned(familyId: String, pinned: Boolean) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { chatRepo.setConversationPinned(familyId, pinned) }
            res.onSuccess {
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    val updatedSummaries = ChatPolicies.sortDirectorySummaries(
                        state.directorySummaries.map { summary ->
                            if (summary.family.familyId == familyId) {
                                summary.copy(
                                    userPrefs = summary.userPrefs.copy(
                                        pinned = pinned,
                                        pinnedAt = if (pinned) now else 0L
                                    )
                                )
                            } else summary
                        }
                    )
                    val updatedActivePrefs = if (state.activeFamily?.familyId == familyId) {
                        state.userPrefs.copy(pinned = pinned, pinnedAt = if (pinned) now else 0L)
                    } else state.userPrefs
                    state.copy(
                        directorySummaries = updatedSummaries,
                        userPrefs = updatedActivePrefs,
                        statusBanner = if (pinned) str(R.string.vm_chat_pinned_self) else str(R.string.vm_chat_chat_unpinned)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_pin_state_err)) }
            }
        }
    }

    fun setConversationReadState(familyId: String, markAsRead: Boolean) {
        val summary = _uiState.value.directorySummaries.firstOrNull { it.family.familyId == familyId }
        val latestTs = summary?.lastMessageAt ?: 0L
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setConversationReadState(familyId, markAsRead, latestTs)
            }
            res.onSuccess {
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    val updatedSummaries = state.directorySummaries.map { s ->
                        if (s.family.familyId == familyId) {
                            if (markAsRead) {
                                s.copy(
                                    unreadCount = 0,
                                    unreadDirectMentionsCount = 0,
                                    unreadAllMentionsCount = 0,
                                    userPrefs = s.userPrefs.copy(
                                        lastReadAt = maxOf(now, latestTs),
                                        markedUnread = false,
                                        markedUnreadAt = 0L
                                    )
                                )
                            } else {
                                s.copy(
                                    userPrefs = s.userPrefs.copy(
                                        markedUnread = true,
                                        markedUnreadAt = now
                                    )
                                )
                            }
                        } else s
                    }
                    ChatBadgeStore.updateFromSummaries(updatedSummaries)
                    state.copy(
                        directorySummaries = updatedSummaries,
                        statusBanner = if (markAsRead) str(R.string.vm_chat_marked_read) else str(R.string.vm_chat_marked_unread)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_read_state_err)) }
            }
        }
    }

    fun openDirectoryExport(family: Family) {
        _uiState.update {
            it.copy(
                directoryExportFamily = family,
                isExportingChat = false,
                exportProgressFraction = 0f,
                exportStatusMessage = "",
                lastExportResult = null
            )
        }
    }

    fun exportConversationForFamily(
        familyId: String,
        format: com.feliz.medfamilia.util.ChatExportFormat
    ) {
        val state = _uiState.value
        val family = state.authorizedFamilies.firstOrNull { it.familyId == familyId }
            ?: state.activeFamily?.takeIf { it.familyId == familyId }
            ?: return
        val uid = state.currentUid
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExportingChat = true,
                    exportProgressFraction = 0.02f,
                    exportStatusMessage = str(R.string.vm_chat_exp_loading),
                    lastExportResult = null
                )
            }
            val bundle = withContext(Dispatchers.IO) {
                val (members, profiles) = if (state.activeFamily?.familyId == familyId && state.members.isNotEmpty()) {
                    state.members to state.memberProfiles
                } else {
                    chatRepo.getMembersWithProfiles(familyId)
                }
                val myMember = members.firstOrNull { it.uid == uid }
                if (!ChatPolicies.canAccessChat(family, myMember, uid)) {
                    return@withContext null
                }
                val cfg = state.directorySummaries.firstOrNull { it.family.familyId == familyId }?.config
                    ?: state.chatConfig.takeIf { it.familyId == familyId }
                    ?: FamilyChatConfig(familyId = familyId, familyName = family.name)
                val hiddenIds = if (state.activeFamily?.familyId == familyId) rawHiddenMessageIds else emptySet()
                val clearMarkerForFamily = if (state.activeFamily?.familyId == familyId) {
                    rawClearMarker ?: chatRepo.getChatClearMarker(familyId, uid)
                } else {
                    chatRepo.getChatClearMarker(familyId, uid)
                }
                val msgs = runCatching {
                    chatRepo.loadAllConversationMessagesForExport(
                        familyId = familyId,
                        hiddenMessageIds = hiddenIds,
                        clearedAt = clearMarkerForFamily?.clearedAt ?: 0L,
                        lastClearedMessageId = clearMarkerForFamily?.lastClearedMessageId.orEmpty()
                    )
                }.getOrDefault(emptyList())
                val actorName = profiles[uid]?.nombre?.ifBlank { myMember?.name.orEmpty() }
                    ?: state.currentUserName
                Triple(Triple(members, profiles, cfg), msgs, actorName)
            }
            if (bundle == null) {
                _uiState.update {
                    it.copy(
                        isExportingChat = false,
                        exportProgressFraction = 0f,
                        exportStatusMessage = "",
                        errorMessage = str(R.string.vm_chat_exp_no_perm)
                    )
                }
                return@launch
            }
            val result = com.feliz.medfamilia.util.ChatExportEngine.exportConversationArchive(
                context = appContext,
                family = family,
                config = bundle.first.third,
                messages = bundle.second,
                members = bundle.first.first,
                memberProfiles = bundle.first.second,
                exportedByUid = uid,
                exportedByName = bundle.third,
                format = format,
                onProgress = { prog ->
                    _uiState.update {
                        it.copy(
                            exportProgressFraction = prog.progressFraction,
                            exportStatusMessage = prog.statusMessage
                        )
                    }
                }
            )
            result.onSuccess { exported ->
                _uiState.update {
                    it.copy(
                        isExportingChat = false,
                        exportProgressFraction = 1f,
                        exportStatusMessage = lctx().resources.getQuantityString(R.plurals.vm_chat_export_ready, exported.messageCount, exported.messageCount),
                        lastExportResult = exported,
                        statusBanner = str(R.string.vm_chat_exp_saved_fmt, exported.fileName)
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExportingChat = false,
                        exportProgressFraction = 0f,
                        exportStatusMessage = "",
                        errorMessage = err.message ?: str(R.string.vm_chat_exp_err)
                    )
                }
            }
        }
    }

    fun exportConversation(format: com.feliz.medfamilia.util.ChatExportFormat) {
        val family = _uiState.value.activeFamily ?: return
        exportConversationForFamily(family.familyId, format)
    }

    fun dismissExportResult() {
        _uiState.update {
            it.copy(
                directoryExportFamily = null,
                isExportingChat = false,
                exportProgressFraction = 0f,
                exportStatusMessage = "",
                lastExportResult = null
            )
        }
    }

    fun saveChatSettingsDraft(
        original: ChatSettingsDraft,
        updated: ChatSettingsDraft,
        onResult: (Result<Unit>) -> Unit
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: run {
            onResult(Result.failure(IllegalStateException(str(R.string.vm_chat_no_active))))
            return
        }
        val famId = family.familyId
        val isAdminNow = ChatPolicies.isAdmin(family, state.currentMember, state.currentUid)
        val userPrefsChanged = updated.hasUserPrefsChanges(original)
        val presenceChanged = updated.hasPresenceChanges(original)
        val (adminUpdates, adminAudit) = if (isAdminNow) {
            updated.diffAdminConfigUpdates(original)
        } else {
            emptyMap<String, Any>() to ""
        }
        if (!userPrefsChanged && !presenceChanged && adminUpdates.isEmpty()) {
            onResult(Result.success(Unit))
            return
        }
        viewModelScope.launch {
            var firstError: Throwable? = null
            var savedPrefs: ChatUserPrefs? = null
            if (userPrefsChanged) {
                val mergedPrefs = state.userPrefs.copy(
                    uid = state.currentUid,
                    familyId = famId,
                    readReceiptsEnabled = updated.readReceiptsEnabled,
                    notifyOnChatOpen = updated.notifyOnChatOpen,
                    notifyOnChatClose = updated.notifyOnChatClose,
                    notifyOnScheduleChange = updated.notifyOnScheduleChange,
                    notifyOnExtraordinaryOpen = updated.notifyOnExtraordinaryOpen,
                    notifyOnExtraordinaryClose = updated.notifyOnExtraordinaryClose
                )
                val prefsRes = withContext(Dispatchers.IO) { chatRepo.updateUserPrefs(famId, mergedPrefs) }
                prefsRes.onSuccess { savedPrefs = mergedPrefs }
                    .onFailure { if (firstError == null) firstError = it }
            }
            var presenceSaved = false
            if (presenceChanged) {
                val presRes = withContext(Dispatchers.IO) {
                    PresenceManager.saveUserPresencePrivacy(updated.presenceVisibility, updated.awayMinutes)
                }
                presRes.onSuccess {
                    presenceSaved = true
                    publishActivePresence()
                }.onFailure { if (firstError == null) firstError = it }
            }
            var adminConfigSaved = false
            if (adminUpdates.isNotEmpty()) {
                val cfgRes = withContext(Dispatchers.IO) {
                    chatRepo.updateChatConfig(family, state.currentMember, adminUpdates, adminAudit, state.chatConfig)
                }
                cfgRes.onSuccess { adminConfigSaved = true }
                    .onFailure { if (firstError == null) firstError = it }
            }

            _uiState.update { cur ->
                val nextCfg = if (adminConfigSaved) {
                    cur.chatConfig.copy(
                        allowMemberPin = updated.allowMemberPin,
                        allowMemberUnpin = updated.allowMemberUnpin,
                        allowMemberEditGroupInfo = updated.allowMemberEditGroupInfo,
                        allowMemberManageParticipants = updated.allowMemberManageParticipants,
                        allowMemberChangeGroupPhoto = updated.allowMemberChangeGroupPhoto,
                        allowMemberManageStarred = updated.allowMemberManageStarred,
                        adminOnly = updated.adminOnly,
                        chatPausedByAdmin = updated.chatPausedByAdmin,
                        disappearingDurationSeconds = updated.disappearingDurationSeconds,
                        allowMemberPolls = updated.allowMemberPolls,
                        allowMemberAllMention = updated.allowMemberAllMention
                    )
                } else cur.chatConfig
                cur.copy(
                    chatConfig = nextCfg,
                    userPrefs = savedPrefs ?: cur.userPrefs,
                    myPresenceVisibility = if (presenceSaved) updated.presenceVisibility else cur.myPresenceVisibility,
                    myAwayMinutes = if (presenceSaved) updated.awayMinutes.coerceIn(1, 60) else cur.myAwayMinutes,
                    statusBanner = if (firstError == null) str(R.string.vm_chat_settings_saved) else cur.statusBanner,
                    errorMessage = firstError?.message ?: cur.errorMessage
                )
            }
            if (firstError == null) {
                onResult(Result.success(Unit))
            } else {
                onResult(Result.failure(firstError!!))
            }
        }
    }

    fun saveChatScheduleConfig(
        autoScheduleEnabled: Boolean,
        autoSchedulePaused: Boolean,
        scheduleTimeZone: String,
        closedWritePolicy: ChatClosedWritePolicy,
        daySchedules: Map<String, ChatDayScheduleConfig>,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: run {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_chat_no_active))))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.updateChatScheduleConfig(
                    family = family,
                    member = state.currentMember,
                    currentConfig = state.chatConfig,
                    autoScheduleEnabled = autoScheduleEnabled,
                    autoSchedulePaused = autoSchedulePaused,
                    scheduleTimeZone = scheduleTimeZone,
                    closedWritePolicy = closedWritePolicy,
                    daySchedules = daySchedules
                )
            }
            res.onSuccess { updatedCfg ->
                val eval = ChatScheduleEvaluator.evaluate(updatedCfg)
                ChatScheduleCoordinator.scheduleNextBoundary(appContext, family.familyId, eval)
                if (eval.isOpen || eval.closedWritePolicy == ChatClosedWritePolicy.ADMINS_ONLY) {
                    withContext(Dispatchers.IO) {
                        chatRepo.deliverDueScheduledMessagesForCurrentUser(family, state.currentMember, updatedCfg)
                    }
                }
                _uiState.update {
                    it.copy(
                        chatConfig = updatedCfg,
                        scheduleEvaluation = eval,
                        statusBanner = str(R.string.vm_chat_sched_saved)
                    )
                }
                onResult?.invoke(Result.success(Unit))
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
                onResult?.invoke(Result.failure(err))
            }
        }
    }

    fun applyManualScheduleAction(
        action: ManualChatControlAction,
        untilMillis: Long? = null,
        reason: String = ""
    ) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.applyManualChatControl(
                    family = family,
                    member = state.currentMember,
                    actorName = state.currentUserName,
                    currentConfig = state.chatConfig,
                    action = action,
                    untilMillis = untilMillis,
                    reason = reason
                )
            }
            res.onSuccess { updatedCfg ->
                val eval = ChatScheduleEvaluator.evaluate(updatedCfg)
                ChatScheduleCoordinator.scheduleNextBoundary(appContext, family.familyId, eval)
                val msg = when (action) {
                    ManualChatControlAction.OPEN_MANUAL -> str(R.string.vm_chat_ctrl_open_manual)
                    ManualChatControlAction.CLOSE_MANUAL -> str(R.string.vm_chat_ctrl_close_manual)
                    ManualChatControlAction.EXTRAORDINARY_OPEN -> str(R.string.vm_chat_ctrl_extra_open)
                    ManualChatControlAction.EXTRAORDINARY_CLOSE -> str(R.string.vm_chat_ctrl_extra_close)
                    ManualChatControlAction.PAUSE_SCHEDULE -> str(R.string.vm_chat_ctrl_paused)
                    ManualChatControlAction.RESUME_SCHEDULE -> str(R.string.vm_chat_ctrl_resumed)
                    ManualChatControlAction.RETURN_TO_AUTO -> str(R.string.vm_chat_ctrl_auto)
                }
                _uiState.update {
                    it.copy(
                        chatConfig = updatedCfg,
                        scheduleEvaluation = eval,
                        statusBanner = msg
                    )
                }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun updateScheduleNotificationPrefs(
        notifyOpen: Boolean? = null,
        notifyClose: Boolean? = null,
        notifyScheduleChange: Boolean? = null,
        notifyExtraOpen: Boolean? = null,
        notifyExtraClose: Boolean? = null
    ) {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId ?: return
        val newPrefs = state.userPrefs.copy(
            uid = state.currentUid,
            familyId = famId,
            notifyOnChatOpen = notifyOpen ?: state.userPrefs.notifyOnChatOpen,
            notifyOnChatClose = notifyClose ?: state.userPrefs.notifyOnChatClose,
            notifyOnScheduleChange = notifyScheduleChange ?: state.userPrefs.notifyOnScheduleChange,
            notifyOnExtraordinaryOpen = notifyExtraOpen ?: state.userPrefs.notifyOnExtraordinaryOpen,
            notifyOnExtraordinaryClose = notifyExtraClose ?: state.userPrefs.notifyOnExtraordinaryClose
        )
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { chatRepo.updateUserPrefs(famId, newPrefs) }
            res.onSuccess {
                _uiState.update { it.copy(userPrefs = newPrefs, statusBanner = str(R.string.vm_chat_notif_prefs_saved)) }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun toggleManualOpenClosedForFamily(familyId: String, closeNow: Boolean) {
        val state = _uiState.value
        val summary = state.directorySummaries.firstOrNull { it.family.familyId == familyId } ?: return
        val family = summary.family
        val action = if (closeNow) ManualChatControlAction.CLOSE_MANUAL else ManualChatControlAction.OPEN_MANUAL
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val (members, profiles) = chatRepo.getMembersWithProfiles(familyId)
                val myMember = members.firstOrNull { it.uid == state.currentUid }
                val actorName = profiles[state.currentUid]?.nombre?.ifBlank { myMember?.name.orEmpty() }
                    ?: "Administrador"
                chatRepo.applyManualChatControl(
                    family = family,
                    member = myMember,
                    actorName = actorName,
                    currentConfig = summary.config,
                    action = action
                )
            }
            res.onSuccess { updatedCfg ->
                val eval = ChatScheduleEvaluator.evaluate(updatedCfg)
                ChatScheduleCoordinator.scheduleNextBoundary(appContext, family.familyId, eval)
                _uiState.update { st ->
                    val updatedSummaries = st.directorySummaries.map { s ->
                        if (s.family.familyId == familyId) s.copy(config = updatedCfg) else s
                    }
                    st.copy(
                        directorySummaries = updatedSummaries,
                        chatConfig = if (st.activeFamily?.familyId == familyId) updatedCfg else st.chatConfig,
                        scheduleEvaluation = if (st.activeFamily?.familyId == familyId) eval else st.scheduleEvaluation,
                        statusBanner = if (closeNow) str(R.string.vm_chat_ctrl_close_manual) else str(R.string.vm_chat_ctrl_open_manual)
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_toggle_state_err)) }
            }
        }
    }

    fun muteChatForFamily(familyId: String, durationMillis: Long?, indefinite: Boolean) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.setConversationMuted(familyId, durationMillis, indefinite)
            }
            res.onSuccess { until ->
                _uiState.update { state ->
                    val updatedSummaries = state.directorySummaries.map { s ->
                        if (s.family.familyId == familyId) {
                            s.copy(
                                userPrefs = s.userPrefs.copy(
                                    mutedIndefinite = indefinite,
                                    mutedUntilMillis = until
                                )
                            )
                        } else s
                    }
                    ChatBadgeStore.updateFromSummaries(updatedSummaries)
                    val updatedActivePrefs = if (state.activeFamily?.familyId == familyId) {
                        state.userPrefs.copy(mutedIndefinite = indefinite, mutedUntilMillis = until)
                    } else state.userPrefs
                    val msg = if (indefinite || until > 0L) str(R.string.vm_chat_muted_self) else str(R.string.vm_chat_unmuted)
                    state.copy(
                        directorySummaries = updatedSummaries,
                        userPrefs = updatedActivePrefs,
                        statusBanner = msg
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_mute_err)) }
            }
        }
    }

    fun muteChat(durationMillis: Long?, indefinite: Boolean) {
        val famId = _uiState.value.activeFamily?.familyId ?: return
        muteChatForFamily(famId, durationMillis, indefinite)
    }

    fun setReadReceiptsEnabled(enabled: Boolean) {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId ?: return
        val newPrefs = state.userPrefs.copy(
            uid = state.currentUid,
            familyId = famId,
            readReceiptsEnabled = enabled
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { chatRepo.updateUserPrefs(famId, newPrefs) }
            _uiState.update {
                it.copy(statusBanner = if (enabled) str(R.string.vm_chat_receipts_on) else str(R.string.vm_chat_receipts_off))
            }
        }
    }

    fun scheduleMessage(scheduled: ScheduledChatMessage) {
        val state = _uiState.value
        val family = _uiState.value.authorizedFamilies.firstOrNull { it.familyId == scheduled.familyId }
            ?: state.activeFamily ?: return
        viewModelScope.launch {
            val member = if (family.familyId == state.activeFamily?.familyId) state.currentMember else {
                withContext(Dispatchers.IO) {
                    mainRepo.getFamilyMembers(family.familyId).firstOrNull { it.uid == state.currentUid }
                }
            }
            val res = withContext(Dispatchers.IO) {
                chatRepo.saveScheduledMessage(family, member, state.currentUserName, scheduled)
            }
            res.onSuccess { saved ->
                val delayMs = (saved.scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(1000L)
                ChatScheduleCoordinator.enqueuePeriodicCheck(appContext)
                ChatScheduleCoordinator.scheduleExactOneShot(appContext, delayMs, saved.scheduledId)
                _uiState.update { it.copy(statusBanner = str(R.string.vm_chat_scheduled_fmt, saved.scheduledDate, saved.scheduledTime)) }
            }.onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun clearChatForFamily(familyId: String) {
        val cleanFamId = familyId.trim()
        if (cleanFamId.isEmpty() || !clearingChatFamilyIds.add(cleanFamId)) return
        val state = _uiState.value
        val family = state.activeFamily?.takeIf { it.familyId == cleanFamId }
            ?: state.authorizedFamilies.firstOrNull { it.familyId == cleanFamId }
            ?: run {
                clearingChatFamilyIds.remove(cleanFamId)
                return
            }
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    val member = if (state.activeFamily?.familyId == cleanFamId) {
                        state.currentMember
                    } else {
                        mainRepo.getFamilyMembers(cleanFamId).firstOrNull { it.uid == state.currentUid }
                    }
                    val latestKnown = if (state.activeFamily?.familyId == cleanFamId) {
                        (liveMessages + olderMessages).maxByOrNull { it.createdAt }
                    } else null
                    chatRepo.clearChatForMe(family, member, latestKnown)
                }
                res.onSuccess { marker ->
                    globalSearchCache.remove(cleanFamId)
                    val isActive = _uiState.value.activeFamily?.familyId == cleanFamId
                    if (isActive) {
                        rawClearMarker = marker
                        olderMessages = emptyList()
                        pendingOutgoingMessages = pendingOutgoingMessages.filterNot {
                            ChatPolicies.isClearedForUser(it, marker)
                        }
                    }
                    _uiState.update { current ->
                        val updatedSummaries = ChatPolicies.sortDirectorySummaries(
                            current.directorySummaries.map { summary ->
                                if (summary.family.familyId == cleanFamId) {
                                    summary.copy(
                                        lastMessageText = "",
                                        lastMessageSenderName = "",
                                        lastMessageAt = 0L,
                                        unreadCount = 0,
                                        unreadDirectMentionsCount = 0,
                                        unreadAllMentionsCount = 0,
                                        userPrefs = summary.userPrefs.copy(
                                            lastReadAt = maxOf(summary.userPrefs.lastReadAt, marker.clearedAt),
                                            markedUnread = false,
                                            markedUnreadAt = 0L
                                        )
                                    )
                                } else summary
                            }
                        )
                        ChatBadgeStore.updateFromSummaries(updatedSummaries)
                        val updatedHits = current.globalSearchMessageHits.filterNot { it.familyId == cleanFamId }
                        if (isActive) {
                            current.copy(
                                clearMarker = marker,
                                visibleMessages = emptyList(),
                                pinnedMessages = emptyList(),
                                starredMessages = emptyList(),
                                searchResults = emptyList(),
                                hasMoreOlder = false,
                                unreadWhileScrolledCount = 0,
                                directorySummaries = updatedSummaries,
                                globalSearchMessageHits = updatedHits,
                                statusBanner = str(R.string.vm_chat_cleared_self)
                            )
                        } else {
                            current.copy(
                                directorySummaries = updatedSummaries,
                                globalSearchMessageHits = updatedHits,
                                statusBanner = str(R.string.vm_chat_cleared_self)
                            )
                        }
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.message ?: str(R.string.vm_chat_clear_err))
                    }
                }
            } finally {
                clearingChatFamilyIds.remove(cleanFamId)
            }
        }
    }

    fun cancelScheduledMessage(scheduledId: String) {
        val state = _uiState.value
        val family = state.activeFamily ?: return
        val cleanId = scheduledId.trim()
        if (cleanId.isEmpty() || !cancelingScheduledIds.add(cleanId)) return
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    chatRepo.cancelScheduledMessage(family, state.currentMember, cleanId)
                }
                res.onSuccess {
                    _uiState.update { current ->
                        current.copy(
                            scheduledMessages = current.scheduledMessages.map { item ->
                                if (item.scheduledId == cleanId) item.copy(status = "CANCELADO") else item
                            },
                            statusBanner = str(R.string.vm_chat_sched_cancelled)
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.message ?: str(R.string.vm_chat_sched_cancel_err))
                    }
                }
            } finally {
                cancelingScheduledIds.remove(cleanId)
            }
        }
    }

    fun runSearch(
        query: String,
        authorId: String?,
        onlyPinned: Boolean,
        onlyMentionsToMe: Boolean,
        fromDateIso: String?,
        toDateIso: String?
    ) {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            val results = withContext(Dispatchers.IO) {
                chatRepo.searchHistoricalMessages(
                    familyId = famId,
                    query = query,
                    authorId = authorId,
                    onlyPinned = onlyPinned,
                    mentioningUid = if (onlyMentionsToMe) state.currentUid else null,
                    fromDateIso = fromDateIso,
                    toDateIso = toDateIso,
                    clearedAt = rawClearMarker?.clearedAt ?: 0L,
                    lastClearedMessageId = rawClearMarker?.lastClearedMessageId.orEmpty()
                ).filter {
                    it.messageId !in rawHiddenMessageIds &&
                        !ChatPolicies.isClearedForUser(it, rawClearMarker)
                }
            }
            _uiState.update { it.copy(isSearching = false, searchResults = results) }
        }
    }

    fun inspectMemberProfile(uid: String) {
        val famId = _uiState.value.activeFamily?.familyId ?: return
        viewModelScope.launch {
            val view = withContext(Dispatchers.IO) {
                mainRepo.getVisibleFamilyMemberProfile(uid, famId)
            }
            _uiState.update { it.copy(inspectedProfile = view) }
        }
    }

    fun dismissInspectedProfile() {
        _uiState.update { it.copy(inspectedProfile = null) }
    }

    fun requestJumpToMessage(messageId: String) {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId
        if (messageId in rawHiddenMessageIds) {
            _uiState.update {
                it.copy(errorMessage = str(R.string.vm_chat_jump_hidden))
            }
            return
        }
        val alreadyLoaded = state.visibleMessages.any { it.messageId == messageId }
        if (alreadyLoaded || famId.isNullOrBlank()) {
            _uiState.update { it.copy(pendingScrollMessageId = messageId) }
            return
        }
        viewModelScope.launch {
            val loadedContext = withContext(Dispatchers.IO) {
                chatRepo.loadMessagesUntilTarget(famId, messageId, pageSize)
            }
            if (loadedContext.none { it.messageId == messageId }) {
                _uiState.update {
                    it.copy(errorMessage = str(R.string.vm_chat_jump_missing))
                }
            } else if (loadedContext.firstOrNull { it.messageId == messageId }?.let {
                    ChatPolicies.isClearedForUser(it, rawClearMarker)
                } == true
            ) {
                _uiState.update {
                    it.copy(errorMessage = str(R.string.vm_chat_jump_cleared))
                }
            } else {
                olderMessages = (loadedContext + olderMessages).distinctBy { it.messageId }.sortedBy { it.createdAt }
                mergeAndPublishMessages(famId, state.currentUid)
                _uiState.update { it.copy(pendingScrollMessageId = messageId) }
            }
        }
    }

    fun consumeJumpToMessage() {
        _uiState.update { it.copy(pendingScrollMessageId = null) }
    }

    fun updateMyPresencePrivacy(
        visibility: PresenceVisibilityMode,
        awayMinutes: Int
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                PresenceManager.saveUserPresencePrivacy(visibility, awayMinutes)
            }
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        myPresenceVisibility = visibility,
                        myAwayMinutes = awayMinutes.coerceIn(1, 60),
                        statusBanner = str(R.string.vm_chat_presence_saved)
                    )
                }
                publishActivePresence()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }

    private fun persistMediaPrefs(uid: String, updated: ChatMediaPreferences) {
        viewModelScope.launch(Dispatchers.IO) {
            ChatMediaService.saveLocalMediaPrefs(appContext, uid, updated)
            chatRepo.saveUserMediaPrefs(updated)
        }
    }

    fun recordMediaUsed(item: ChatMediaItem) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank() || item.url.isBlank()) return
        val updated = ChatMediaLibraryPolicy.recordUsed(_uiState.value.mediaPrefs, item)
        _uiState.update { it.copy(mediaPrefs = updated) }
        persistMediaPrefs(uid, updated)
    }

    fun toggleFavoriteMedia(item: ChatMediaItem) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank() || item.url.isBlank()) return
        val (updated, added) = ChatMediaLibraryPolicy.toggleFavorite(_uiState.value.mediaPrefs, item)
        _uiState.update {
            it.copy(
                mediaPrefs = updated,
                statusBanner = if (added) str(R.string.vm_chat_fav_added) else str(R.string.vm_chat_fav_removed)
            )
        }
        persistMediaPrefs(uid, updated)
    }

    fun createMediaPack(
        category: com.feliz.medfamilia.util.MediaPickerCategory,
        name: String,
        initialItem: ChatMediaItem? = null,
        onResult: ((Result<ChatMediaPack>) -> Unit)? = null
    ) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_err_unauthenticated))))
            return
        }
        val (updated, res) = ChatMediaLibraryPolicy.createPack(
            prefs = _uiState.value.mediaPrefs,
            category = category,
            rawName = name,
            initialItem = initialItem
        )
        res.onSuccess { pack ->
            _uiState.update {
                it.copy(
                    mediaPrefs = updated,
                    statusBanner = if (initialItem != null) {
                        str(R.string.vm_chat_pack_created_added_fmt, pack.name)
                    } else {
                        str(R.string.vm_chat_pack_created_fmt, pack.name)
                    }
                )
            }
            persistMediaPrefs(uid, updated)
        }
        onResult?.invoke(res)
    }

    fun renameMediaPack(
        packId: String,
        newName: String,
        onResult: ((Result<ChatMediaPack>) -> Unit)? = null
    ) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_err_unauthenticated))))
            return
        }
        val (updated, res) = ChatMediaLibraryPolicy.renamePack(
            prefs = _uiState.value.mediaPrefs,
            packId = packId,
            rawNewName = newName
        )
        res.onSuccess { pack ->
            _uiState.update {
                it.copy(
                    mediaPrefs = updated,
                    statusBanner = str(R.string.vm_chat_pack_renamed_fmt, pack.name)
                )
            }
            persistMediaPrefs(uid, updated)
        }
        onResult?.invoke(res)
    }

    fun deleteMediaPack(packId: String) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) return
        val (updated, deleted) = ChatMediaLibraryPolicy.deletePack(_uiState.value.mediaPrefs, packId)
        if (!deleted) return
        _uiState.update {
            it.copy(
                mediaPrefs = updated,
                statusBanner = str(R.string.vm_chat_pack_deleted)
            )
        }
        persistMediaPrefs(uid, updated)
    }

    fun updateItemPackMemberships(
        item: ChatMediaItem,
        selectedPackIds: Set<String>,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_err_unauthenticated))))
            return
        }
        val (updated, res) = ChatMediaLibraryPolicy.setItemPackMemberships(
            prefs = _uiState.value.mediaPrefs,
            item = item,
            selectedPackIds = selectedPackIds
        )
        res.onSuccess {
            _uiState.update {
                it.copy(
                    mediaPrefs = updated,
                    statusBanner = str(R.string.vm_chat_packs_updated)
                )
            }
            persistMediaPrefs(uid, updated)
        }
        onResult?.invoke(res)
    }

    fun addItemToMediaPack(
        packId: String,
        item: ChatMediaItem,
        onResult: ((Result<Unit>) -> Unit)? = null
    ) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) {
            onResult?.invoke(Result.failure(IllegalStateException(str(R.string.vm_err_unauthenticated))))
            return
        }
        val (updated, res) = ChatMediaLibraryPolicy.addItemToPack(
            prefs = _uiState.value.mediaPrefs,
            packId = packId,
            item = item
        )
        res.onSuccess {
            if (updated !== _uiState.value.mediaPrefs) {
                _uiState.update {
                    it.copy(
                        mediaPrefs = updated,
                        statusBanner = str(R.string.vm_chat_pack_item_added)
                    )
                }
                persistMediaPrefs(uid, updated)
            }
        }
        onResult?.invoke(res)
    }

    fun removeItemFromMediaPack(packId: String, itemUrl: String) {
        val uid = _uiState.value.currentUid
        if (uid.isBlank()) return
        val (updated, removed) = ChatMediaLibraryPolicy.removeItemFromPack(
            prefs = _uiState.value.mediaPrefs,
            packId = packId,
            url = itemUrl
        )
        if (!removed) return
        _uiState.update {
            it.copy(
                mediaPrefs = updated,
                statusBanner = str(R.string.vm_chat_pack_item_removed)
            )
        }
        persistMediaPrefs(uid, updated)
    }

    fun acknowledgeMentionsViewed(visibleMessages: List<ChatMessage>) {
        val state = _uiState.value
        val famId = state.activeFamily?.familyId ?: return
        val uid = state.currentUid
        if (famId.isBlank() || uid.isBlank()) return
        val pending = visibleMessages.filter { ChatPolicies.isMentionUnreadForUser(it, uid) }
        if (pending.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            chatRepo.acknowledgeMentionsViewed(famId, uid, pending)
        }
    }

    fun updateConversationWallpaper(
        type: ChatWallpaperType,
        value: String,
        selectedOption: ChatWallpaperOption? = null
    ) {
        val famId = _uiState.value.activeFamily?.familyId ?: return
        val remoteMeta = if (type == ChatWallpaperType.REMOTE_IMAGE) selectedOption else null
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                chatRepo.updateConversationWallpaper(famId, type, value, remoteMeta)
            }
            res.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        userPrefs = state.userPrefs.copy(
                            wallpaperType = type.name,
                            wallpaperValue = value,
                            wallpaperThumbnailUrl = remoteMeta?.remoteThumbnailUrl.orEmpty(),
                            wallpaperTitle = remoteMeta?.title.orEmpty(),
                            wallpaperAuthor = remoteMeta?.author.orEmpty(),
                            wallpaperLicense = remoteMeta?.licenseLabel.orEmpty(),
                            wallpaperSource = remoteMeta?.sourcePlatform.orEmpty(),
                            wallpaperLandingUrl = remoteMeta?.sourceLandingUrl.orEmpty()
                        ),
                        statusBanner = if (type == ChatWallpaperType.DEFAULT) {
                            str(R.string.vm_chat_wp_default)
                        } else {
                            str(R.string.vm_chat_wp_applied)
                        }
                    )
                }
                refreshDirectory(reloadFamilies = false)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: str(R.string.vm_chat_wp_err)) }
            }
        }
    }

    fun forwardMessageToFamilies(sourceMessage: ChatMessage, targetFamilyIds: List<String>, onComplete: () -> Unit = {}) {
        forwardMessagesToFamilies(listOf(sourceMessage), targetFamilyIds, onComplete)
    }

    fun forwardMessagesToFamilies(
        sourceMessages: List<ChatMessage>,
        targetFamilyIds: List<String>,
        onComplete: () -> Unit = {}
    ) {
        if (_uiState.value.isForwarding) return
        val state = _uiState.value
        val valid = sourceMessages.filter {
            !it.deletedForAll && !ChatPolicies.isSystemEvent(it) && it.type != ChatMessageType.POLL.name
        }
        if (valid.isEmpty()) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_chat_fwd_no_valid)) }
            return
        }
        val sourceFamilyId = state.activeFamily?.familyId ?: valid.first().familyId
        val targets = state.authorizedFamilies.filter { it.familyId in targetFamilyIds }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_chat_fwd_no_target)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isForwarding = true) }
            val res = withContext(Dispatchers.IO) {
                chatRepo.forwardMessagesToFamilies(valid, targets, sourceFamilyId)
            }
            res.onSuccess { outcomes ->
                val fullGroups = outcomes.count { it.second.first == it.second.second }
                val totalSent = outcomes.sumOf { it.second.first }
                val totalExpected = outcomes.sumOf { it.second.second }
                val failedNames = outcomes.filter { it.second.first < it.second.second }.map { it.first }
                val banner = when {
                    failedNames.isEmpty() && valid.size == 1 && outcomes.size == 1 ->
                        str(R.string.vm_chat_fwd_one_to_one_fmt, outcomes.first().first)
                    failedNames.isEmpty() && valid.size == 1 ->
                        str(R.string.vm_chat_fwd_one_to_many_fmt, outcomes.size)
                    failedNames.isEmpty() && outcomes.size == 1 ->
                        str(R.string.vm_chat_fwd_many_to_one_fmt, valid.size, outcomes.first().first)
                    failedNames.isEmpty() ->
                        str(R.string.vm_chat_fwd_many_to_many_fmt, valid.size, outcomes.size)
                    totalSent == 0 ->
                        outcomes.firstNotNullOfOrNull { it.second.third } ?: str(R.string.vm_chat_fwd_fail_groups)
                    else ->
                        str(R.string.vm_chat_fwd_partial_fmt, totalSent, totalExpected, fullGroups, outcomes.size, failedNames.joinToString(", "))
                }
                _uiState.update {
                    it.copy(
                        isForwarding = false,
                        statusBanner = if (totalSent > 0) banner else null,
                        errorMessage = if (totalSent == 0) banner else null
                    )
                }
                refreshDirectory(reloadFamilies = false)
                onComplete()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isForwarding = false,
                        errorMessage = err.message ?: str(R.string.vm_chat_fwd_err)
                    )
                }
            }
        }
    }

    private fun clearListeners() {
        expiryJob?.cancel()
        expiryJob = null
        activeTypingExpiryJob?.cancel()
        activeTypingExpiryJob = null
        registrations.forEach { runCatching { it.remove() } }
        registrations.clear()
    }

    private fun clearDirectoryListeners() {
        directoryRefreshJob?.cancel()
        directoryRefreshJob = null
        directoryPresenceTickJob?.cancel()
        directoryPresenceTickJob = null
        directoryTypingExpiryJob?.cancel()
        directoryTypingExpiryJob = null
        directoryRegistrations.forEach { runCatching { it.remove() } }
        directoryRegistrations.clear()
    }

    override fun onCleared() {
        super.onCleared()
        stopTyping()
        PresenceManager.setChatContext(inChatNow = false, familyId = "")
        clearListeners()
        clearDirectoryListeners()
    }
}
