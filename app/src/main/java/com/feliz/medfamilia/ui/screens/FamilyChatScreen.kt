package com.feliz.medfamilia.ui.screens

import android.os.Build
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatManualOverrideMode
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatThreadSummary
import com.feliz.medfamilia.data.model.GlobalChatMessageHit
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.FamilyAvatar
import com.feliz.medfamilia.ui.components.FamilyMemberProfileDialog
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.chat.ChatAdminSettingsDialog
import com.feliz.medfamilia.ui.components.chat.ChatComposerBar
import com.feliz.medfamilia.ui.components.chat.ChatExportModalDialog
import com.feliz.medfamilia.ui.components.chat.ChatMediaGalleryDialog
import com.feliz.medfamilia.ui.components.chat.ChatMediaPreview
import com.feliz.medfamilia.ui.components.chat.ChatMessageBubble
import com.feliz.medfamilia.ui.components.chat.ChatPhotoDialog
import com.feliz.medfamilia.ui.components.chat.ChatScheduleSettingsDialog
import com.feliz.medfamilia.ui.components.chat.ChatSearchDialog
import com.feliz.medfamilia.ui.components.chat.ChatStatusBadge
import com.feliz.medfamilia.ui.components.chat.ChatTypingBubble
import com.feliz.medfamilia.ui.components.chat.ChatVideoPlaybackCoordinator
import com.feliz.medfamilia.ui.components.chat.ChatWallpaperCanvasLayer
import com.feliz.medfamilia.ui.components.chat.AddToPackDialog
import com.feliz.medfamilia.ui.components.chat.ChatWallpaperPickerDialog
import com.feliz.medfamilia.ui.components.chat.ConnectedMembersDialog
import com.feliz.medfamilia.ui.components.chat.DirectoryTypingIndicatorText
import com.feliz.medfamilia.ui.components.chat.EditHistoryDialog
import com.feliz.medfamilia.ui.components.chat.EmojiPickerDialog
import com.feliz.medfamilia.ui.components.chat.FamilyDirectoryPresenceBadge
import com.feliz.medfamilia.ui.components.chat.FamilyHeaderPresencePill
import com.feliz.medfamilia.ui.components.chat.ForwardMessageDialog
import com.feliz.medfamilia.ui.components.chat.ForwardMessagesDialog
import com.feliz.medfamilia.ui.components.chat.FullMediaViewerDialog
import com.feliz.medfamilia.ui.components.chat.GroupInfoEditDialog
import com.feliz.medfamilia.ui.components.chat.GroupPhotoViewerDialog
import com.feliz.medfamilia.ui.components.chat.GroupParticipantsManageDialog
import com.feliz.medfamilia.ui.components.chat.OnlineVideoPlayerDialog
import com.feliz.medfamilia.ui.components.chat.StarredMessagesDialog
import com.feliz.medfamilia.ui.components.chat.MediaPickerDialog
import com.feliz.medfamilia.ui.components.chat.MentionsListDialog
import com.feliz.medfamilia.ui.components.chat.MessageReactionsDialog
import com.feliz.medfamilia.ui.components.chat.MessageReadersDialog
import com.feliz.medfamilia.ui.components.chat.MuteChatDialog
import com.feliz.medfamilia.ui.components.chat.PinMessageOptionsDialog
import com.feliz.medfamilia.ui.components.chat.PinnedMessagesDialog
import com.feliz.medfamilia.ui.components.chat.PollCreatorDialog
import com.feliz.medfamilia.ui.components.chat.ScheduledMessagesDialog
import com.feliz.medfamilia.ui.components.chat.TempDurationDialog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.ui.viewmodel.FamilyChatViewModel
import com.feliz.medfamilia.ui.viewmodel.FamilyChatViewModelFactory
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatBannerType
import com.feliz.medfamilia.util.ChatBannerVisibilityTracker
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatScheduleEvaluator
import com.feliz.medfamilia.util.ChatWallpaperCatalog
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.PresenceEvaluator
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyChatScreen(
    initialFamilyId: String = "",
    initialMessageId: String = "",
    onOpenDrawer: () -> Unit,
    onOpenFamilyModule: () -> Unit = {},
    onOpenChatNotes: (String) -> Unit = {},
    onConversationModeChanged: (Boolean) -> Unit = {},
    viewModel: FamilyChatViewModel = viewModel(factory = FamilyChatViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(initialFamilyId, initialMessageId) {
        viewModel.initialize(initialFamilyId, initialMessageId)
    }

    LaunchedEffect(uiState.showFamilyDirectory) {
        onConversationModeChanged(!uiState.showFamilyDirectory)
    }

    var composerText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var individualTtlSeconds by remember { mutableLongStateOf(0L) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var isGridView by remember { mutableStateOf(false) }
    var selectedDirectoryFamilyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDirectoryOverflow by remember { mutableStateOf(false) }
    var pendingBatchClearSummaries by remember { mutableStateOf<List<FamilyChatThreadSummary>>(emptyList()) }
    val directorySelectionMode = uiState.showFamilyDirectory && selectedDirectoryFamilyIds.isNotEmpty()
    var selectedMessageIds by remember(uiState.activeFamily?.familyId) { mutableStateOf<Set<String>>(emptySet()) }
    var batchDeleteForMeTargets by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var batchDeleteForAllTargets by remember { mutableStateOf<List<ChatMessage>?>(null) }
    val selectionMode = selectedMessageIds.isNotEmpty()
    val clipboard = LocalClipboardManager.current

    fun resetComposerState() {
        composerText = ""
        replyTarget = null
        editTarget = null
        individualTtlSeconds = 0L
        selectedMessageIds = emptySet()
    }

    BackHandler(enabled = directorySelectionMode) {
        selectedDirectoryFamilyIds = emptySet()
    }

    BackHandler(enabled = !uiState.showFamilyDirectory) {
        if (selectedMessageIds.isNotEmpty()) {
            selectedMessageIds = emptySet()
        } else {
            resetComposerState()
            viewModel.backToDirectory()
        }
    }

    // Menus & Dialogs state
    var showOverflowMenu by remember { mutableStateOf(false) }
    var overflowMenuCategory by remember { mutableStateOf<ChatOverflowCategory?>(null) }

    BackHandler(enabled = showOverflowMenu && overflowMenuCategory != null) {
        overflowMenuCategory = null
    }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var reactionPickerTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var showMediaPicker by remember { mutableStateOf(false) }
    var showChatPhotoDialog by remember { mutableStateOf(false) }
    var showGroupPhotoViewer by remember { mutableStateOf(false) }
    var showTempDurationDialog by remember { mutableStateOf(false) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var directoryMuteTarget by remember { mutableStateOf<FamilyChatThreadSummary?>(null) }
    var clearChatTarget by remember { mutableStateOf<Family?>(null) }
    var showAdminSettingsDialog by remember { mutableStateOf(false) }
    var showScheduleSettingsDialog by remember { mutableStateOf(false) }
    var showConnectedMembersDialog by remember { mutableStateOf(false) }
    var showPinnedDialog by remember { mutableStateOf(false) }
    var showStarredDialog by remember { mutableStateOf(false) }
    var showMediaGalleryDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showPollCreator by remember { mutableStateOf(false) }
    var showSchedulerDialog by remember { mutableStateOf(false) }
    var showMentionsDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showGroupInfoDialog by remember { mutableStateOf(false) }
    var groupInfoStartInEdit by remember { mutableStateOf(false) }
    var showManageParticipantsDialog by remember { mutableStateOf(false) }
    var showExportChatDialog by remember { mutableStateOf(false) }
    var deleteForMeTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var deleteTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var pinConfigureTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var expandPinnedBanner by remember { mutableStateOf(false) }
    var editHistoryTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var readersTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var reactionsTargetMessageId by remember { mutableStateOf<String?>(null) }
    var fullMediaTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var forwardTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardTargets by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var bubbleAddToPackItem by remember { mutableStateOf<com.feliz.medfamilia.data.model.ChatMediaItem?>(null) }
    var videoPlayerTarget by remember { mutableStateOf<Pair<OnlineVideoPreview, Long>?>(null) }

    LaunchedEffect(uiState.activeFamily?.familyId) {
        ChatVideoPlaybackCoordinator.stopAll()
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopTyping()
            ChatVideoPlaybackCoordinator.stopAll()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.stopTyping()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val onDownloadImageMessage: (ChatMessage) -> Unit = { imgMsg ->
        scope.launch {
            val res = ChatMediaService.downloadAttachmentToDownloads(
                context = context,
                rawUrl = imgMsg.mediaUrl,
                title = imgMsg.mediaTitle.ifBlank { "imagen_medfamily_${imgMsg.messageId.take(6)}" },
                type = runCatching { ChatMessageType.valueOf(imgMsg.type) }.getOrDefault(ChatMessageType.IMAGE)
            )
            res.onSuccess {
                Toast.makeText(context, context.getString(R.string.chat_toast_img_saved), Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: context.getString(R.string.chat_toast_img_download_err), Toast.LENGTH_LONG).show()
            }
        }
    }

    val timeline = remember(uiState.visibleMessages, context) {
        ChatPolicies.buildTimelineWithSeparators(context, uiState.visibleMessages)
    }

    // Track scroll position vs bottom for "Go to latest" button without jumping while reading old history
    val currentTimelineSize by rememberUpdatedState(timeline.size)
    val isAtBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val lastItem = layout.visibleItemsInfo.lastOrNull()
            ChatPolicies.isChatScrollAtBottom(
                totalItems = currentTimelineSize,
                lastVisibleIndex = lastItem?.index,
                lastItemEndOffset = lastItem?.let { it.offset + it.size },
                viewportEndOffset = layout.viewportEndOffset,
                canScrollForward = listState.canScrollForward
            )
        }
    }

    val activeFamId = uiState.activeFamily?.familyId.orEmpty()
    var initialScrolledFamilyId by remember { mutableStateOf("") }
    var lastSeenNewestCreatedAt by remember(activeFamId) { mutableLongStateOf(0L) }
    val newestVisibleCreatedAt = remember(uiState.visibleMessages) {
        uiState.visibleMessages.maxOfOrNull { it.createdAt } ?: 0L
    }

    // Persistir y restaurar la posición exacta de lectura (mensaje + offset) por conversación y usuario
    fun saveCurrentScrollAnchor(targetFamilyId: String) {
        if (targetFamilyId.isBlank() || uiState.currentUid.isBlank() || timeline.isEmpty()) return
        val firstIdx = listState.firstVisibleItemIndex.coerceIn(0, timeline.lastIndex)
        val anchorMsgId = timeline.drop(firstIdx).firstOrNull { it.message != null }?.message?.messageId.orEmpty()
        val atBottomNow = isAtBottom
        val seenTs = if (atBottomNow) maxOf(lastSeenNewestCreatedAt, newestVisibleCreatedAt) else lastSeenNewestCreatedAt
        saveChatScrollAnchor(
            context = context,
            uid = uiState.currentUid,
            familyId = targetFamilyId,
            anchor = ChatScrollAnchor(
                messageId = anchorMsgId,
                offset = if (atBottomNow) 0 else listState.firstVisibleItemScrollOffset,
                wasAtBottom = atBottomNow,
                lastSeenCreatedAt = seenTs
            )
        )
    }

    LaunchedEffect(activeFamId, timeline.size, newestVisibleCreatedAt) {
        if (timeline.isEmpty() || activeFamId.isBlank()) return@LaunchedEffect
        if (uiState.pendingScrollMessageId != null) return@LaunchedEffect

        if (initialScrolledFamilyId != activeFamId) {
            val saved = loadChatScrollAnchor(context, uiState.currentUid, activeFamId)
            when {
                saved == null || saved.wasAtBottom -> {
                    listState.scrollToItem(timeline.lastIndex)
                    lastSeenNewestCreatedAt = newestVisibleCreatedAt
                    viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
                }
                else -> {
                    val exactIdx = if (saved.messageId.isNotBlank()) {
                        timeline.indexOfFirst { it.message?.messageId == saved.messageId }
                    } else -1
                    val targetIdx = if (exactIdx >= 0) {
                        exactIdx
                    } else if (saved.lastSeenCreatedAt > 0L) {
                        timeline.indices
                            .filter { timeline[it].message != null }
                            .minByOrNull { kotlin.math.abs((timeline[it].message?.createdAt ?: 0L) - saved.lastSeenCreatedAt) }
                            ?: timeline.lastIndex
                    } else {
                        timeline.lastIndex
                    }
                    val targetOffset = if (exactIdx >= 0) saved.offset.coerceAtLeast(0) else 0
                    listState.scrollToItem(targetIdx, targetOffset)
                    lastSeenNewestCreatedAt = if (saved.lastSeenCreatedAt > 0L) saved.lastSeenCreatedAt else newestVisibleCreatedAt
                }
            }
            initialScrolledFamilyId = activeFamId
        } else if (isAtBottom && newestVisibleCreatedAt > lastSeenNewestCreatedAt) {
            listState.animateScrollToItem(timeline.lastIndex)
            lastSeenNewestCreatedAt = newestVisibleCreatedAt
            viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
        }
    }

    // Al enviar un mensaje propio estando arriba, bajar automáticamente al final
    LaunchedEffect(uiState.scrollToBottomTrigger) {
        if (uiState.scrollToBottomTrigger <= 0L || timeline.isEmpty() || activeFamId.isBlank()) return@LaunchedEffect
        initialScrolledFamilyId = activeFamId
        listState.animateScrollToItem(timeline.lastIndex)
        lastSeenNewestCreatedAt = maxOf(lastSeenNewestCreatedAt, newestVisibleCreatedAt)
        viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
    }

    LaunchedEffect(activeFamId, uiState.currentUid, initialScrolledFamilyId) {
        if (activeFamId.isBlank() || initialScrolledFamilyId != activeFamId) return@LaunchedEffect
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
        }.collect {
            saveCurrentScrollAnchor(activeFamId)
        }
    }

    DisposableEffect(activeFamId, uiState.currentUid) {
        onDispose {
            if (initialScrolledFamilyId == activeFamId) {
                saveCurrentScrollAnchor(activeFamId)
            }
        }
    }

    LaunchedEffect(isAtBottom, newestVisibleCreatedAt, initialScrolledFamilyId, activeFamId) {
        if (activeFamId.isBlank() || initialScrolledFamilyId != activeFamId) return@LaunchedEffect
        if (isAtBottom) {
            if (newestVisibleCreatedAt > lastSeenNewestCreatedAt) {
                lastSeenNewestCreatedAt = newestVisibleCreatedAt
            }
            viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
        }
    }

    // Jump cleanly to any referenced/pinned/searched/mentioned message
    LaunchedEffect(uiState.pendingScrollMessageId, timeline.size) {
        val jumpId = uiState.pendingScrollMessageId ?: return@LaunchedEffect
        val idx = timeline.indexOfFirst { it.message?.messageId == jumpId }
        if (idx >= 0) {
            initialScrolledFamilyId = activeFamId
            val jumpedTs = timeline[idx].message?.createdAt ?: 0L
            if (idx >= timeline.lastIndex) {
                lastSeenNewestCreatedAt = maxOf(lastSeenNewestCreatedAt, newestVisibleCreatedAt)
                viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
            } else if (jumpedTs > lastSeenNewestCreatedAt) {
                lastSeenNewestCreatedAt = jumpedTs
            }
            listState.animateScrollToItem(idx)
            highlightedMessageId = jumpId
            viewModel.consumeJumpToMessage()
            delay(2200L)
            highlightedMessageId = null
        }
    }

    LaunchedEffect(uiState.openSearchOnEnter, activeFamId) {
        if (uiState.openSearchOnEnter && activeFamId.isNotBlank() && !uiState.showFamilyDirectory) {
            showSearchDialog = true
            viewModel.consumeOpenSearchOnEnter()
        }
    }

    // Load older messages when reaching top of chat
    val firstVisibleIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(firstVisibleIndex, uiState.visibleMessages.size) {
        if (uiState.visibleMessages.isNotEmpty() && firstVisibleIndex == 0 && !uiState.isLoadingOlder && uiState.hasMoreOlder) {
            viewModel.loadOlderMessages()
        }
    }

    // Mark @ / @all mentions as viewed ONLY when the specific mention messages become visible on screen
    val visibleItemIndices by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.map { it.index } }
    }
    LaunchedEffect(visibleItemIndices, timeline, uiState.currentUid, activeFamId) {
        if (activeFamId.isBlank() || uiState.currentUid.isBlank() || timeline.isEmpty()) return@LaunchedEffect
        val visibleUnreadMentions = visibleItemIndices.mapNotNull { idx ->
            timeline.getOrNull(idx)?.message
        }.filter { msg ->
            ChatPolicies.isMentionUnreadForUser(msg, uiState.currentUid)
        }
        if (visibleUnreadMentions.isNotEmpty()) {
            delay(350L)
            viewModel.acknowledgeMentionsViewed(visibleUnreadMentions)
        }
    }

    // Dialogs
    if (showEmojiPicker) {
        EmojiPickerDialog(
            title = stringResource(R.string.chat_emoji_title_ios),
            onSelectEmoji = { emoji ->
            composerText += emoji
            viewModel.onComposerTextChanged(composerText, isEditing = editTarget != null)
        },
            onDismiss = { showEmojiPicker = false }
        )
    }

    reactionPickerTarget?.let { target ->
        EmojiPickerDialog(
            title = stringResource(R.string.chat_emoji_title_react),
            onSelectEmoji = { emoji ->
                viewModel.toggleReaction(target.messageId, emoji)
                reactionPickerTarget = null
            },
            onDismiss = { reactionPickerTarget = null }
        )
    }

    if (showMediaPicker) {
        MediaPickerDialog(
            mediaPrefs = uiState.mediaPrefs,
            chatMessages = uiState.visibleMessages,
            onToggleFavorite = { item -> viewModel.toggleFavoriteMedia(item) },
            onCreatePack = { category, name, initialItem, onResult ->
                viewModel.createMediaPack(category, name, initialItem, onResult)
            },
            onRenamePack = { packId, newName, onResult ->
                viewModel.renameMediaPack(packId, newName, onResult)
            },
            onDeletePack = { packId ->
                viewModel.deleteMediaPack(packId)
            },
            onSetItemPacks = { item, selectedPackIds, onResult ->
                viewModel.updateItemPackMemberships(item, selectedPackIds, onResult)
            },
            onAddItemToPack = { packId, item, onResult ->
                viewModel.addItemToMediaPack(packId, item, onResult)
            },
            onRemoveItemFromPack = { packId, itemUrl ->
                viewModel.removeItemFromMediaPack(packId, itemUrl)
            },
            onJumpToMessage = { id ->
                showMediaPicker = false
                viewModel.requestJumpToMessage(id)
            },
            onSendMedia = { type, url, thumb, title, caption ->
                viewModel.sendMessage(
                    type = type,
                    text = caption,
                    mediaUrl = url,
                    mediaThumbnailUrl = thumb,
                    mediaTitle = title,
                    replyTo = replyTarget,
                    individualTtlSeconds = individualTtlSeconds,
                    onSuccess = { replyTarget = null }
                )
            },
            onDismiss = { showMediaPicker = false }
        )
    }

    if (showGroupPhotoViewer && uiState.activeFamily != null) {
        GroupPhotoViewerDialog(
            photoUrl = uiState.chatConfig.photoUrl,
            groupName = uiState.activeFamily?.name?.ifBlank { uiState.chatConfig.familyName }.orEmpty(),
            canEditPhoto = uiState.canChangeGroupPhoto,
            onEditPhoto = { showChatPhotoDialog = true },
            onDismiss = { showGroupPhotoViewer = false }
        )
    }

    if (showChatPhotoDialog) {
        ChatPhotoDialog(
            currentPhotoUrl = uiState.chatConfig.photoUrl,
            onUpdatePhoto = { newUrl ->
                viewModel.updateAdminConfig(
                    mapOf("photoUrl" to newUrl),
                    if (newUrl.isBlank()) "Restableció la fotografía del chat" else "Actualizó fotografía del chat"
                )
            },
            onSavePhoto = { newUrl, onResult ->
                viewModel.updateAdminConfig(
                    mapOf("photoUrl" to newUrl),
                    if (newUrl.isBlank()) "Restableció la fotografía del chat" else "Actualizó fotografía del chat",
                    onResult = onResult
                )
            },
            onDismiss = { showChatPhotoDialog = false }
        )
    }

    if (showTempDurationDialog) {
        TempDurationDialog(
            currentTtlSeconds = individualTtlSeconds,
            onSelect = { individualTtlSeconds = it },
            onDismiss = { showTempDurationDialog = false }
        )
    }

    clearChatTarget?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.chat_clear_title),
            message = stringResource(R.string.chat_clear_msg),
            itemDescription = target.name.ifBlank { stringResource(R.string.chat_family_fallback) },
            confirmLabel = stringResource(R.string.chat_clear_confirm),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                clearChatTarget = null
                resetComposerState()
                viewModel.clearChatForFamily(target.familyId)
            },
            onDismiss = { clearChatTarget = null }
        )
    }

    if (showMuteDialog) {
        MuteChatDialog(
            currentPrefs = uiState.userPrefs,
            onMuteSelected = { ms, indef -> viewModel.muteChat(ms, indef) },
            onDismiss = { showMuteDialog = false }
        )
    }

    directoryMuteTarget?.let { targetSummary ->
        MuteChatDialog(
            currentPrefs = targetSummary.userPrefs,
            onMuteSelected = { ms, indef ->
                viewModel.muteChatForFamily(targetSummary.family.familyId, ms, indef)
                directoryMuteTarget = null
            },
            onDismiss = { directoryMuteTarget = null }
        )
    }

    if (showAdminSettingsDialog) {
        ChatAdminSettingsDialog(
            isAdmin = uiState.isAdmin,
            config = uiState.chatConfig,
            userPrefs = uiState.userPrefs,
            canEditGroupInfo = uiState.canEditGroupInfo,
            canManageParticipants = uiState.canManageParticipants,
            canChangeGroupPhoto = uiState.canChangeGroupPhoto,
            myPresenceVisibility = uiState.myPresenceVisibility,
            myAwayMinutes = uiState.myAwayMinutes,
            onUpdatePresencePrivacy = { vis, away -> viewModel.updateMyPresencePrivacy(vis, away) },
            onToggleReadReceipts = { viewModel.setReadReceiptsEnabled(it) },
            onUpdateAdminConfig = { map, audit -> viewModel.updateAdminConfig(map, audit) },
            onOpenScheduleSettings = { showScheduleSettingsDialog = true },
            onUpdateSchedulePrefs = { o, c, s, eo, ec ->
                viewModel.updateScheduleNotificationPrefs(o, c, s, eo, ec)
            },
            onSaveDraft = { original, updated, onResult ->
                viewModel.saveChatSettingsDraft(original, updated, onResult)
            },
            onOpenPhotoPicker = { showChatPhotoDialog = true },
            onOpenEditGroupInfo = {
                groupInfoStartInEdit = true
                showGroupInfoDialog = true
            },
            onOpenManageParticipants = { showManageParticipantsDialog = true },
            onDismiss = { showAdminSettingsDialog = false }
        )
    }

    if (showGroupInfoDialog && uiState.activeFamily != null) {
        GroupInfoEditDialog(
            family = uiState.activeFamily!!,
            chatConfig = uiState.chatConfig,
            startInEditMode = groupInfoStartInEdit,
            canEditName = uiState.canEditFamilyName,
            canEditInfo = uiState.canEditGroupInfo,
            canChangePhoto = uiState.canChangeGroupPhoto,
            membersCount = uiState.members.size,
            members = uiState.members,
            memberProfiles = uiState.memberProfiles,
            presenceByUid = uiState.presenceByUid,
            onInspectMember = { uid ->
                showGroupInfoDialog = false
                viewModel.inspectMemberProfile(uid)
            },
            onOpenPhotoViewer = { showGroupPhotoViewer = true },
            onSave = { name, desc -> viewModel.updateGroupInfo(name, desc) },
            onSaveFull = { name, desc, photoUrl, onResult ->
                viewModel.updateGroupInfo(name, desc, photoUrl, onResult)
            },
            onDismiss = { showGroupInfoDialog = false }
        )
    }

    if (showManageParticipantsDialog && uiState.activeFamily != null) {
        GroupParticipantsManageDialog(
            family = uiState.activeFamily!!,
            members = uiState.members,
            memberProfiles = uiState.memberProfiles,
            currentUid = uiState.currentUid,
            latestInvite = uiState.latestGeneratedInvite,
            onGenerateInvite = { viewModel.generateInviteFromChat() },
            onRemoveParticipant = { viewModel.removeParticipantFromChat(it) },
            onInspectMember = { uid ->
                showManageParticipantsDialog = false
                viewModel.inspectMemberProfile(uid)
            },
            onDismiss = { showManageParticipantsDialog = false }
        )
    }

    val exportTargetFamily = uiState.directoryExportFamily
        ?: if (showExportChatDialog) uiState.activeFamily else null
    if (exportTargetFamily != null) {
        val isDirExport = uiState.directoryExportFamily != null
        val displayFamName = if (isDirExport) {
            exportTargetFamily.name.ifBlank {
                uiState.directorySummaries.firstOrNull { it.family.familyId == exportTargetFamily.familyId }
                    ?.config?.familyName.orEmpty()
            }
        } else {
            exportTargetFamily.name.ifBlank { uiState.chatConfig.familyName }
        }
        ChatExportModalDialog(
            familyName = displayFamName,
            isExporting = uiState.isExportingChat,
            progressFraction = uiState.exportProgressFraction,
            statusMessage = uiState.exportStatusMessage,
            exportResult = uiState.lastExportResult,
            onStartExport = { format ->
                viewModel.exportConversationForFamily(exportTargetFamily.familyId, format)
            },
            onDismiss = {
                viewModel.dismissExportResult()
                showExportChatDialog = false
            }
        )
    }

    if (showConnectedMembersDialog && uiState.activeFamily != null) {
        ConnectedMembersDialog(
            familyName = uiState.activeFamily!!.name,
            summary = uiState.presenceSummary,
            onInspectMember = { uid ->
                showConnectedMembersDialog = false
                viewModel.inspectMemberProfile(uid)
            },
            onDismiss = { showConnectedMembersDialog = false }
        )
    }

    if (showScheduleSettingsDialog) {
        ChatScheduleSettingsDialog(
            isAdmin = uiState.isAdmin,
            config = uiState.chatConfig,
            evaluation = uiState.scheduleEvaluation,
            onSaveSchedule = { enabled, paused, tz, policy, days ->
                viewModel.saveChatScheduleConfig(enabled, paused, tz, policy, days)
            },
            onSaveScheduleWithResult = { enabled, paused, tz, policy, days, onResult ->
                viewModel.saveChatScheduleConfig(enabled, paused, tz, policy, days, onResult)
            },
            onApplyManualAction = { action, untilMs, reason ->
                viewModel.applyManualScheduleAction(action, untilMs, reason)
            },
            onDismiss = { showScheduleSettingsDialog = false }
        )
    }

    if (showPinnedDialog) {
        val dummyMsg = uiState.pinnedMessages.firstOrNull()
            ?: ChatMessage(familyId = uiState.activeFamily?.familyId.orEmpty())
        val canUnpin = uiState.activeFamily?.let { fam ->
            ChatPolicies.canUnpinMessage(fam, uiState.currentMember, uiState.chatConfig, dummyMsg, uiState.currentUid)
        } == true
        val canEditDuration = uiState.activeFamily?.let { fam ->
            ChatPolicies.canPinMessage(fam, uiState.currentMember, uiState.chatConfig, dummyMsg, uiState.currentUid)
        } == true
        PinnedMessagesDialog(
            pinnedMessages = uiState.pinnedMessages,
            canManagePins = canUnpin,
            canEditPinDuration = canEditDuration,
            memberProfiles = uiState.memberProfiles,
            members = uiState.members,
            onJumpTo = { id -> viewModel.requestJumpToMessage(id) },
            onEditPinDuration = { msg -> showPinnedDialog = false; pinConfigureTarget = msg },
            onUnpin = { msg -> viewModel.unpinMessage(msg) },
            onDismiss = { showPinnedDialog = false }
        )
    }

    if (showStarredDialog) {
        val dummyMsg = uiState.starredMessages.firstOrNull()
            ?: ChatMessage(familyId = uiState.activeFamily?.familyId.orEmpty())
        val canManageStarred = uiState.activeFamily?.let { fam ->
            ChatPolicies.canManageStarredMessages(fam, uiState.currentMember, uiState.chatConfig, dummyMsg, uiState.currentUid)
        } == true
        StarredMessagesDialog(
            starredMessages = uiState.starredMessages,
            memberProfiles = uiState.memberProfiles,
            canManageStarred = canManageStarred,
            allowMemberManageStarred = uiState.chatConfig.allowMemberManageStarred,
            onJumpTo = { id -> viewModel.requestJumpToMessage(id) },
            onRemoveStar = { msg -> viewModel.toggleStar(msg) },
            onDismiss = { showStarredDialog = false }
        )
    }

    if (showMediaGalleryDialog && uiState.activeFamily != null) {
        ChatMediaGalleryDialog(
            familyName = uiState.activeFamily!!.name,
            isLoading = uiState.isLoadingMediaGallery,
            categorized = uiState.mediaGallery,
            onJumpToMessage = { id -> viewModel.requestJumpToMessage(id) },
            onOpenVideo = { vp -> videoPlayerTarget = vp to 0L },
            onOpenFullMedia = { entry ->
                val resolvedMsg = uiState.visibleMessages.firstOrNull { it.messageId == entry.messageId }
                    ?: uiState.starredMessages.firstOrNull { it.messageId == entry.messageId }
                    ?: uiState.pinnedMessages.firstOrNull { it.messageId == entry.messageId }
                    ?: ChatMessage(
                        messageId = entry.messageId,
                        familyId = uiState.activeFamily?.familyId.orEmpty(),
                        type = ChatMessageType.IMAGE.name,
                        mediaUrl = entry.url,
                        mediaTitle = entry.title
                    )
                fullMediaTarget = resolvedMsg
            },
            onDismiss = { showMediaGalleryDialog = false }
        )
    }

    pinConfigureTarget?.let { targetPinMsg ->
        PinMessageOptionsDialog(
            message = targetPinMsg,
            onDismiss = { pinConfigureTarget = null },
            onConfirmPin = { mode, durationSec ->
                viewModel.pinMessage(targetPinMsg, mode, durationSec)
                pinConfigureTarget = null
            }
        )
    }

    if (showSearchDialog) {
        ChatSearchDialog(
            members = uiState.members,
            memberProfiles = uiState.memberProfiles,
            results = uiState.searchResults,
            isSearching = uiState.isSearching,
            onSearch = { q, author, pinned, mentions, from, to ->
                viewModel.runSearch(q, author, pinned, mentions, from, to)
            },
            onJumpTo = { id -> viewModel.requestJumpToMessage(id) },
            onDismiss = { showSearchDialog = false }
        )
    }

    if (showPollCreator) {
        PollCreatorDialog(
            onCreatePoll = { poll ->
                viewModel.sendMessage(
                    type = ChatMessageType.POLL,
                    text = poll.question,
                    replyTo = replyTarget,
                    individualTtlSeconds = individualTtlSeconds,
                    poll = poll,
                    onSuccess = { replyTarget = null }
                )
            },
            onDismiss = { showPollCreator = false }
        )
    }

    if (showSchedulerDialog) {
        ScheduledMessagesDialog(
            families = uiState.authorizedFamilies,
            activeFamily = uiState.activeFamily,
            scheduledMessages = uiState.scheduledMessages,
            onSaveScheduled = { viewModel.scheduleMessage(it) },
            onCancelScheduled = { viewModel.cancelScheduledMessage(it) },
            onDismiss = { showSchedulerDialog = false }
        )
    }

    if (showMentionsDialog) {
        MentionsListDialog(
            mentions = uiState.unreadMentionMessagesForMe.ifEmpty { uiState.mentionMessagesForMe },
            onJumpTo = { id -> viewModel.requestJumpToMessage(id) },
            onDismiss = { showMentionsDialog = false }
        )
    }

    deleteForMeTarget?.let { msg ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.chat_del_me_title),
            itemDescription = msg.text.ifBlank { ChatPolicies.formatTypePreview(context, msg.type, msg.mediaTitle).ifBlank { msg.type } },
            message = stringResource(R.string.chat_del_me_msg),
            consequences = stringResource(R.string.chat_del_me_consequences),
            confirmLabel = stringResource(R.string.chat_del_me_confirm),
            helpTopic = HelpTopic.CHAT_DELETE_ACTION,
            onConfirm = {
                viewModel.deleteForMe(msg)
                deleteForMeTarget = null
            },
            onDismiss = { deleteForMeTarget = null }
        )
    }

    deleteTarget?.let { msg ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.chat_del_all_title),
            itemDescription = msg.text.ifBlank { msg.type },
            message = stringResource(R.string.chat_del_all_msg),
            consequences = stringResource(R.string.chat_del_all_consequences),
            confirmLabel = stringResource(R.string.chat_del_all_confirm_upper),
            helpTopic = HelpTopic.CHAT_DELETE_ACTION,
            onConfirm = {
                viewModel.deleteForEveryone(msg.messageId)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    editHistoryTarget?.let { msg ->
        EditHistoryDialog(message = msg, onDismiss = { editHistoryTarget = null })
    }

    readersTarget?.let { msg ->
        val canSee = uiState.userPrefs.readReceiptsEnabled ||
            (uiState.isAdmin && uiState.chatConfig.allowAdminReadInspection)
        MessageReadersDialog(
            message = msg,
            memberProfiles = uiState.memberProfiles,
            members = uiState.members,
            canSeeReaders = canSee,
            onDismiss = { readersTarget = null }
        )
    }

    reactionsTargetMessageId?.let { targetMsgId ->
        val liveMsg = uiState.visibleMessages.firstOrNull { it.messageId == targetMsgId }
            ?: uiState.pinnedMessages.firstOrNull { it.messageId == targetMsgId }
            ?: uiState.starredMessages.firstOrNull { it.messageId == targetMsgId }
        if (liveMsg == null || liveMsg.deletedForAll || liveMsg.reactions.values.all { it.isEmpty() }) {
            LaunchedEffect(targetMsgId) {
                reactionsTargetMessageId = null
            }
        } else {
            MessageReactionsDialog(
                message = liveMsg,
                currentUid = uiState.currentUid,
                members = uiState.members,
                memberProfiles = uiState.memberProfiles,
                onRemoveMyReaction = { onResult ->
                    viewModel.removeMyReaction(targetMsgId, onResult)
                },
                onDismiss = { reactionsTargetMessageId = null }
            )
        }
    }

    batchDeleteForMeTargets?.let { list ->
        ConfirmDestructiveDialog(
            visible = true,
            title = pluralStringResource(R.plurals.chat_batch_del_me_title, list.size, list.size),
            itemDescription = pluralStringResource(R.plurals.chat_selected_msg_desc, list.size, list.size),
            message = stringResource(R.string.chat_batch_del_me_msg),
            consequences = stringResource(R.string.chat_batch_del_me_consequences),
            confirmLabel = stringResource(R.string.chat_del_me_confirm),
            helpTopic = HelpTopic.CHAT_DELETE_ACTION,
            onConfirm = {
                list.forEach { viewModel.deleteForMe(it) }
                batchDeleteForMeTargets = null
                selectedMessageIds = emptySet()
            },
            onDismiss = { batchDeleteForMeTargets = null }
        )
    }

    batchDeleteForAllTargets?.let { list ->
        ConfirmDestructiveDialog(
            visible = true,
            title = pluralStringResource(R.plurals.chat_batch_del_all_title, list.size, list.size),
            itemDescription = pluralStringResource(R.plurals.chat_selected_msg_desc, list.size, list.size),
            message = stringResource(R.string.chat_batch_del_all_msg),
            consequences = stringResource(R.string.chat_batch_del_all_consequences),
            confirmLabel = stringResource(R.string.chat_del_all_confirm_upper),
            helpTopic = HelpTopic.CHAT_DELETE_ACTION,
            onConfirm = {
                list.forEach { viewModel.deleteForEveryone(it.messageId) }
                batchDeleteForAllTargets = null
                selectedMessageIds = emptySet()
            },
            onDismiss = { batchDeleteForAllTargets = null }
        )
    }

    fullMediaTarget?.let { msg ->
        val activeFam = uiState.activeFamily
        val mediaItems = remember(uiState.visibleMessages, msg.messageId) {
            uiState.visibleMessages.filter {
                !it.deletedForAll && it.mediaUrl.isNotBlank() &&
                    it.type in setOf(
                        ChatMessageType.IMAGE.name,
                        ChatMessageType.GIF.name,
                        ChatMessageType.STICKER.name,
                        ChatMessageType.VIDEO.name
                    )
            }
        }
        val liveTarget = mediaItems.firstOrNull { it.messageId == msg.messageId } ?: msg
        FullMediaViewerDialog(
            message = liveTarget,
            mediaMessages = mediaItems.ifEmpty { listOf(liveTarget) },
            mediaPrefs = uiState.mediaPrefs,
            canReply = { candidate ->
                activeFam != null && ChatPolicies.canReplyToMessage(activeFam, uiState.currentMember, uiState.chatConfig, candidate, uiState.currentUid)
            },
            canStar = { candidate ->
                activeFam != null && ChatPolicies.canManageStarredMessages(activeFam, uiState.currentMember, uiState.chatConfig, candidate, uiState.currentUid)
            },
            canForward = { candidate ->
                !candidate.deletedForAll && candidate.type != ChatMessageType.POLL.name && candidate.familyId.isNotBlank()
            },
            onReply = { target ->
                showMediaGalleryDialog = false
                replyTarget = target
                editTarget = null
            },
            onToggleStar = { target ->
                viewModel.toggleStar(target)
                fullMediaTarget = target.copy(starred = !target.starred)
            },
            onForward = { target ->
                showMediaGalleryDialog = false
                forwardTarget = target
            },
            onToggleFavoriteMedia = { mediaMsg ->
                val mKind = runCatching { ChatMessageType.valueOf(mediaMsg.type) }.getOrDefault(ChatMessageType.IMAGE)
                val wasFav = com.feliz.medfamilia.util.ChatMediaLibraryPolicy.isFavorite(uiState.mediaPrefs, mediaMsg.mediaUrl)
                val mediaItem = com.feliz.medfamilia.data.model.ChatMediaItem(
                    id = "chat_${mediaMsg.messageId}",
                    title = mediaMsg.mediaTitle.ifBlank { mediaMsg.text.take(40) },
                    url = mediaMsg.mediaUrl,
                    thumbnailUrl = mediaMsg.mediaThumbnailUrl.ifBlank { mediaMsg.mediaUrl },
                    kind = mKind,
                    source = "Chat familiar",
                    sourceMessageId = mediaMsg.messageId
                )
                viewModel.toggleFavoriteMedia(mediaItem)
                Toast.makeText(
                    context,
                    context.getString(if (wasFav) R.string.chat_toast_fav_removed else R.string.chat_toast_fav_added),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onOpenAddToPack = { mediaMsg ->
                val mKind = runCatching { ChatMessageType.valueOf(mediaMsg.type) }.getOrDefault(ChatMessageType.IMAGE)
                bubbleAddToPackItem = com.feliz.medfamilia.data.model.ChatMediaItem(
                    id = "chat_${mediaMsg.messageId}",
                    title = mediaMsg.mediaTitle.ifBlank { mediaMsg.text.take(40) },
                    url = mediaMsg.mediaUrl,
                    thumbnailUrl = mediaMsg.mediaThumbnailUrl.ifBlank { mediaMsg.mediaUrl },
                    kind = mKind,
                    source = "Chat familiar",
                    sourceMessageId = mediaMsg.messageId
                )
            },
            onDownloadMedia = onDownloadImageMessage,
            onDismiss = { fullMediaTarget = null }
        )
    }

    if (showWallpaperDialog && uiState.activeFamily != null) {
        ChatWallpaperPickerDialog(
            currentPrefs = uiState.userPrefs,
            onApplyWallpaper = { type, value, option ->
                viewModel.updateConversationWallpaper(type, value, option)
            },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    forwardTarget?.let { sourceMsg ->
        ForwardMessageDialog(
            sourceMessage = sourceMsg,
            summaries = uiState.directorySummaries,
            isForwarding = uiState.isForwarding,
            onConfirmForward = { targetIds ->
                viewModel.forwardMessageToFamilies(sourceMsg, targetIds) {
                    forwardTarget = null
                }
            },
            onDismiss = { forwardTarget = null }
        )
    }

    if (forwardTargets.isNotEmpty()) {
        ForwardMessagesDialog(
            sourceMessages = forwardTargets,
            summaries = uiState.directorySummaries,
            isForwarding = uiState.isForwarding,
            onConfirmForward = { targetIds ->
                viewModel.forwardMessagesToFamilies(forwardTargets, targetIds) {
                    forwardTargets = emptyList()
                }
            },
            onDismiss = { forwardTargets = emptyList() }
        )
    }

    bubbleAddToPackItem?.let { targetItem ->
        AddToPackDialog(
            item = targetItem,
            mediaPrefs = uiState.mediaPrefs,
            onCreatePackWithItem = { cat, newName, initial, onResult ->
                viewModel.createMediaPack(cat, newName, initial) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.chat_toast_added_to_pack, it.name), Toast.LENGTH_SHORT).show()
                    }
                    onResult(res)
                }
            },
            onSaveMemberships = { item, selectedIds, onResult ->
                viewModel.updateItemPackMemberships(item, selectedIds) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.chat_toast_packs_updated), Toast.LENGTH_SHORT).show()
                    }
                    onResult(res)
                }
            },
            onDismiss = { bubbleAddToPackItem = null }
        )
    }

    videoPlayerTarget?.let { (videoPreview, initialPosMs) ->
        OnlineVideoPlayerDialog(
            preview = videoPreview,
            initialPositionMs = initialPosMs,
            onJumpToMessage = videoPreview.sourceMessageId.takeIf { it.isNotBlank() }?.let { msgId ->
                {
                    videoPlayerTarget = null
                    showMediaGalleryDialog = false
                    showMediaPicker = false
                    viewModel.requestJumpToMessage(msgId)
                }
            },
            onDismiss = { videoPlayerTarget = null }
        )
    }

    if (showMembersDialog) {
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.chat_members_title, uiState.activeFamily?.name.orEmpty()), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.chat_members_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val profileNames = uiState.memberProfiles.mapValues { it.value.nombre }
                    uiState.members.forEach { m ->
                        key(m.uid) {
                            val prof = uiState.memberProfiles[m.uid]
                            val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = m.name,
                                knownUid = m.uid,
                                resolvedProfiles = profileNames
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showMembersDialog = false
                                        viewModel.inspectMemberProfile(m.uid)
                                    }
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    user = prof,
                                    fallbackUid = m.uid,
                                    fallbackName = name,
                                    size = 34.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    if (prof?.profilePublic == true && prof.username.isNotBlank()) {
                                        Text("@${prof.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(
                                    stringResource(if (m.role == "admin") R.string.chat_role_admin else R.string.chat_role_member),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMembersDialog = false }) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
        )
    }

    uiState.inspectedProfile?.let { prof ->
        FamilyMemberProfileDialog(
            profile = prof,
            onDismiss = { viewModel.dismissInspectedProfile() }
        )
    }

    if (pendingBatchClearSummaries.isNotEmpty()) {
        val famFallback = stringResource(R.string.chat_family_word)
        val batchNames = pendingBatchClearSummaries.joinToString(", ") { it.family.name.ifBlank { famFallback } }
        ConfirmDestructiveDialog(
            visible = true,
            title = pluralStringResource(R.plurals.chat_batch_clear_title, pendingBatchClearSummaries.size, pendingBatchClearSummaries.size),
            itemDescription = batchNames,
            message = stringResource(R.string.chat_batch_clear_msg),
            consequences = stringResource(R.string.chat_batch_clear_consequences),
            confirmLabel = stringResource(R.string.chat_clear_short_btn),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                SoundManager.playClick(context)
                pendingBatchClearSummaries.forEach { summary ->
                    viewModel.clearChatForFamily(summary.family.familyId)
                }
                pendingBatchClearSummaries = emptyList()
                selectedDirectoryFamilyIds = emptySet()
            },
            onDismiss = { pendingBatchClearSummaries = emptyList() }
        )
    }

    AppBackground {
        Scaffold(
            topBar = {
                if (directorySelectionMode) {
                    val selectedSummaries = remember(uiState.directorySummaries, selectedDirectoryFamilyIds) {
                        uiState.directorySummaries.filter { it.family.familyId in selectedDirectoryFamilyIds }
                    }
                    val anyUnmuted = selectedSummaries.any { !ChatPolicies.isMuted(it.userPrefs) }
                    val anyUnpinned = selectedSummaries.any { !it.userPrefs.pinned }
                    val anyUnread = selectedSummaries.any { ChatPolicies.isConversationUnread(it) }
                    val anyUnarchived = selectedSummaries.any { !it.userPrefs.archived }
                    val allAdminManual = selectedSummaries.isNotEmpty() && selectedSummaries.all {
                        it.isAdmin && !it.config.autoScheduleEnabled
                    }
                    val anyOpenManual = selectedSummaries.any { ChatScheduleEvaluator.evaluate(it.config).isOpen }

                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { selectedDirectoryFamilyIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_cancel_selection_cd))
                            }
                        },
                        title = {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.chat_selected_label),
                                count = selectedSummaries.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                fillTextWeight = true
                            )
                        },
                        actions = {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                selectedSummaries.forEach { s ->
                                    if (anyUnmuted) {
                                        viewModel.muteChatForFamily(s.family.familyId, 0L, true)
                                    } else {
                                        viewModel.muteChatForFamily(s.family.familyId, 0L, false)
                                    }
                                }
                                selectedDirectoryFamilyIds = emptySet()
                            }) {
                                Icon(
                                    imageVector = if (anyUnmuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsActive,
                                    contentDescription = stringResource(if (anyUnmuted) R.string.chat_mute_chats_cd else R.string.chat_unmute_chats_cd)
                                )
                            }
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                selectedSummaries.forEach { s ->
                                    viewModel.setConversationPinned(s.family.familyId, anyUnpinned)
                                }
                                selectedDirectoryFamilyIds = emptySet()
                            }) {
                                Icon(Icons.Default.PushPin, contentDescription = stringResource(if (anyUnpinned) R.string.chat_pin_chats_cd else R.string.chat_unpin_chats_cd))
                            }
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                selectedSummaries.forEach { s ->
                                    viewModel.setConversationReadState(s.family.familyId, anyUnread)
                                }
                                selectedDirectoryFamilyIds = emptySet()
                            }) {
                                Icon(
                                    imageVector = if (anyUnread) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                                    contentDescription = stringResource(if (anyUnread) R.string.chat_mark_read_cd else R.string.chat_mark_unread_cd)
                                )
                            }
                            Box {
                                IconButton(onClick = { showBatchDirectoryOverflow = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_more_actions_cd))
                                }
                                DropdownMenu(
                                    expanded = showBatchDirectoryOverflow,
                                    onDismissRequest = { showBatchDirectoryOverflow = false }
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(if (anyUnarchived) Icons.Default.Archive else Icons.Default.Unarchive, contentDescription = null)
                                        },
                                        text = { Text(stringResource(if (anyUnarchived) R.string.chat_archive_chats else R.string.chat_unarchive_chats)) },
                                        onClick = {
                                            showBatchDirectoryOverflow = false
                                            selectedSummaries.forEach { s ->
                                                viewModel.setConversationArchived(s.family.familyId, anyUnarchived)
                                            }
                                            selectedDirectoryFamilyIds = emptySet()
                                        }
                                    )
                                    if (allAdminManual) {
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(if (anyOpenManual) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null)
                                            },
                                            text = { Text(stringResource(if (anyOpenManual) R.string.chat_close_chats else R.string.chat_open_chats)) },
                                            onClick = {
                                                showBatchDirectoryOverflow = false
                                                selectedSummaries.forEach { s ->
                                                    viewModel.toggleManualOpenClosedForFamily(s.family.familyId, anyOpenManual)
                                                }
                                                selectedDirectoryFamilyIds = emptySet()
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        },
                                        text = { Text(stringResource(R.string.chat_clear_chats), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showBatchDirectoryOverflow = false
                                            pendingBatchClearSummaries = selectedSummaries
                                        }
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                } else if (uiState.showFamilyDirectory) {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.chat_menu_cd))
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = stringResource(R.string.chat_dir_title),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val count = uiState.authorizedFamilies.size
                                val countSubtitle = when {
                                    uiState.isDirectoryLoading && count == 0 -> stringResource(R.string.chat_dir_loading)
                                    count == 0 -> stringResource(R.string.chat_dir_empty_sub)
                                    else -> pluralStringResource(R.plurals.chat_dir_families_subtitle, count, count)
                                }
                                Text(
                                    text = countSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        actions = {
                            if (uiState.authorizedFamilies.isNotEmpty()) {
                                IconButton(onClick = {
                                    SoundManager.playClick(context)
                                    isGridView = !isGridView
                                }) {
                                    Icon(
                                        imageVector = if (isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                        contentDescription = stringResource(if (isGridView) R.string.chat_view_list_cd else R.string.chat_view_grid_cd)
                                    )
                                }
                            }
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                viewModel.refreshDirectory(reloadFamilies = true)
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.chat_refresh_cd))
                            }
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                onOpenFamilyModule()
                            }) {
                                Icon(Icons.Default.Group, contentDescription = stringResource(R.string.chat_manage_families_cd))
                            }
                            ContextualHelpIcon(topic = HelpTopic.CHAT_DIRECTORY)
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                    )
                } else if (selectionMode && uiState.activeFamily != null) {
                    val activeFam = uiState.activeFamily!!
                    val selectedMsgs = remember(uiState.visibleMessages, selectedMessageIds) {
                        uiState.visibleMessages.filter { it.messageId in selectedMessageIds }
                    }
                    val single = selectedMsgs.singleOrNull()
                    val canReplySingle = single != null && ChatPolicies.canReplyToMessage(
                        activeFam, uiState.currentMember, uiState.chatConfig, single, uiState.currentUid
                    )
                    val barNow = System.currentTimeMillis()
                    val forwardableSelected = selectedMsgs
                        .filter {
                            !it.deletedForAll &&
                                !ChatPolicies.isSystemEvent(it) &&
                                it.type != ChatMessageType.POLL.name
                        }
                        .sortedWith(
                            compareBy<ChatMessage> { ChatPolicies.effectiveMessageOriginMillis(it) }
                                .thenBy { it.messageId }
                        )
                    val canForwardAny = forwardableSelected.isNotEmpty()
                    val canCopyAny = selectedMsgs.any { !it.deletedForAll && it.text.isNotBlank() }
                    val canStarAny = selectedMsgs.any {
                        ChatPolicies.canManageStarredMessages(activeFam, uiState.currentMember, uiState.chatConfig, it, uiState.currentUid)
                    }
                    val canDeleteMeAny = selectedMsgs.any {
                        ChatPolicies.canDeleteForMe(activeFam, uiState.currentMember, uiState.currentUid)
                    }
                    val canDeleteAllSelected = selectedMsgs.isNotEmpty() && selectedMsgs.all {
                        ChatPolicies.canDeleteForEveryone(activeFam, uiState.currentMember, it, uiState.currentUid, barNow)
                    }
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = { selectedMessageIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_cancel_selection_cd))
                            }
                        },
                        title = {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.chat_selected_label),
                                count = selectedMsgs.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                fillTextWeight = true
                            )
                        },
                        actions = {
                            if (canReplySingle && single != null) {
                                IconButton(onClick = {
                                    replyTarget = single; editTarget = null; selectedMessageIds = emptySet()
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = stringResource(R.string.chat_reply_cd))
                                }
                            }
                            if (canCopyAny) {
                                IconButton(onClick = {
                                    val combined = selectedMsgs
                                        .filter { !it.deletedForAll && it.text.isNotBlank() }
                                        .joinToString("\n") { it.text }
                                    clipboard.setText(AnnotatedString(combined))
                                    Toast.makeText(context, context.getString(R.string.chat_toast_text_copied), Toast.LENGTH_SHORT).show()
                                    selectedMessageIds = emptySet()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.chat_copy_text_cd))
                                }
                            }
                            if (canStarAny) {
                                IconButton(onClick = {
                                    selectedMsgs.filter {
                                        ChatPolicies.canManageStarredMessages(activeFam, uiState.currentMember, uiState.chatConfig, it, uiState.currentUid)
                                    }.forEach { viewModel.toggleStar(it) }
                                    selectedMessageIds = emptySet()
                                }) {
                                    Icon(Icons.Default.Star, contentDescription = stringResource(R.string.chat_star_cd), tint = MedTheme.colors.warning)
                                }
                            }
                            if (canForwardAny) {
                                IconButton(onClick = {
                                    forwardTargets = forwardableSelected
                                    selectedMessageIds = emptySet()
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = stringResource(R.string.chat_forward_cd))
                                }
                            }
                            if (canDeleteMeAny) {
                                IconButton(onClick = { batchDeleteForMeTargets = selectedMsgs }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.chat_del_me_cd))
                                }
                            }
                            if (canDeleteAllSelected) {
                                IconButton(onClick = { batchDeleteForAllTargets = selectedMsgs }) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = stringResource(R.string.chat_del_all_cd), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                } else {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                resetComposerState()
                                viewModel.backToDirectory()
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.chat_back_to_dir_cd)
                                )
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatMediaPreview(
                                    url = uiState.chatConfig.photoUrl.ifBlank { "preset://ic_logo" },
                                    contentDescription = stringResource(R.string.chat_photo_cd),
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = uiState.activeFamily != null) {
                                            SoundManager.playClick(context)
                                            showGroupPhotoViewer = true
                                        },
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = uiState.activeFamily != null) {
                                            SoundManager.playClick(context)
                                            groupInfoStartInEdit = false
                                            showGroupInfoDialog = true
                                        }
                                        .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    Text(
                                        text = uiState.activeFamily?.name?.ifBlank { uiState.chatConfig.familyName }
                                            ?: uiState.chatConfig.familyName.ifBlank { stringResource(R.string.chat_family_fallback) },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (uiState.activeFamily != null) {
                                        if (uiState.presenceSummary.totalMembersCount > 0) {
                                            Spacer(Modifier.height(2.dp))
                                            FamilyHeaderPresencePill(
                                                onlineCount = uiState.presenceSummary.onlineCount,
                                                totalCount = uiState.presenceSummary.totalMembersCount,
                                                onClick = { showConnectedMembersDialog = true }
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.height(2.dp))
                                        Text(stringResource(R.string.chat_no_active_family), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        },
                        actions = {
                            ContextualHelpIcon(topic = HelpTopic.CHAT_CONVERSATION)
                            if (uiState.activeFamily != null) {
                                val closeOverflowMenu = {
                                    showOverflowMenu = false
                                    overflowMenuCategory = null
                                }
                                Box {
                                    IconButton(
                                        onClick = {
                                            overflowMenuCategory = null
                                            showOverflowMenu = true
                                        }
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_options_cd))
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = closeOverflowMenu,
                                        properties = PopupProperties(
                                            focusable = true,
                                            dismissOnBackPress = overflowMenuCategory == null,
                                            dismissOnClickOutside = true
                                        ),
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .widthIn(min = 260.dp, max = 320.dp)
                                            .onPreviewKeyEvent { event ->
                                                if (overflowMenuCategory != null &&
                                                    event.key == Key.Back &&
                                                    event.type == KeyEventType.KeyUp
                                                ) {
                                                    overflowMenuCategory = null
                                                    true
                                                } else {
                                                    false
                                                }
                                            }
                                    ) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && overflowMenuCategory != null) {
                                            PopupBackCallbackEffect(onBack = { overflowMenuCategory = null })
                                        }
                                        AnimatedContent(
                                            targetState = overflowMenuCategory,
                                            transitionSpec = {
                                                val goingDeeper = targetState != null && initialState == null
                                                val duration = 180
                                                if (goingDeeper) {
                                                    (slideInHorizontally(tween(duration)) { it / 3 } + fadeIn(tween(duration))) togetherWith
                                                        (slideOutHorizontally(tween(duration)) { -it / 4 } + fadeOut(tween(120)))
                                                } else {
                                                    (slideInHorizontally(tween(duration)) { -it / 3 } + fadeIn(tween(duration))) togetherWith
                                                        (slideOutHorizontally(tween(duration)) { it / 4 } + fadeOut(tween(120)))
                                                }
                                            },
                                            label = "chat_overflow_submenu"
                                        ) { category ->
                                            when (category) {
                                                null -> {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        val unreadMentions = uiState.unreadMentionMessagesForMe.size
                                                        ChatOverflowCategoryRow(
                                                            title = stringResource(ChatOverflowCategory.MESSAGES.titleRes),
                                                            icon = Icons.AutoMirrored.Filled.Chat,
                                                            badgeCount = unreadMentions,
                                                            badgeTone = CounterBadgeTone.PRIMARY,
                                                            showZeroBadge = false,
                                                            onClick = { overflowMenuCategory = ChatOverflowCategory.MESSAGES }
                                                        )
                                                        ChatOverflowCategoryRow(
                                                            title = stringResource(ChatOverflowCategory.FILES_MEDIA.titleRes),
                                                            icon = Icons.Default.FolderOpen,
                                                            badgeCount = 0,
                                                            badgeTone = CounterBadgeTone.NEUTRAL,
                                                            showZeroBadge = false,
                                                            onClick = { overflowMenuCategory = ChatOverflowCategory.FILES_MEDIA }
                                                        )
                                                        ChatOverflowCategoryRow(
                                                            title = stringResource(ChatOverflowCategory.FAMILY_PARTICIPANTS.titleRes),
                                                            icon = Icons.Default.Group,
                                                            badgeCount = uiState.presenceSummary.onlineCount,
                                                            badgeTone = CounterBadgeTone.CHAT,
                                                            showZeroBadge = true,
                                                            onClick = { overflowMenuCategory = ChatOverflowCategory.FAMILY_PARTICIPANTS }
                                                        )
                                                        ChatOverflowCategoryRow(
                                                            title = stringResource(ChatOverflowCategory.CHAT_ADMIN.titleRes),
                                                            icon = Icons.Default.Settings,
                                                            badgeCount = 0,
                                                            badgeTone = CounterBadgeTone.NEUTRAL,
                                                            showZeroBadge = false,
                                                            onClick = { overflowMenuCategory = ChatOverflowCategory.CHAT_ADMIN }
                                                        )
                                                    }
                                                }

                                                ChatOverflowCategory.MESSAGES -> {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        ChatOverflowSubmenuHeader(
                                                            title = stringResource(category.titleRes),
                                                            onBack = { overflowMenuCategory = null }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showSearchDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_pinned),
                                                                    count = uiState.pinnedMessages.size,
                                                                    tone = CounterBadgeTone.PRIMARY,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showPinnedDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_starred),
                                                                    count = uiState.starredMessages.size,
                                                                    tone = CounterBadgeTone.WARNING,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = MedTheme.colors.warning) },
                                                            onClick = { closeOverflowMenu(); showStarredDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_mentions),
                                                                    count = uiState.unreadMentionMessagesForMe.size,
                                                                    tone = CounterBadgeTone.PRIMARY,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showMentionsDialog = true }
                                                        )
                                                        uiState.activeFamily?.let { activeFam ->
                                                            DropdownMenuItem(
                                                                text = { Text(stringResource(R.string.chat_menu_notes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                                leadingIcon = { Icon(Icons.Default.EditNote, contentDescription = null) },
                                                                onClick = {
                                                                    closeOverflowMenu()
                                                                    onOpenChatNotes(activeFam.familyId)
                                                                }
                                                            )
                                                        }
                                                        if (uiState.isAdmin) {
                                                            val pendingCount = uiState.scheduledMessages.count { it.status == "PENDIENTE" }
                                                            DropdownMenuItem(
                                                                text = {
                                                                    LabelWithCounterBadge(
                                                                        label = stringResource(R.string.chat_menu_scheduled),
                                                                        count = pendingCount,
                                                                        tone = CounterBadgeTone.WARNING,
                                                                        size = CounterBadgeSize.COMPACT,
                                                                        fillTextWeight = true
                                                                    )
                                                                },
                                                                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                                                                onClick = { closeOverflowMenu(); showSchedulerDialog = true }
                                                            )
                                                        }
                                                    }
                                                }

                                                ChatOverflowCategory.FILES_MEDIA -> {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        ChatOverflowSubmenuHeader(
                                                            title = stringResource(category.titleRes),
                                                            onBack = { overflowMenuCategory = null }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_media_files), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                                                            onClick = {
                                                                closeOverflowMenu()
                                                                viewModel.loadChatMediaGallery()
                                                                showMediaGalleryDialog = true
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_export), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                                            onClick = {
                                                                closeOverflowMenu()
                                                                viewModel.dismissExportResult()
                                                                showExportChatDialog = true
                                                            }
                                                        )
                                                    }
                                                }

                                                ChatOverflowCategory.FAMILY_PARTICIPANTS -> {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        ChatOverflowSubmenuHeader(
                                                            title = stringResource(category.titleRes),
                                                            onBack = { overflowMenuCategory = null }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_online),
                                                                    count = uiState.presenceSummary.onlineCount,
                                                                    tone = CounterBadgeTone.CHAT,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    showZero = true,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showConnectedMembersDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_roles),
                                                                    count = uiState.members.size,
                                                                    tone = CounterBadgeTone.NEUTRAL,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showMembersDialog = true }
                                                        )
                                                        if (uiState.canEditGroupInfo) {
                                                            DropdownMenuItem(
                                                                text = { Text(stringResource(R.string.chat_menu_edit_group), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                                onClick = {
                                                                    closeOverflowMenu()
                                                                    groupInfoStartInEdit = true
                                                                    showGroupInfoDialog = true
                                                                }
                                                            )
                                                        }
                                                        if (uiState.canManageParticipants) {
                                                            DropdownMenuItem(
                                                                text = { Text(stringResource(R.string.chat_menu_manage_parts), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                                leadingIcon = { Icon(Icons.Default.ManageAccounts, contentDescription = null) },
                                                                onClick = { closeOverflowMenu(); showManageParticipantsDialog = true }
                                                            )
                                                        }
                                                        HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                                        DropdownMenuItem(
                                                            text = {
                                                                LabelWithCounterBadge(
                                                                    label = stringResource(R.string.chat_menu_all_families),
                                                                    count = uiState.authorizedFamilies.size,
                                                                    tone = CounterBadgeTone.PRIMARY,
                                                                    size = CounterBadgeSize.COMPACT,
                                                                    fillTextWeight = true
                                                                )
                                                            },
                                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
                                                            onClick = {
                                                                closeOverflowMenu()
                                                                resetComposerState()
                                                                viewModel.backToDirectory()
                                                            }
                                                        )
                                                    }
                                                }

                                                ChatOverflowCategory.CHAT_ADMIN -> {
                                                    Column(modifier = Modifier.fillMaxWidth()) {
                                                        ChatOverflowSubmenuHeader(
                                                            title = stringResource(category.titleRes),
                                                            onBack = { overflowMenuCategory = null }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_schedule), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showScheduleSettingsDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_settings), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showAdminSettingsDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text(stringResource(R.string.chat_menu_wallpaper), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                            leadingIcon = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
                                                            onClick = { closeOverflowMenu(); showWallpaperDialog = true }
                                                        )
                                                        val activeMuted = ChatPolicies.isMuted(uiState.userPrefs)
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    stringResource(if (activeMuted) R.string.chat_menu_unmute else R.string.chat_menu_mute),
                                                                    maxLines = 2,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    if (activeMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                                                    contentDescription = null
                                                                )
                                                            },
                                                            onClick = { closeOverflowMenu(); showMuteDialog = true }
                                                        )
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    stringResource(if (uiState.userPrefs.archived) R.string.chat_menu_unarchive else R.string.chat_menu_archive),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    if (uiState.userPrefs.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                                                                    contentDescription = null
                                                                )
                                                            },
                                                            onClick = {
                                                                closeOverflowMenu()
                                                                uiState.activeFamily?.let { fam ->
                                                                    viewModel.setConversationArchived(fam.familyId, !uiState.userPrefs.archived)
                                                                }
                                                            }
                                                        )
                                                        HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    stringResource(R.string.chat_clear_confirm),
                                                                    color = MaterialTheme.colorScheme.error,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    Icons.Default.DeleteOutline,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.error
                                                                )
                                                            },
                                                            onClick = {
                                                                closeOverflowMenu()
                                                                clearChatTarget = uiState.activeFamily
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                    )
                }
            },
            containerColor = Color.Transparent
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
            ) {
                if (uiState.showFamilyDirectory) {
                    FamilyChatDirectoryBody(
                        isLoading = uiState.isDirectoryLoading,
                        summaries = uiState.directorySummaries,
                        searchQuery = uiState.directorySearchQuery,
                        messageSearchHits = uiState.globalSearchMessageHits,
                        isSearchingMessages = uiState.isGlobalSearchingMessages,
                        hasMoreOlderMessages = uiState.globalSearchHasMoreOlder,
                        onSearchQueryChange = { viewModel.updateDirectorySearch(it) },
                        onLoadMoreOlderSearch = { viewModel.loadMoreOlderGlobalSearchResults() },
                        isGridView = isGridView,
                        selectedFamilyIds = selectedDirectoryFamilyIds,
                        onToggleSelectFamily = { famId ->
                            selectedDirectoryFamilyIds = if (famId in selectedDirectoryFamilyIds) {
                                selectedDirectoryFamilyIds - famId
                            } else {
                                selectedDirectoryFamilyIds + famId
                            }
                        },
                        onSelectFamily = { familyId ->
                            SoundManager.playClick(context)
                            if (directorySelectionMode) {
                                selectedDirectoryFamilyIds = if (familyId in selectedDirectoryFamilyIds) {
                                    selectedDirectoryFamilyIds - familyId
                                } else {
                                    selectedDirectoryFamilyIds + familyId
                                }
                            } else {
                                resetComposerState()
                                viewModel.openFamilyChat(familyId)
                            }
                        },
                        onSearchInFamily = { familyId ->
                            SoundManager.playClick(context)
                            resetComposerState()
                            viewModel.openFamilyChat(familyId, openSearch = true)
                        },
                        onOpenMessageHit = { familyId, messageId ->
                            SoundManager.playClick(context)
                            resetComposerState()
                            viewModel.openFamilyChat(familyId, targetMessageId = messageId)
                        },
                        onRequestMute = { summary ->
                            SoundManager.playClick(context)
                            if (ChatPolicies.isMuted(summary.userPrefs)) {
                                viewModel.muteChatForFamily(summary.family.familyId, 0L, false)
                            } else {
                                directoryMuteTarget = summary
                            }
                        },
                        onTogglePin = { familyId, pin ->
                            SoundManager.playClick(context)
                            viewModel.setConversationPinned(familyId, pin)
                        },
                        onToggleReadState = { familyId, markAsRead ->
                            SoundManager.playClick(context)
                            viewModel.setConversationReadState(familyId, markAsRead)
                        },
                        onRequestExport = { summary ->
                            SoundManager.playClick(context)
                            viewModel.openDirectoryExport(summary.family)
                        },
                        onToggleManualOpenClosed = { familyId, closeNow ->
                            SoundManager.playClick(context)
                            viewModel.toggleManualOpenClosedForFamily(familyId, closeNow)
                        },
                        onToggleArchive = { familyId, archive ->
                            SoundManager.playClick(context)
                            viewModel.setConversationArchived(familyId, archive)
                        },
                        onRequestClearChat = { summary ->
                            SoundManager.playClick(context)
                            clearChatTarget = summary.family
                        },
                        onOpenFamilyModule = onOpenFamilyModule,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    return@Column
                }

                // Compact independent dismissible status & schedule banners (once per day per app session)
                if (uiState.activeFamily != null) {
                    val activeFamIdBanner = uiState.activeFamily!!.familyId
                    val eval = uiState.scheduleEvaluation
                    val dismissedBanners by ChatBannerVisibilityTracker.dismissedByKey.collectAsState()
                    val todayIso = LocalDate.now().toString()
                    val showStatusBanner = ChatBannerVisibilityTracker.isVisible(
                        familyId = activeFamIdBanner,
                        type = ChatBannerType.STATUS,
                        dismissedSnapshot = dismissedBanners,
                        todayIso = todayIso
                    )
                    val hasScheduleInfo = eval.autoScheduleEnabled || eval.autoSchedulePaused ||
                        eval.manualOverride != ChatManualOverrideMode.NONE || !eval.isOpen
                    val showScheduleBanner = hasScheduleInfo && ChatBannerVisibilityTracker.isVisible(
                        familyId = activeFamIdBanner,
                        type = ChatBannerType.SCHEDULE,
                        dismissedSnapshot = dismissedBanners,
                        todayIso = todayIso
                    )

                    if (showStatusBanner) {
                        val modeLabel = when {
                            eval.manualOverride != ChatManualOverrideMode.NONE -> stringResource(chatManualOverrideLabelRes(eval.manualOverride))
                            eval.autoSchedulePaused -> stringResource(R.string.chat_mode_paused)
                            eval.autoScheduleEnabled -> stringResource(R.string.chat_mode_auto)
                            else -> stringResource(R.string.chat_mode_247)
                        }
                        Surface(
                            color = if (eval.isOpen) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.58f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showScheduleSettingsDialog = true }
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChatStatusBadge(isOpen = eval.isOpen, compact = true)
                                Text(
                                    text = if (eval.isOpen) {
                                        modeLabel
                                    } else {
                                        "$modeLabel · ${stringResource(R.string.chat_closed_notice)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (eval.isOpen) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    fontWeight = if (eval.isOpen) FontWeight.Medium else FontWeight.SemiBold,
                                    maxLines = if (eval.isOpen) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        ChatBannerVisibilityTracker.dismiss(activeFamIdBanner, ChatBannerType.STATUS, todayIso)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_dismiss_status_cd),
                                        tint = if (eval.isOpen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (showScheduleBanner) {
                        val nextOpenLocalized = com.feliz.medfamilia.util.ChatScheduleEvaluator.localizedNextOpenDisplay(context, eval)
                        val nextCloseLocalized = com.feliz.medfamilia.util.ChatScheduleEvaluator.localizedNextCloseDisplay(context, eval)
                        val nextInfo = buildList {
                            if (nextOpenLocalized.isNotBlank()) add(stringResource(R.string.chat_next_open_fmt, nextOpenLocalized))
                            if (nextCloseLocalized.isNotBlank()) add(stringResource(R.string.chat_next_close_fmt, nextCloseLocalized))
                        }.joinToString(" · ")
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showScheduleSettingsDialog = true }
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.chat_today_window_fmt, com.feliz.medfamilia.util.ChatScheduleEvaluator.localizedTodayWindowLabel(context, uiState.chatConfig)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (nextInfo.isNotBlank()) {
                                        Text(
                                            text = nextInfo,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        ChatBannerVisibilityTracker.dismiss(activeFamIdBanner, ChatBannerType.SCHEDULE, todayIso)
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_dismiss_schedule_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Multi-family switcher bar
                if (uiState.authorizedFamilies.size > 1) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(uiState.authorizedFamilies, key = { it.familyId }) { fam ->
                            val selected = uiState.activeFamily?.familyId == fam.familyId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    resetComposerState()
                                    viewModel.selectFamily(fam.familyId)
                                },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(fam.name) }
                            )
                        }
                    }
                }

                // Temporary chat active banner
                if (uiState.chatConfig.disappearingDurationSeconds > 0L && uiState.activeFamily != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.chat_temp_active_fmt, ChatPolicies.formatDurationLabel(context, uiState.chatConfig.disappearingDurationSeconds)),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Visible Pinned Messages section (supports permanent & temporary pins + metadata + jump-to)
                if (uiState.pinnedMessages.isNotEmpty() && uiState.activeFamily != null) {
                    val activeFam = uiState.activeFamily!!
                    val canManagePins = ChatPolicies.canUnpinMessage(
                        activeFam, uiState.currentMember, uiState.chatConfig, uiState.pinnedMessages.first(), uiState.currentUid
                    ) || ChatPolicies.canPinMessage(
                        activeFam, uiState.currentMember, uiState.chatConfig, uiState.pinnedMessages.first(), uiState.currentUid
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            val topPin = uiState.pinnedMessages.first()
                            val isTemp = ChatPolicies.parsePinMode(topPin.pinMode) == ChatPinMode.TEMPORARY
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.requestJumpToMessage(topPin.messageId) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.chat_menu_pinned),
                                            count = uiState.pinnedMessages.size,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT,
                                            textStyle = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            textColor = MaterialTheme.colorScheme.primary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = if (isTemp) MedTheme.colors.warningContainer else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                if (isTemp) stringResource(R.string.chat_pin_temp_fmt, ChatPolicies.formatPinRemainingLabel(context, topPin.pinExpiresAt)) else stringResource(R.string.chat_pin_fixed),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isTemp) MedTheme.colors.onWarningContainer else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    val pinnedProfileNames = uiState.memberProfiles.mapValues { it.value.nombre }
                                    val topPinSender = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = topPin.senderName.ifBlank { uiState.members.firstOrNull { it.uid == topPin.senderId }?.name.orEmpty() },
                                        knownUid = topPin.senderId,
                                        resolvedProfiles = pinnedProfileNames
                                    )
                                    val topPinBy = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                        candidateName = topPin.pinnedByName.ifBlank { uiState.members.firstOrNull { it.uid == topPin.pinnedByUid }?.name.orEmpty() },
                                        knownUid = topPin.pinnedByUid,
                                        resolvedProfiles = pinnedProfileNames
                                    ).let {
                                        if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) stringResource(R.string.chat_authorized_user) else it
                                    }
                                    Text(
                                        "$topPinSender: ${topPin.text.ifBlank { ChatPolicies.formatTypePreview(context, topPin.type, topPin.mediaTitle).ifBlank { topPin.type } }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        stringResource(R.string.chat_pinned_by_fmt, topPinBy, ChatPolicies.formatPinDateTime(context, topPin.pinnedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (uiState.pinnedMessages.size > 1) {
                                    IconButton(onClick = { expandPinnedBanner = !expandPinnedBanner }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            if (expandPinnedBanner) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = stringResource(R.string.chat_expand_pinned_cd)
                                        )
                                    }
                                }
                                TextButton(onClick = { showPinnedDialog = true }) {
                                    if (canManagePins) {
                                        ActionButtonLabel(stringResource(R.string.chat_manage_btn), Icons.Default.PushPin, iconSize = 16.dp)
                                    } else {
                                        LabelWithCounterBadge(
                                            label = stringResource(R.string.chat_view_btn),
                                            count = uiState.pinnedMessages.size,
                                            leadingIcon = Icons.Default.PushPin,
                                            leadingIconSize = 15.dp,
                                            tone = CounterBadgeTone.PRIMARY,
                                            size = CounterBadgeSize.COMPACT
                                        )
                                    }
                                }
                            }
                            if (expandPinnedBanner && uiState.pinnedMessages.size > 1) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                uiState.pinnedMessages.drop(1).take(4).forEach { itemPin ->
                                    val subTemp = ChatPolicies.parsePinMode(itemPin.pinMode) == ChatPinMode.TEMPORARY
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.requestJumpToMessage(itemPin.messageId) }
                                            .padding(horizontal = 16.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val itemProfileNames = uiState.memberProfiles.mapValues { it.value.nombre }
                                        val itemSender = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                            candidateName = itemPin.senderName.ifBlank { uiState.members.firstOrNull { it.uid == itemPin.senderId }?.name.orEmpty() },
                                            knownUid = itemPin.senderId,
                                            resolvedProfiles = itemProfileNames
                                        )
                                        val itemPinnedBy = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                            candidateName = itemPin.pinnedByName.ifBlank { uiState.members.firstOrNull { it.uid == itemPin.pinnedByUid }?.name.orEmpty() },
                                            knownUid = itemPin.pinnedByUid,
                                            resolvedProfiles = itemProfileNames
                                        ).let {
                                            if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) stringResource(R.string.chat_authorized_short) else it
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "$itemSender: ${itemPin.text.ifBlank { itemPin.type }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                stringResource(
                                                    R.string.chat_pinned_by_fmt,
                                                    itemPinnedBy,
                                                    if (subTemp) ChatPolicies.formatPinRemainingLabel(context, itemPin.pinExpiresAt) else stringResource(R.string.chat_pin_fixed)
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { viewModel.requestJumpToMessage(itemPin.messageId) }) {
                                            ActionButtonLabel(stringResource(R.string.chat_go_btn), Icons.AutoMirrored.Filled.ArrowForward, iconSize = 15.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Error & status feedback
                uiState.errorMessage?.let { err ->
                    MedMessageBanner(
                        message = err,
                        tone = MedBadgeTone.DANGER,
                        icon = MedIcons.Error,
                        onDismiss = { viewModel.clearBanners() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
                uiState.statusBanner?.let { banner ->
                    MedMessageBanner(
                        message = banner,
                        tone = MedBadgeTone.SUCCESS,
                        icon = MedIcons.CheckCircle,
                        onDismiss = { viewModel.clearBanners() },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                when {
                    uiState.isLoading -> {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.activeFamily == null -> {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Card(shape = RoundedCornerShape(20.dp)) {
                                Column(
                                    Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.chat_empty_fam_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        stringResource(R.string.chat_empty_fam_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = onOpenFamilyModule) { ActionButtonLabel(stringResource(R.string.chat_go_family_btn), Icons.Default.Group) }
                                }
                            }
                        }
                    }

                    else -> {
                        val activeWallpaper = remember(uiState.userPrefs) {
                            ChatWallpaperCatalog.resolveForPrefs(uiState.userPrefs)
                        }
                        val dateChipColors = remember(activeWallpaper, darkTheme) {
                            ChatWallpaperCatalog.readableChipColors(activeWallpaper, darkTheme)
                        }
                        val emptyStateColor = remember(activeWallpaper, darkTheme) {
                            ChatWallpaperCatalog.readableEmptyStateColor(activeWallpaper, darkTheme)
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            ChatWallpaperCanvasLayer(
                                option = activeWallpaper,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (timeline.isEmpty()) {
                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = dateChipColors.first
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(20.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.height(8.dp))
                                            Text(stringResource(R.string.chat_empty_conv_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = emptyStateColor)
                                            Text(
                                                stringResource(R.string.chat_empty_conv_body),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = emptyStateColor.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    if (uiState.isLoadingOlder) {
                                        item(key = "loading_older") {
                                            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                            }
                                        }
                                    } else if (uiState.hasMoreOlder && uiState.visibleMessages.size >= 40) {
                                        item(key = "load_older_btn") {
                                            Box(Modifier.fillMaxWidth().padding(4.dp), contentAlignment = Alignment.Center) {
                                                TextButton(onClick = { viewModel.loadOlderMessages() }) {
                                                    ActionButtonLabel(stringResource(R.string.chat_load_older), Icons.Default.History, iconSize = 16.dp)
                                                }
                                            }
                                        }
                                    }

                                    items(timeline, key = { it.key }) { entry ->
                                        if (entry.dateHeader != null) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = dateChipColors.first
                                                ) {
                                                    Text(
                                                        text = entry.dateHeader,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = dateChipColors.second
                                                    )
                                                }
                                            }
                                        } else if (entry.message != null) {
                                            val msg = entry.message
                                            ChatMessageBubble(
                                                message = msg,
                                                isOwn = msg.senderId == uiState.currentUid,
                                                isHighlighted = msg.messageId == highlightedMessageId,
                                                family = uiState.activeFamily!!,
                                                currentMember = uiState.currentMember,
                                                chatConfig = uiState.chatConfig,
                                                currentUid = uiState.currentUid,
                                                members = uiState.members,
                                                memberProfiles = uiState.memberProfiles,
                                                onReply = { replyTarget = it; editTarget = null },
                                                onJumpToMessage = { id -> viewModel.requestJumpToMessage(id) },
                                                onToggleReaction = { mId, emoji -> viewModel.toggleReaction(mId, emoji) },
                                                onOpenReactionsDetail = { target -> reactionsTargetMessageId = target.messageId },
                                                onOpenEmojiReactionPicker = { reactionPickerTarget = it },
                                                onVotePoll = { mId, optId -> viewModel.votePoll(mId, optId) },
                                                onTogglePin = { viewModel.togglePin(it) },
                                                onConfigurePin = { pinConfigureTarget = it },
                                                onToggleStar = { viewModel.toggleStar(it) },
                                                onEdit = {
                                                    editTarget = it
                                                    replyTarget = null
                                                    composerText = it.text
                                                },
                                                onDeleteForMe = { deleteForMeTarget = it },
                                                onDeleteForEveryone = { deleteTarget = it },
                                                onOpenEditHistory = { editHistoryTarget = it },
                                                onOpenReaders = { readersTarget = it },
                                                onInspectMember = { uid -> viewModel.inspectMemberProfile(uid) },
                                                onOpenFullImage = { fullMediaTarget = it },
                                                onOpenFile = { targetFileMsg ->
                                                    ChatMediaService.openAttachmentFile(context, targetFileMsg.mediaUrl, targetFileMsg.mediaTitle)
                                                        .onFailure { err ->
                                                            Toast.makeText(
                                                                context,
                                                                err.message ?: context.getString(R.string.chat_toast_file_open_err),
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                },
                                                onDownloadMedia = onDownloadImageMessage,
                                                mediaPrefs = uiState.mediaPrefs,
                                                onToggleFavoriteMedia = { mediaMsg ->
                                                    val mKind = runCatching { ChatMessageType.valueOf(mediaMsg.type) }.getOrDefault(ChatMessageType.IMAGE)
                                                    val mediaItem = com.feliz.medfamilia.data.model.ChatMediaItem(
                                                        id = "chat_${mediaMsg.messageId}",
                                                        title = mediaMsg.mediaTitle.ifBlank { mediaMsg.text.take(40) },
                                                        url = mediaMsg.mediaUrl,
                                                        thumbnailUrl = mediaMsg.mediaThumbnailUrl.ifBlank { mediaMsg.mediaUrl },
                                                        kind = mKind,
                                                        source = "Chat familiar",
                                                        sourceMessageId = mediaMsg.messageId
                                                    )
                                                    viewModel.toggleFavoriteMedia(mediaItem)
                                                },
                                                onOpenAddToPackFromMessage = { mediaMsg ->
                                                    val mKind = runCatching { ChatMessageType.valueOf(mediaMsg.type) }.getOrDefault(ChatMessageType.IMAGE)
                                                    bubbleAddToPackItem = com.feliz.medfamilia.data.model.ChatMediaItem(
                                                        id = "chat_${mediaMsg.messageId}",
                                                        title = mediaMsg.mediaTitle.ifBlank { mediaMsg.text.take(40) },
                                                        url = mediaMsg.mediaUrl,
                                                        thumbnailUrl = mediaMsg.mediaThumbnailUrl.ifBlank { mediaMsg.mediaUrl },
                                                        kind = mKind,
                                                        source = "Chat familiar",
                                                        sourceMessageId = mediaMsg.messageId
                                                    )
                                                },
                                                onForward = { forwardTarget = it },
                                                onOpenVideoPlayer = { vp, startPosMs -> videoPlayerTarget = vp to startPosMs },
                                                selectionMode = selectionMode,
                                                isSelected = msg.messageId in selectedMessageIds,
                                                onStartSelection = { target ->
                                                    if (!ChatPolicies.isSystemEvent(target)) {
                                                        selectedMessageIds = selectedMessageIds + target.messageId
                                                    }
                                                },
                                                onToggleSelect = { target ->
                                                    if (!ChatPolicies.isSystemEvent(target)) {
                                                        selectedMessageIds = if (target.messageId in selectedMessageIds) {
                                                            selectedMessageIds - target.messageId
                                                        } else {
                                                            selectedMessageIds + target.messageId
                                                        }
                                                    }
                                                },
                                                onCopyText = { target ->
                                                    clipboard.setText(AnnotatedString(target.text))
                                                    Toast.makeText(context, context.getString(R.string.chat_toast_text_copied), Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating quick navigation controls: Go to latest + Unread Mentions @ / @all
                            Column(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                val unreadMentionsCount = uiState.unreadMentionMessagesForMe.size
                                if (unreadMentionsCount > 0) {
                                    SmallFloatingActionButton(
                                        onClick = {
                                            val latestMention = uiState.unreadMentionMessagesForMe.lastOrNull()
                                            if (unreadMentionsCount == 1 && latestMention != null) {
                                                viewModel.requestJumpToMessage(latestMention.messageId)
                                            } else {
                                                showMentionsDialog = true
                                            }
                                        },
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.AlternateEmail, contentDescription = stringResource(R.string.chat_jump_mention_cd), modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("$unreadMentionsCount", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (!isAtBottom && timeline.isNotEmpty()) {
                                    val unreadIncoming = remember(uiState.visibleMessages, lastSeenNewestCreatedAt, uiState.currentUid) {
                                        ChatPolicies.countUnreadIncomingSince(
                                            messages = uiState.visibleMessages,
                                            lastSeenCreatedAt = lastSeenNewestCreatedAt,
                                            currentUid = uiState.currentUid
                                        )
                                    }
                                    val unreadBadgeLabel = ChatPolicies.formatUnreadBadgeCount(unreadIncoming)
                                    FloatingActionButton(
                                        onClick = {
                                            scope.launch {
                                                listState.animateScrollToItem(timeline.lastIndex)
                                                lastSeenNewestCreatedAt = newestVisibleCreatedAt
                                                viewModel.markVisibleMessagesAsRead(activeFamId, uiState.visibleMessages.takeLast(30))
                                            }
                                        },
                                        modifier = Modifier.height(44.dp).widthIn(min = 44.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = if (unreadIncoming > 0) 10.dp else 0.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.chat_jump_new_cd), modifier = Modifier.size(20.dp))
                                            if (unreadBadgeLabel.isNotBlank()) {
                                                Text(
                                                    text = unreadBadgeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Real-time typing indicator bubble (never part of message history)
                        ChatTypingBubble(
                            typingSummary = uiState.activeTypingSummary
                        )

                        // Bottom Composer Bar
                        ChatComposerBar(
                            text = composerText,
                            onTextChange = { newText ->
                                composerText = newText
                                viewModel.onComposerTextChanged(newText, isEditing = editTarget != null)
                            },
                            canSend = uiState.canSend,
                            isAdmin = uiState.isAdmin,
                            canCreatePoll = uiState.canCreatePoll,
                            canUseAllMention = uiState.canUseAllMention,
                            chatConfig = uiState.chatConfig,
                            scheduleEvaluation = uiState.scheduleEvaluation,
                            replyTarget = replyTarget,
                            onCancelReply = { replyTarget = null },
                            editTarget = editTarget,
                            onCancelEdit = {
                                editTarget = null
                                composerText = ""
                                viewModel.stopTyping()
                            },
                            individualTtlSeconds = individualTtlSeconds,
                            onClearTtl = { individualTtlSeconds = 0L },
                            members = uiState.members,
                            memberProfiles = uiState.memberProfiles,
                            currentUid = uiState.currentUid,
                            onOpenEmojiPicker = { showEmojiPicker = true },
                            onOpenMediaPicker = { showMediaPicker = true },
                            onOpenTtlPicker = { showTempDurationDialog = true },
                            onOpenPollCreator = { showPollCreator = true },
                            onOpenScheduler = { showSchedulerDialog = true },
                            onSend = {
                                val currentEdit = editTarget
                                if (currentEdit != null) {
                                    viewModel.editMessage(currentEdit.messageId, composerText) {
                                        editTarget = null
                                        composerText = ""
                                    }
                                } else {
                                    viewModel.stopTyping()
                                    viewModel.sendMessage(
                                        type = ChatMessageType.TEXT,
                                        text = composerText,
                                        replyTo = replyTarget,
                                        individualTtlSeconds = individualTtlSeconds,
                                        onSuccess = {
                                            composerText = ""
                                            replyTarget = null
                                            viewModel.stopTyping()
                                        }
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilyChatDirectoryBody(
    isLoading: Boolean,
    summaries: List<FamilyChatThreadSummary>,
    searchQuery: String,
    messageSearchHits: List<GlobalChatMessageHit>,
    isSearchingMessages: Boolean,
    hasMoreOlderMessages: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onLoadMoreOlderSearch: () -> Unit,
    isGridView: Boolean,
    selectedFamilyIds: Set<String>,
    onToggleSelectFamily: (String) -> Unit,
    onSelectFamily: (String) -> Unit,
    onSearchInFamily: (String) -> Unit,
    onOpenMessageHit: (familyId: String, messageId: String) -> Unit,
    onRequestMute: (FamilyChatThreadSummary) -> Unit,
    onTogglePin: (familyId: String, pin: Boolean) -> Unit,
    onToggleReadState: (familyId: String, markAsRead: Boolean) -> Unit,
    onRequestExport: (FamilyChatThreadSummary) -> Unit,
    onToggleManualOpenClosed: (familyId: String, closeNow: Boolean) -> Unit,
    onToggleArchive: (familyId: String, archive: Boolean) -> Unit,
    onRequestClearChat: (FamilyChatThreadSummary) -> Unit,
    onOpenFamilyModule: () -> Unit,
    modifier: Modifier = Modifier
) {
    var viewingArchived by remember { mutableStateOf(false) }
    val activeSummaries = remember(summaries) { summaries.filter { !it.userPrefs.archived } }
    val archivedSummaries = remember(summaries) { summaries.filter { it.userPrefs.archived } }

    LaunchedEffect(archivedSummaries.size) {
        if (archivedSummaries.isEmpty() && viewingArchived) {
            viewingArchived = false
        }
    }

    val q = searchQuery.trim()
    val filteredFamilies = remember(activeSummaries, archivedSummaries, summaries, viewingArchived, q) {
        val base = when {
            q.isNotEmpty() -> summaries
            viewingArchived -> archivedSummaries
            else -> activeSummaries
        }
        ChatPolicies.sortDirectorySummaries(ChatPolicies.filterDirectoryFamilies(base, q))
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(if (viewingArchived && q.isEmpty()) R.string.chat_dir_banner_archived else R.string.chat_dir_banner_active),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        val directoryFontScale = LocalDensity.current.fontScale
        if (summaries.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.chat_dir_search_ph),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(16.dp))
                        }
                    }
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                singleLine = true,
                maxLines = 1,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .let { base ->
                        if (directoryFontScale <= 1.2f) base.heightIn(min = 48.dp, max = 56.dp)
                        else base.heightIn(min = 52.dp)
                    }
            )
        }

        if (archivedSummaries.isNotEmpty() && q.isEmpty()) {
            val archivedUnreadTotal = archivedSummaries.sumOf { it.unreadCount }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (viewingArchived) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { viewingArchived = !viewingArchived }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (viewingArchived) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(Modifier.weight(1f)) {
                        LabelWithCounterBadge(
                            label = stringResource(if (viewingArchived) R.string.chat_dir_back_active else R.string.chat_dir_archived),
                            count = if (viewingArchived) activeSummaries.size else archivedSummaries.size,
                            tone = CounterBadgeTone.PRIMARY,
                            size = CounterBadgeSize.COMPACT,
                            showZero = true,
                            textStyle = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (!viewingArchived && archivedUnreadTotal > 0) {
                            Text(
                                text = pluralStringResource(R.plurals.chat_archived_unread_count, archivedUnreadTotal, archivedUnreadTotal),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (!viewingArchived && archivedUnreadTotal > 0) {
                        CircularCounterBadge(
                            count = archivedUnreadTotal,
                            tone = CounterBadgeTone.PRIMARY,
                            size = CounterBadgeSize.COMPACT
                        )
                    }
                }
            }
        }

        when {
            isLoading && summaries.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            summaries.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.chat_empty_fam_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.chat_dir_empty_card_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onOpenFamilyModule) { ActionButtonLabel(stringResource(R.string.chat_go_family_btn), Icons.Default.Group) }
                        }
                    }
                }
            }

            q.isNotEmpty() -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (filteredFamilies.isNotEmpty()) {
                        item(key = "sec_families") {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.chat_dir_sec_families),
                                count = filteredFamilies.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = false,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                textColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(filteredFamilies, key = { "fam_${it.family.familyId}" }) { summary ->
                            val famId = summary.family.familyId
                            FamilyChatListCard(
                                summary = summary,
                                selectionMode = selectedFamilyIds.isNotEmpty(),
                                isSelected = famId in selectedFamilyIds,
                                onLongClick = { onToggleSelectFamily(famId) },
                                onClick = { onSelectFamily(famId) },
                                onSearchInChat = { onSearchInFamily(famId) },
                                onRequestMute = { onRequestMute(summary) },
                                onTogglePin = { onTogglePin(famId, !summary.userPrefs.pinned) },
                                onToggleReadState = {
                                    onToggleReadState(famId, ChatPolicies.isConversationUnread(summary))
                                },
                                onRequestExport = { onRequestExport(summary) },
                                onToggleManualOpenClosed = { closeNow ->
                                    onToggleManualOpenClosed(famId, closeNow)
                                },
                                onToggleArchive = { onToggleArchive(famId, !summary.userPrefs.archived) },
                                onRequestClearChat = { onRequestClearChat(summary) }
                            )
                        }
                    }

                    item(key = "sec_messages") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = if (filteredFamilies.isNotEmpty()) 6.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.chat_dir_sec_messages),
                                count = messageSearchHits.size,
                                tone = CounterBadgeTone.CHAT,
                                size = CounterBadgeSize.COMPACT,
                                showZero = false,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                textColor = MaterialTheme.colorScheme.primary
                            )
                            if (isSearchingMessages) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }
                    }

                    when {
                        q.length < 2 -> {
                            item(key = "msg_hint") {
                                Text(
                                    stringResource(R.string.chat_dir_search_min_chars),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        isSearchingMessages && messageSearchHits.isEmpty() -> {
                            item(key = "msg_loading") {
                                Text(
                                    stringResource(R.string.chat_dir_searching),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        messageSearchHits.isEmpty() && filteredFamilies.isEmpty() -> {
                            item(key = "no_results") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        stringResource(R.string.chat_dir_no_results, searchQuery),
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        messageSearchHits.isEmpty() -> {
                            item(key = "msg_empty") {
                                Text(
                                    stringResource(R.string.chat_dir_no_msg_results, searchQuery),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        else -> {
                            items(messageSearchHits, key = { "hit_${it.familyId}_${it.message.messageId}" }) { hit ->
                                GlobalSearchMessageHitCard(
                                    hit = hit,
                                    onClick = { onOpenMessageHit(hit.familyId, hit.message.messageId) }
                                )
                            }
                        }
                    }

                    if (q.length >= 2 && hasMoreOlderMessages) {
                        item(key = "load_older_search") {
                            OutlinedButton(
                                onClick = onLoadMoreOlderSearch,
                                enabled = !isSearchingMessages,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(if (isSearchingMessages) R.string.chat_dir_searching_short else R.string.chat_dir_search_older),
                                    icon = Icons.Default.History,
                                    iconSize = 16.dp
                                )
                            }
                        }
                    }
                }
            }

            filteredFamilies.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(
                            if (!viewingArchived && archivedSummaries.isNotEmpty()) R.string.chat_dir_all_archived
                            else R.string.chat_dir_empty_view
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            isGridView -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 165.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    gridItems(filteredFamilies, key = { it.family.familyId }) { summary ->
                        val famId = summary.family.familyId
                        FamilyChatGridCard(
                            summary = summary,
                            selectionMode = selectedFamilyIds.isNotEmpty(),
                            isSelected = famId in selectedFamilyIds,
                            onLongClick = { onToggleSelectFamily(famId) },
                            onClick = { onSelectFamily(famId) },
                            onSearchInChat = { onSearchInFamily(famId) },
                            onRequestMute = { onRequestMute(summary) },
                            onTogglePin = { onTogglePin(famId, !summary.userPrefs.pinned) },
                            onToggleReadState = {
                                onToggleReadState(famId, ChatPolicies.isConversationUnread(summary))
                            },
                            onRequestExport = { onRequestExport(summary) },
                            onToggleManualOpenClosed = { closeNow ->
                                onToggleManualOpenClosed(famId, closeNow)
                            },
                            onToggleArchive = { onToggleArchive(famId, !summary.userPrefs.archived) },
                            onRequestClearChat = { onRequestClearChat(summary) }
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredFamilies, key = { it.family.familyId }) { summary ->
                        val famId = summary.family.familyId
                        FamilyChatListCard(
                            summary = summary,
                            selectionMode = selectedFamilyIds.isNotEmpty(),
                            isSelected = famId in selectedFamilyIds,
                            onLongClick = { onToggleSelectFamily(famId) },
                            onClick = { onSelectFamily(famId) },
                            onSearchInChat = { onSearchInFamily(famId) },
                            onRequestMute = { onRequestMute(summary) },
                            onTogglePin = { onTogglePin(famId, !summary.userPrefs.pinned) },
                            onToggleReadState = {
                                onToggleReadState(famId, ChatPolicies.isConversationUnread(summary))
                            },
                            onRequestExport = { onRequestExport(summary) },
                            onToggleManualOpenClosed = { closeNow ->
                                onToggleManualOpenClosed(famId, closeNow)
                            },
                            onToggleArchive = { onToggleArchive(famId, !summary.userPrefs.archived) },
                            onRequestClearChat = { onRequestClearChat(summary) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchMessageHitCard(
    hit: GlobalChatMessageHit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val msg = hit.message
    val dateLabel = formatSearchResultTimestamp(context, msg.createdAt)
    val senderLabel = msg.senderName.ifBlank { msg.senderUsername.ifBlank { stringResource(R.string.chat_member_fallback) } }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = hit.familyName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hit.isArchived) {
                        Surface(shape = RoundedCornerShape(5.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                stringResource(R.string.chat_badge_archived),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (dateLabel.isNotBlank()) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = senderLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = hit.snippet.ifBlank {
                    if (ChatPolicies.isSystemEvent(msg)) {
                        com.feliz.medfamilia.util.ChatSystemEventPolicy.resolveLocalizedText(context, msg)
                    } else {
                        ChatPolicies.formatTypePreview(context, msg.type, msg.mediaTitle)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ConversationCardOverflowMenu(
    expanded: Boolean,
    summary: FamilyChatThreadSummary,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onSearchInChat: () -> Unit,
    onRequestMute: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReadState: () -> Unit,
    onRequestExport: () -> Unit,
    onToggleManualOpenClosed: (closeNow: Boolean) -> Unit,
    onToggleArchive: () -> Unit,
    onRequestClearChat: () -> Unit
) {
    val isMuted = ChatPolicies.isMuted(summary.userPrefs)
    val isPinned = summary.userPrefs.pinned
    val isUnread = ChatPolicies.isConversationUnread(summary)
    val scheduleEval = remember(summary.config) { ChatScheduleEvaluator.evaluate(summary.config) }
    val showManualOpenClose = summary.isAdmin && !summary.config.autoScheduleEnabled

    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_menu_open_chat)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
            onClick = { onDismiss(); onOpenChat() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_menu_search_in_chat)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            onClick = { onDismiss(); onSearchInChat() }
        )
        if (showManualOpenClose) {
            DropdownMenuItem(
                text = { Text(stringResource(if (scheduleEval.isOpen) R.string.chat_menu_close_chat else R.string.chat_menu_reopen_chat)) },
                leadingIcon = {
                    Icon(
                        if (scheduleEval.isOpen) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null
                    )
                },
                onClick = { onDismiss(); onToggleManualOpenClosed(scheduleEval.isOpen) }
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(if (isMuted) R.string.chat_menu_unmute_chat else R.string.chat_menu_mute_chat)) },
            leadingIcon = {
                Icon(
                    if (isMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    contentDescription = null
                )
            },
            onClick = { onDismiss(); onRequestMute() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(if (isPinned) R.string.chat_menu_unpin_chat else R.string.chat_menu_pin_chat)) },
            leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
            onClick = { onDismiss(); onTogglePin() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(if (isUnread) R.string.chat_menu_mark_read else R.string.chat_menu_mark_unread)) },
            leadingIcon = {
                Icon(
                    if (isUnread) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                    contentDescription = null
                )
            },
            onClick = { onDismiss(); onToggleReadState() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_menu_export)) },
            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
            onClick = { onDismiss(); onRequestExport() }
        )
        DropdownMenuItem(
            text = { Text(stringResource(if (summary.userPrefs.archived) R.string.chat_menu_unarchive else R.string.chat_menu_archive)) },
            leadingIcon = {
                Icon(
                    if (summary.userPrefs.archived) Icons.Default.Unarchive else Icons.Default.Archive,
                    contentDescription = null
                )
            },
            onClick = { onDismiss(); onToggleArchive() }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_clear_confirm), color = MaterialTheme.colorScheme.error) },
            leadingIcon = {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            onClick = { onDismiss(); onRequestClearChat() }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun FamilyChatListCard(
    summary: FamilyChatThreadSummary,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit,
    onSearchInChat: () -> Unit,
    onRequestMute: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReadState: () -> Unit,
    onRequestExport: () -> Unit,
    onToggleManualOpenClosed: (closeNow: Boolean) -> Unit,
    onToggleArchive: () -> Unit,
    onRequestClearChat: () -> Unit
) {
    val context = LocalContext.current
    val previewLine = buildConversationPreviewLine(context, summary)
    val timeLabel = formatDirectoryTimestamp(context, summary.lastMessageAt)
    val isUnread = ChatPolicies.isConversationUnread(summary)
    var showCardMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        ),
        border = when {
            isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
            isUnread -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            else -> BorderStroke(0.8.dp, MedTheme.colors.cardBorder)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box {
                ChatMediaPreview(
                    url = summary.config.photoUrl.ifBlank { "preset://ic_logo" },
                    contentDescription = stringResource(R.string.chat_photo_cd),
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                if (isSelected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = stringResource(R.string.chat_selected_cd),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(1.dp)
                        )
                    }
                } else if (isUnread) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(MedTheme.colors.success)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // Línea 1: Nombre y hora (+ menú de opciones cuando no está en selección)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (summary.userPrefs.pinned) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = stringResource(R.string.chat_pinned_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = summary.family.name.ifBlank { stringResource(R.string.chat_family_word) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (summary.userPrefs.archived) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.chat_badge_archived),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUnread) MedTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (!selectionMode) {
                        Box {
                            IconButton(onClick = { showCardMenu = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_card_options_cd), modifier = Modifier.size(18.dp))
                            }
                            ConversationCardOverflowMenu(
                                expanded = showCardMenu,
                                summary = summary,
                                onDismiss = { showCardMenu = false },
                                onOpenChat = onClick,
                                onSearchInChat = onSearchInChat,
                                onRequestMute = onRequestMute,
                                onTogglePin = onTogglePin,
                                onToggleReadState = onToggleReadState,
                                onRequestExport = onRequestExport,
                                onToggleManualOpenClosed = onToggleManualOpenClosed,
                                onToggleArchive = onToggleArchive,
                                onRequestClearChat = onRequestClearChat
                            )
                        }
                    }
                }

                // Línea 2: Último mensaje o indicador de escritura + badge de no leídos
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (summary.typingSummary.isAnyoneTyping) {
                        DirectoryTypingIndicatorText(
                            typingSummary = summary.typingSummary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = previewLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (summary.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        CircularCounterBadge(
                            count = summary.unreadCount,
                            tone = CounterBadgeTone.CHAT,
                            size = CounterBadgeSize.COMPACT
                        )
                    } else if (summary.userPrefs.markedUnread) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MedTheme.colors.success)
                        )
                    }
                }

                // Línea 3: Integrantes, "en línea" y estado "Chat abierto" con FlowRow (sin recortar)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    val memberLabel = pluralStringResource(R.plurals.chat_members_count, summary.membersCount, summary.membersCount)
                    Text(
                        text = memberLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                    FamilyDirectoryIndicatorRow(summary = summary)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FamilyChatGridCard(
    summary: FamilyChatThreadSummary,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit,
    onSearchInChat: () -> Unit,
    onRequestMute: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReadState: () -> Unit,
    onRequestExport: () -> Unit,
    onToggleManualOpenClosed: (closeNow: Boolean) -> Unit,
    onToggleArchive: () -> Unit,
    onRequestClearChat: () -> Unit
) {
    val context = LocalContext.current
    val previewLine = buildConversationPreviewLine(context, summary)
    val isUnread = ChatPolicies.isConversationUnread(summary)
    var showCardMenu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        ),
        border = when {
            isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
            isUnread -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            else -> BorderStroke(0.8.dp, MedTheme.colors.cardBorder)
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ChatMediaPreview(
                    url = summary.config.photoUrl.ifBlank { "preset://ic_logo" },
                    contentDescription = stringResource(R.string.chat_photo_cd),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summary.unreadCount > 0) {
                        CircularCounterBadge(
                            count = summary.unreadCount,
                            tone = CounterBadgeTone.CHAT,
                            size = CounterBadgeSize.STANDARD
                        )
                    } else if (summary.userPrefs.markedUnread) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(MedTheme.colors.success)
                        )
                    }
                    Box {
                        IconButton(onClick = { showCardMenu = true }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_options_cd), modifier = Modifier.size(18.dp))
                        }
                        ConversationCardOverflowMenu(
                            expanded = showCardMenu,
                            summary = summary,
                            onDismiss = { showCardMenu = false },
                            onOpenChat = onClick,
                            onSearchInChat = onSearchInChat,
                            onRequestMute = onRequestMute,
                            onTogglePin = onTogglePin,
                            onToggleReadState = onToggleReadState,
                            onRequestExport = onRequestExport,
                            onToggleManualOpenClosed = onToggleManualOpenClosed,
                            onToggleArchive = onToggleArchive,
                            onRequestClearChat = onRequestClearChat
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (summary.userPrefs.pinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringResource(R.string.chat_pinned_cd),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = summary.family.name.ifBlank { stringResource(R.string.chat_family_word) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (summary.userPrefs.archived) {
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(stringResource(R.string.chat_badge_archived), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            val gridEval = remember(summary.config) { ChatScheduleEvaluator.evaluate(summary.config) }
            if (gridEval.autoScheduleEnabled || !gridEval.isOpen) {
                ChatStatusBadge(isOpen = gridEval.isOpen, compact = true)
            }
            Text(
                text = "${pluralStringResource(R.plurals.chat_members_count, summary.membersCount, summary.membersCount)} · ${ChatPolicies.localizeProfileLabelText(context, summary.myProfileLabel, summary.myProfile)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            FamilyDirectoryIndicatorRow(summary = summary)
            if (summary.typingSummary.isAnyoneTyping) {
                DirectoryTypingIndicatorText(
                    typingSummary = summary.typingSummary,
                    maxLines = 2
                )
            } else {
                Text(
                    text = previewLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamilyDirectoryIndicatorRow(
    summary: FamilyChatThreadSummary
) {
    val isMuted = ChatPolicies.isMuted(summary.userPrefs)
    val isTemporaryChat = summary.config.disappearingDurationSeconds > 0L
    val dirEval = remember(summary.config) { ChatScheduleEvaluator.evaluate(summary.config) }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        FamilyDirectoryPresenceBadge(onlineCount = summary.onlineMembersCount)
        if (dirEval.autoScheduleEnabled || !dirEval.isOpen) {
            ChatStatusBadge(isOpen = dirEval.isOpen, compact = true)
        }
        if (summary.unreadDirectMentionsCount > 0) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                LabelWithCounterBadge(
                    label = "@",
                    count = if (summary.unreadDirectMentionsCount > 1) summary.unreadDirectMentionsCount else 0,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    showZero = false,
                    textStyle = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    textColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        if (summary.unreadAllMentionsCount > 0) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MedTheme.colors.warningContainer,
                border = BorderStroke(1.dp, MedTheme.colors.warning.copy(alpha = 0.55f))
            ) {
                LabelWithCounterBadge(
                    label = "@all",
                    count = if (summary.unreadAllMentionsCount > 1) summary.unreadAllMentionsCount else 0,
                    tone = CounterBadgeTone.WARNING,
                    size = CounterBadgeSize.COMPACT,
                    showZero = false,
                    textStyle = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    textColor = MedTheme.colors.onWarningContainer,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        if (isTemporaryChat) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = stringResource(R.string.chat_temp_cd),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
        if (isMuted) {
            Icon(
                imageVector = Icons.Default.NotificationsOff,
                contentDescription = stringResource(R.string.chat_muted_cd),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (summary.config.adminOnly) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = stringResource(R.string.chat_admin_only_cd),
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

private fun buildConversationPreviewLine(context: android.content.Context, summary: FamilyChatThreadSummary): String {
    val localizedText = ChatPolicies.localizeStoredPreview(
        context = context,
        rawText = summary.lastMessageText,
        typeName = summary.lastMessageType,
        mediaTitle = summary.lastMessageMediaTitle,
        systemMessage = summary.lastMessageSystemMessage
    )
    if (!summary.canParticipate) {
        return context.getString(
            R.string.chat_preview_readonly,
            localizedText.ifBlank { context.getString(R.string.chat_preview_tap_open) }
        )
    }
    if (localizedText.isBlank()) {
        return context.getString(R.string.chat_preview_empty)
    }
    if (summary.lastMessageType.equals(ChatMessageType.SYSTEM.name, ignoreCase = true)) {
        return localizedText
    }
    val sender = summary.lastMessageSenderName.trim()
    return if (sender.isNotBlank()) "$sender: $localizedText" else localizedText
}

private fun formatDirectoryTimestamp(context: android.content.Context, epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return try {
        val locale = AppLocaleManager.activeLocale()
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val msgDate = zdt.toLocalDate()
        val today = LocalDate.now(zone)
        when {
            msgDate == today -> ChatPolicies.formatMessageTime(context, epochMillis, zone)
            msgDate == today.minusDays(1) -> context.getString(R.string.chat_yesterday)
            else -> zdt.format(DateTimeFormatter.ofPattern("dd/MM", locale))
        }
    } catch (_: Exception) {
        ""
    }
}

@StringRes
private fun chatManualOverrideLabelRes(mode: ChatManualOverrideMode): Int = when (mode) {
    ChatManualOverrideMode.NONE -> R.string.chat_override_none
    ChatManualOverrideMode.MANUAL_OPEN -> R.string.chat_override_manual_open
    ChatManualOverrideMode.MANUAL_CLOSED -> R.string.chat_override_manual_closed
    ChatManualOverrideMode.OPEN_EXTRA -> R.string.chat_override_open_extra
    ChatManualOverrideMode.CLOSED_EXTRA -> R.string.chat_override_closed_extra
}

private enum class ChatOverflowCategory(@param:StringRes val titleRes: Int) {
    MESSAGES(R.string.chat_cat_messages),
    FILES_MEDIA(R.string.chat_cat_files_media),
    FAMILY_PARTICIPANTS(R.string.chat_cat_family_participants),
    CHAT_ADMIN(R.string.chat_cat_admin)
}

@Composable
private fun ChatOverflowCategoryRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeCount: Int,
    badgeTone: CounterBadgeTone,
    showZeroBadge: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showZeroBadge || badgeCount > 0) {
                    CircularCounterBadge(
                        count = badgeCount,
                        tone = badgeTone,
                        size = CounterBadgeSize.COMPACT,
                        showZero = showZeroBadge
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        onClick = onClick
    )
}

@Composable
private fun ChatOverflowSubmenuHeader(
    title: String,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(onClick = onBack)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.chat_menu_back_main_cd),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = MedTheme.colors.subtleDivider)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun PopupBackCallbackEffect(onBack: () -> Unit) {
    val view = LocalView.current
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(view) {
        val dispatcher = view.findOnBackInvokedDispatcher()
        val callback = OnBackInvokedCallback { currentOnBack() }
        dispatcher?.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            callback
        )
        onDispose {
            dispatcher?.unregisterOnBackInvokedCallback(callback)
        }
    }
}

private fun formatSearchResultTimestamp(context: android.content.Context, epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return try {
        val locale = AppLocaleManager.activeLocale()
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val msgDate = zdt.toLocalDate()
        val today = LocalDate.now(zone)
        val timeText = ChatPolicies.formatMessageTime(context, epochMillis, zone)
        when {
            msgDate == today -> context.getString(R.string.chat_today_time_fmt, timeText)
            msgDate == today.minusDays(1) -> context.getString(R.string.chat_yesterday_time_fmt, timeText)
            msgDate.year == today.year -> "${zdt.format(DateTimeFormatter.ofPattern("dd/MM", locale))} $timeText"
            else -> "${zdt.format(DateTimeFormatter.ofPattern("dd/MM/yy", locale))} $timeText"
        }
    } catch (_: Exception) {
        ""
    }
}

private data class ChatScrollAnchor(
    val messageId: String = "",
    val offset: Int = 0,
    val wasAtBottom: Boolean = true,
    val lastSeenCreatedAt: Long = 0L
)

private fun chatScrollPrefsName(uid: String): String =
    "medfamily_chat_scroll_anchors_${uid.replace(Regex("[^A-Za-z0-9_-]"), "_")}"

private fun saveChatScrollAnchor(
    context: android.content.Context,
    uid: String,
    familyId: String,
    anchor: ChatScrollAnchor
) {
    if (uid.isBlank() || familyId.isBlank()) return
    runCatching {
        val raw = "${anchor.messageId}|${anchor.offset}|${anchor.wasAtBottom}|${anchor.lastSeenCreatedAt}"
        context.getSharedPreferences(chatScrollPrefsName(uid), android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(familyId, raw)
            .apply()
    }
}

private fun loadChatScrollAnchor(
    context: android.content.Context,
    uid: String,
    familyId: String
): ChatScrollAnchor? {
    if (uid.isBlank() || familyId.isBlank()) return null
    return runCatching {
        val raw = context.getSharedPreferences(chatScrollPrefsName(uid), android.content.Context.MODE_PRIVATE)
            .getString(familyId, null) ?: return null
        val parts = raw.split("|")
        if (parts.size < 4) return null
        ChatScrollAnchor(
            messageId = parts[0],
            offset = parts[1].toIntOrNull() ?: 0,
            wasAtBottom = parts[2].toBooleanStrictOrNull() ?: true,
            lastSeenCreatedAt = parts[3].toLongOrNull() ?: 0L
        )
    }.getOrNull()
}
