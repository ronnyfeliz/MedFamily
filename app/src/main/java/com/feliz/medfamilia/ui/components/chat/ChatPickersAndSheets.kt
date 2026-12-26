package com.feliz.medfamilia.ui.components.chat

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.emoji2.emojipicker.EmojiPickerView
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPack
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.ChatPollOption
import com.feliz.medfamilia.data.model.ChatUserPrefs
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MessageReadStatus
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.ScheduledChatMessage
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.rememberChatUnsavedChangesGuard
import com.feliz.medfamilia.util.ChatSettingsDraft
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.help.ContextualHelpHeaderRow
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedBrandBlue
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatEmojiCatalog
import com.feliz.medfamilia.util.ChatMediaLibraryPolicy
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatUrlValidator
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MediaLibraryFilterSection
import com.feliz.medfamilia.util.MediaPickerCategory
import com.feliz.medfamilia.util.MediaSearchErrorKind
import com.feliz.medfamilia.util.MediaSearchException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable
fun EmojiPickerDialog(
    title: String = "",
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedTitle = title.ifBlank { stringResource(R.string.chat_ep_title_default) }
    val isDark = MedTheme.isDark
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()
    val headerTextArgb = MaterialTheme.colorScheme.primary.toArgb()
    val headerBgArgb = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.52f else 0.6f).toArgb()
    val emptyTextArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val emptyBgArgb = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.42f).toArgb()
    var searchQuery by remember { mutableStateOf("") }
    // 0 = Todos (Unicode Emoji 16.0 completo), 1 = Recientes, 2 = Favoritos
    var activeTab by remember { mutableIntStateOf(0) }
    var recents by remember { mutableStateOf(ChatEmojiCatalog.getRecents(context)) }
    var favorites by remember { mutableStateOf(ChatEmojiCatalog.getFavorites(context)) }
    var lastPickedEmoji by remember { mutableStateOf<String?>(null) }

    val searchResults = remember(searchQuery, activeTab, recents, favorites) {
        when {
            searchQuery.isNotBlank() -> ChatEmojiCatalog.search(searchQuery, "Caras y emociones", recents, favorites)
            activeTab == 1 -> ChatEmojiCatalog.search("", "Recientes", recents, favorites)
            activeTab == 2 -> ChatEmojiCatalog.search("", "Favoritos", recents, favorites)
            else -> emptyList()
        }
    }

    fun pickEmoji(unicode: String) {
        ChatEmojiCatalog.recordRecent(context, unicode)
        recents = ChatEmojiCatalog.getRecents(context)
        lastPickedEmoji = unicode
        onSelectEmoji(unicode)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 420.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = resolvedTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.chat_ep_search_ph),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp, max = 56.dp),
                    shape = RoundedCornerShape(14.dp)
                )

                if (searchQuery.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val tabs = listOf(
                            Triple(0, stringResource(R.string.chat_ep_tab_unicode), 0 to CounterBadgeTone.PRIMARY),
                            Triple(1, stringResource(R.string.chat_ep_tab_recent), recents.size to CounterBadgeTone.PRIMARY),
                            Triple(2, stringResource(R.string.chat_ep_tab_favorites), favorites.size to CounterBadgeTone.WARNING)
                        )
                        tabs.forEach { (idx, label, countAndTone) ->
                            val selected = activeTab == idx
                            val (count, badgeTone) = countAndTone
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                },
                                border = if (selected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { activeTab = idx }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (idx != 0) {
                                        com.feliz.medfamilia.ui.components.CircularCounterBadge(
                                            count = count,
                                            tone = if (selected) badgeTone else CounterBadgeTone.NEUTRAL,
                                            size = CounterBadgeSize.COMPACT,
                                            showZero = true
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (searchQuery.isBlank() && activeTab == 0) {
                    // Catálogo Unicode Emoji completo (AndroidX EmojiPickerView)
                    // con encabezados y mensajes en español estilizados según MedTheme (claro/oscuro).
                    key(isDark) {
                        AndroidView(
                            factory = { viewCtx ->
                                val density = viewCtx.resources.displayMetrics.density
                                val themedCtx = android.view.ContextThemeWrapper(
                                    viewCtx,
                                    if (isDark) android.R.style.Theme_Material_NoActionBar
                                    else android.R.style.Theme_Material_Light_NoActionBar
                                )
                                fun styleBodyChild(child: android.view.View) {
                                    val catTitle = child.findViewById<android.widget.TextView>(
                                        androidx.emoji2.emojipicker.R.id.category_name
                                    )
                                    if (catTitle != null) {
                                        catTitle.isAllCaps = false
                                        catTitle.letterSpacing = 0.01f
                                        catTitle.setTextColor(headerTextArgb)
                                        catTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                                        catTitle.setTypeface(catTitle.typeface, android.graphics.Typeface.BOLD)
                                        catTitle.background = android.graphics.drawable.GradientDrawable().apply {
                                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                                            cornerRadius = 8f * density
                                            setColor(headerBgArgb)
                                        }
                                    }
                                    val emptyView = child.findViewById<android.widget.TextView>(
                                        androidx.emoji2.emojipicker.R.id.emoji_picker_empty_category_view
                                    )
                                    if (emptyView != null) {
                                        emptyView.setTextColor(emptyTextArgb)
                                        emptyView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                                        emptyView.gravity = android.view.Gravity.CENTER
                                        emptyView.background = android.graphics.drawable.GradientDrawable().apply {
                                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                                            cornerRadius = 12f * density
                                            setColor(emptyBgArgb)
                                        }
                                    }
                                }
                                EmojiPickerView(themedCtx).apply {
                                    emojiGridColumns = 8
                                    setBackgroundColor(surfaceArgb)
                                    setOnEmojiPickedListener { emojiViewItem ->
                                        pickEmoji(emojiViewItem.emoji)
                                    }
                                    val bodyVg = findViewById<android.view.ViewGroup>(
                                        androidx.emoji2.emojipicker.R.id.emoji_picker_body
                                    )
                                    bodyVg?.setOnHierarchyChangeListener(
                                        object : android.view.ViewGroup.OnHierarchyChangeListener {
                                            override fun onChildViewAdded(parent: android.view.View?, child: android.view.View?) {
                                                if (child != null) styleBodyChild(child)
                                            }
                                            override fun onChildViewRemoved(parent: android.view.View?, child: android.view.View?) = Unit
                                        }
                                    )
                                    bodyVg?.post {
                                        for (i in 0 until bodyVg.childCount) {
                                            styleBodyChild(bodyVg.getChildAt(i))
                                        }
                                    }
                                }
                            },
                            update = { picker ->
                                picker.setBackgroundColor(surfaceArgb)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    lastPickedEmoji?.let { picked ->
                        val isFav = picked in favorites
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.chat_ep_last_fmt, picked),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                TextButton(
                                    onClick = { favorites = ChatEmojiCatalog.toggleFavorite(context, picked) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isFav) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(if (isFav) R.string.chat_ep_in_favorites else R.string.chat_ep_add_favorites),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (searchResults.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 300.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = when {
                                            searchQuery.isNotBlank() -> MaterialTheme.colorScheme.secondaryContainer
                                            activeTab == 2 -> MedTheme.colors.warningContainer
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = when {
                                                    searchQuery.isNotBlank() -> Icons.Default.SearchOff
                                                    activeTab == 2 -> Icons.Default.StarBorder
                                                    else -> Icons.Default.History
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    searchQuery.isNotBlank() -> MaterialTheme.colorScheme.onSecondaryContainer
                                                    activeTab == 2 -> MedTheme.colors.warning
                                                    else -> MaterialTheme.colorScheme.primary
                                                },
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            searchQuery.isNotBlank() -> stringResource(R.string.chat_ep_no_results)
                                            activeTab == 2 -> stringResource(R.string.chat_ep_no_favs)
                                            else -> stringResource(R.string.chat_ep_no_recents)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            searchQuery.isNotBlank() -> stringResource(R.string.chat_ep_no_results_fmt, searchQuery.trim())
                                            activeTab == 2 -> stringResource(R.string.chat_ep_no_favs_msg)
                                            else -> stringResource(R.string.chat_ep_no_recents_msg)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 52.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(searchResults, key = { "${it.category}_${it.unicode}" }) { entry ->
                                val isFav = entry.unicode in favorites
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                        .clickable { pickEmoji(entry.unicode) }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(entry.unicode, fontSize = 24.sp)
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                            contentDescription = stringResource(if (isFav) R.string.chat_pack_fav_remove else R.string.chat_pack_fav_add),
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { favorites = ChatEmojiCatalog.toggleFavorite(context, entry.unicode) },
                                            tint = if (isFav) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (searchQuery.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.chat_ep_unicode_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaPickerDialog(
    mediaPrefs: ChatMediaPreferences = ChatMediaPreferences(),
    chatMessages: List<ChatMessage> = emptyList(),
    onToggleFavorite: (ChatMediaItem) -> Unit = {},
    onCreatePack: (category: MediaPickerCategory, name: String, initialItem: ChatMediaItem?, onResult: (Result<ChatMediaPack>) -> Unit) -> Unit = { _, _, _, _ -> },
    onRenamePack: (packId: String, newName: String, onResult: (Result<ChatMediaPack>) -> Unit) -> Unit = { _, _, _ -> },
    onDeletePack: (packId: String) -> Unit = {},
    onSetItemPacks: (item: ChatMediaItem, selectedPackIds: Set<String>, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onAddItemToPack: (packId: String, item: ChatMediaItem, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRemoveItemFromPack: (packId: String, itemUrl: String) -> Unit = { _, _ -> },
    onJumpToMessage: (String) -> Unit = {},
    onSendMedia: (type: ChatMessageType, url: String, thumbUrl: String, title: String, caption: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categories = MediaPickerCategory.entries
    var selectedCategory by remember { mutableStateOf(MediaPickerCategory.GIFS) }
    var selectedSection by remember { mutableStateOf(MediaLibraryFilterSection.ALL) }
    var activePackId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(1) }
    var hasMoreOnline by remember { mutableStateOf(false) }
    var activeProviderName by remember { mutableStateOf("") }
    var loadedCategory by remember { mutableStateOf<MediaPickerCategory?>(null) }
    var loadedQuery by remember { mutableStateOf<String?>(null) }
    var activeSearchError by remember { mutableStateOf<MediaSearchErrorKind?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }
    var searchRequestSeq by remember { mutableStateOf(0) }
    var onlineResults by remember { mutableStateOf<List<ChatMediaItem>>(emptyList()) }
    var pastedUrl by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var previewItem by remember { mutableStateOf<ChatMediaItem?>(null) }
    var actionMenuItem by remember { mutableStateOf<ChatMediaItem?>(null) }
    var addToPackTarget by remember { mutableStateOf<ChatMediaItem?>(null) }
    var showCreatePackDialog by remember { mutableStateOf(false) }
    var renamePackTarget by remember { mutableStateOf<ChatMediaPack?>(null) }
    var deletePackTarget by remember { mutableStateOf<ChatMediaPack?>(null) }
    var addItemsPackTarget by remember { mutableStateOf<ChatMediaPack?>(null) }
    var playingVideoPreview by remember { mutableStateOf<OnlineVideoPreview?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun executeRemoteSearch(
        targetCategory: MediaPickerCategory,
        rawQuery: String,
        page: Int = 1,
        append: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        if (targetCategory == MediaPickerCategory.HTTP) {
            activeSearchJob?.cancel()
            isLoading = false
            isLoadingMore = false
            onlineResults = emptyList()
            hasMoreOnline = false
            activeSearchError = null
            loadedCategory = targetCategory
            loadedQuery = rawQuery.trim()
            return
        }
        if (!append) {
            activeSearchJob?.cancel()
        }
        val reqSeq = ++searchRequestSeq
        val trimmed = rawQuery.trim()
        activeSearchJob = scope.launch {
            if (append) {
                isLoadingMore = true
            } else {
                isLoading = true
                errorMsg = null
                activeSearchError = null
            }
            val result = ChatMediaService.searchMediaPage(
                category = targetCategory,
                query = trimmed,
                page = page,
                forceRefresh = forceRefresh
            )
            if (reqSeq != searchRequestSeq) return@launch
            result.onSuccess { pageRes ->
                loadedCategory = targetCategory
                loadedQuery = trimmed
                currentPage = pageRes.page
                hasMoreOnline = pageRes.hasMore
                activeProviderName = pageRes.providerName
                activeSearchError = null
                onlineResults = if (append) {
                    (onlineResults + pageRes.items).distinctBy { it.url }
                } else {
                    pageRes.items
                }
            }.onFailure { err ->
                loadedCategory = targetCategory
                loadedQuery = trimmed
                val typed = err as? MediaSearchException
                activeSearchError = typed?.kind ?: MediaSearchErrorKind.PROVIDER_ERROR
                errorMsg = err.message ?: context.getString(R.string.chat_mpick_search_err_fmt, context.getString(targetCategory.labelRes()))
                if (!append) {
                    onlineResults = emptyList()
                    hasMoreOnline = false
                }
            }
            isLoading = false
            isLoadingMore = false
        }
    }

    fun openVideoPlayback(item: ChatMediaItem) {
        val parsed = ChatVideoLinkParser.parseVideoUrl(item.url)
        if (parsed != null) {
            playingVideoPreview = parsed.copy(
                title = item.title.ifBlank { parsed.title },
                thumbnailUrl = item.thumbnailUrl.ifBlank { parsed.thumbnailUrl },
                sourceMessageId = item.sourceMessageId
            )
        } else {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: context.getString(R.string.chat_mpick_open_vid_err), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(previewItem?.url) {
        val current = previewItem ?: return@LaunchedEffect
        if (current.kind == ChatMessageType.VIDEO && current.thumbnailUrl.isBlank()) {
            val parsed = ChatVideoLinkParser.parseVideoUrl(current.url) ?: return@LaunchedEffect
            val resolved = ChatMediaService.resolveOnlineVideoMetadata(parsed)
            if (previewItem?.url == current.url &&
                (resolved.thumbnailUrl.isNotBlank() || resolved.title.isNotBlank())
            ) {
                previewItem = current.copy(
                    title = if (current.title.isBlank() || current.title == parsed.title) {
                        resolved.title.ifBlank { current.title }
                    } else {
                        current.title
                    },
                    thumbnailUrl = resolved.thumbnailUrl.ifBlank { current.thumbnailUrl }
                )
            }
        }
    }

    LaunchedEffect(selectedCategory, selectedSection, searchQuery) {
        if (selectedCategory != loadedCategory) {
            errorMsg = null
            activeSearchError = null
            onlineResults = emptyList()
            currentPage = 1
            hasMoreOnline = false
        }
        if (selectedSection != MediaLibraryFilterSection.ALL || selectedCategory == MediaPickerCategory.HTTP) {
            return@LaunchedEffect
        }
        val normalized = searchQuery.trim()
        if (normalized.isNotEmpty() && selectedCategory == loadedCategory) {
            delay(450L)
        }
        if (loadedCategory != selectedCategory || loadedQuery != normalized) {
            executeRemoteSearch(
                targetCategory = selectedCategory,
                rawQuery = normalized,
                page = 1,
                append = false,
                forceRefresh = false
            )
        }
    }

    val chatCategoryItems = remember(chatMessages, selectedCategory) {
        ChatMediaLibraryPolicy.extractChatItemsForCategory(chatMessages, selectedCategory)
    }
    val recentCategoryItems = remember(mediaPrefs.recents, selectedCategory, searchQuery) {
        ChatMediaLibraryPolicy.filterCategoryItems(
            items = mediaPrefs.recents,
            category = selectedCategory,
            query = searchQuery,
            sortRecentsDesc = true,
            applyQueryFilter = true
        )
    }
    val favoriteCategoryItems = remember(mediaPrefs.favorites, selectedCategory, searchQuery) {
        ChatMediaLibraryPolicy.filterCategoryItems(
            items = mediaPrefs.favorites,
            category = selectedCategory,
            query = searchQuery,
            sortRecentsDesc = false,
            applyQueryFilter = true
        )
    }

    val filteredLocalAllItems = remember(selectedCategory, chatCategoryItems, searchQuery) {
        val localBase = when (selectedCategory) {
            MediaPickerCategory.IMAGES -> chatCategoryItems + ChatMediaService.builtInChatPhotos
            MediaPickerCategory.VIDEOS,
            MediaPickerCategory.GIFS,
            MediaPickerCategory.STICKERS,
            MediaPickerCategory.HTTP -> chatCategoryItems
        }
        ChatMediaLibraryPolicy.filterCategoryItems(
            items = localBase,
            category = selectedCategory,
            query = searchQuery,
            sortRecentsDesc = false,
            applyQueryFilter = true
        )
    }

    val allCategoryItems = remember(selectedCategory, filteredLocalAllItems, onlineResults) {
        val merged = when (selectedCategory) {
            MediaPickerCategory.HTTP -> filteredLocalAllItems
            MediaPickerCategory.STICKERS -> onlineResults + filteredLocalAllItems
            else -> filteredLocalAllItems + onlineResults
        }
        // Importante: no filtrar onlineResults por coincidencia literal de título/URL para no perder resultados válidos ES/EN
        ChatMediaLibraryPolicy.filterCategoryItems(
            items = merged,
            category = selectedCategory,
            query = "",
            sortRecentsDesc = false,
            applyQueryFilter = false
        )
    }

    val categoryPacks = remember(mediaPrefs.packs, selectedCategory) {
        ChatMediaLibraryPolicy.packsForCategory(mediaPrefs, selectedCategory)
    }
    val filteredCategoryPacks = remember(categoryPacks, searchQuery) {
        val q = ChatMediaLibraryPolicy.normalizeSearchText(searchQuery)
        if (q.isEmpty()) categoryPacks
        else categoryPacks.filter {
            ChatMediaLibraryPolicy.normalizeSearchText(it.name).contains(q)
        }
    }
    val activePack = remember(categoryPacks, activePackId) {
        activePackId?.let { id -> categoryPacks.firstOrNull { it.packId == id } }
    }
    LaunchedEffect(activePackId, categoryPacks) {
        if (activePackId != null && activePack == null) {
            activePackId = null
        }
    }

    val displayedItems = remember(selectedSection, allCategoryItems, recentCategoryItems, favoriteCategoryItems) {
        when (selectedSection) {
            MediaLibraryFilterSection.ALL -> allCategoryItems
            MediaLibraryFilterSection.RECENTS -> recentCategoryItems
            MediaLibraryFilterSection.FAVORITES -> favoriteCategoryItems
            MediaLibraryFilterSection.PACKS -> emptyList()
        }
    }

    if (showCreatePackDialog) {
        PackNameInputDialog(
            title = stringResource(R.string.chat_mpick_create_pack_fmt, stringResource(selectedCategory.labelRes())),
            confirmLabel = stringResource(R.string.chat_pack_create_btn),
            onConfirm = { newName, onError ->
                onCreatePack(selectedCategory, newName, null) { res ->
                    res.onSuccess {
                        showCreatePackDialog = false
                        Toast.makeText(context, context.getString(R.string.chat_mpick_pack_created_fmt, it.name), Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        onError(err.message ?: context.getString(R.string.chat_pack_create_error))
                    }
                }
            },
            onDismiss = { showCreatePackDialog = false }
        )
    }

    renamePackTarget?.let { targetPack ->
        PackNameInputDialog(
            title = stringResource(R.string.chat_mpick_rename_pack_title),
            confirmLabel = stringResource(R.string.action_save),
            initialName = targetPack.name,
            onConfirm = { newName, onError ->
                onRenamePack(targetPack.packId, newName) { res ->
                    res.onSuccess {
                        renamePackTarget = null
                        Toast.makeText(context, context.getString(R.string.chat_mpick_name_updated), Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        onError(err.message ?: context.getString(R.string.chat_mpick_rename_err))
                    }
                }
            },
            onDismiss = { renamePackTarget = null }
        )
    }

    deletePackTarget?.let { targetPack ->
        DeletePackConfirmDialog(
            packName = targetPack.name,
            onConfirm = {
                onDeletePack(targetPack.packId)
                if (activePackId == targetPack.packId) activePackId = null
                deletePackTarget = null
                Toast.makeText(context, context.getString(R.string.chat_mpick_pack_deleted), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { deletePackTarget = null }
        )
    }

    addToPackTarget?.let { targetItem ->
        AddToPackDialog(
            item = targetItem,
            mediaPrefs = mediaPrefs,
            onCreatePackWithItem = { cat, newName, initial, onResult ->
                onCreatePack(cat, newName, initial) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.chat_mpick_added_to_fmt, it.name), Toast.LENGTH_SHORT).show()
                    }
                    onResult(res)
                }
            },
            onSaveMemberships = { target, selectedIds, onResult ->
                onSetItemPacks(target, selectedIds) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.chat_mpick_packs_updated), Toast.LENGTH_SHORT).show()
                    }
                    onResult(res)
                }
            },
            onDismiss = { addToPackTarget = null }
        )
    }

    addItemsPackTarget?.let { targetPack ->
        val livePack = categoryPacks.firstOrNull { it.packId == targetPack.packId } ?: targetPack
        AddItemsToPackDialog(
            pack = livePack,
            category = selectedCategory,
            allCandidates = allCategoryItems,
            recentCandidates = recentCategoryItems,
            favoriteCandidates = favoriteCategoryItems,
            onAddItem = { itemToAdd ->
                onAddItemToPack(livePack.packId, itemToAdd) { res ->
                    res.onSuccess {
                        Toast.makeText(context, context.getString(R.string.chat_mpick_added_to_fmt, livePack.name), Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: context.getString(R.string.chat_mpick_add_err), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRemoveItem = { url ->
                onRemoveItemFromPack(livePack.packId, url)
                Toast.makeText(context, context.getString(R.string.chat_mpick_removed_pack), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { addItemsPackTarget = null }
        )
    }

    actionMenuItem?.let { menuItem ->
        val contextPack = if (selectedSection == MediaLibraryFilterSection.PACKS) activePack else null
        MediaItemActionDialog(
            item = menuItem,
            mediaPrefs = mediaPrefs,
            activePack = contextPack,
            onSend = {
                actionMenuItem = null
                if (menuItem.kind == ChatMessageType.STICKER) {
                    onSendMedia(menuItem.kind, menuItem.url, menuItem.thumbnailUrl, menuItem.title, "")
                    onDismiss()
                } else {
                    previewItem = menuItem
                }
            },
            onToggleFavorite = { onToggleFavorite(menuItem) },
            onOpenAddToPack = { addToPackTarget = menuItem },
            onRemoveFromActivePack = contextPack?.let { p ->
                {
                    onRemoveItemFromPack(p.packId, menuItem.url)
                    actionMenuItem = null
                    Toast.makeText(context, context.getString(R.string.chat_mpick_removed_from_fmt, p.name), Toast.LENGTH_SHORT).show()
                }
            },
            onPlayVideo = if (menuItem.kind == ChatMessageType.VIDEO) {
                { openVideoPlayback(menuItem) }
            } else {
                null
            },
            onJumpToMessage = menuItem.sourceMessageId.takeIf { it.isNotBlank() }?.let { msgId ->
                {
                    actionMenuItem = null
                    onDismiss()
                    onJumpToMessage(msgId)
                }
            },
            onDismiss = { actionMenuItem = null }
        )
    }

    playingVideoPreview?.let { vp ->
        OnlineVideoPlayerDialog(
            preview = vp,
            onJumpToMessage = vp.sourceMessageId.takeIf { it.isNotBlank() }?.let { msgId ->
                {
                    playingVideoPreview = null
                    onDismiss()
                    onJumpToMessage(msgId)
                }
            },
            onDismiss = { playingVideoPreview = null }
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.chat_mpick_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ContextualHelpIcon(
                            topic = HelpTopic.CHAT_MEDIA_LINKS,
                            size = ContextualHelpSize.INLINE
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                }

                // 1. Cinco pestañas principales (desplazamiento horizontal cuando sea necesario)
                ScrollableTabRow(
                    selectedTabIndex = categories.indexOf(selectedCategory),
                    edgePadding = 4.dp
                ) {
                    categories.forEach { category ->
                        val selected = selectedCategory == category
                        Tab(
                            selected = selected,
                            onClick = {
                                selectedCategory = category
                                activePackId = null
                                previewItem = null
                                if (selectedSection == MediaLibraryFilterSection.PACKS && !ChatMediaLibraryPolicy.supportsPacks(category)) {
                                    selectedSection = MediaLibraryFilterSection.ALL
                                }
                                errorMsg = null
                            }
                        ) {
                            Text(
                                text = stringResource(category.labelRes()),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                if (previewItem != null) {
                    val pv = previewItem!!
                    val isStarred = ChatMediaLibraryPolicy.isFavorite(mediaPrefs, pv.url)
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.chat_mpick_preview_src_fmt, pv.source), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onToggleFavorite(pv) }, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        imageVector = if (isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = stringResource(if (isStarred) R.string.chat_pack_fav_remove else R.string.chat_mpick_save_fav_cd),
                                        tint = if (isStarred) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (ChatMediaLibraryPolicy.supportsPacks(ChatMediaLibraryPolicy.categoryFor(pv))) {
                                    IconButton(onClick = { addToPackTarget = pv }, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.FolderSpecial,
                                            contentDescription = stringResource(R.string.chat_pack_add_to_pack),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                TextButton(onClick = { previewItem = null }) {
                                    ActionButtonLabel(stringResource(R.string.chat_mpick_change_btn), Icons.Default.SwapHoriz, iconSize = 16.dp)
                                }
                            }
                            if (pv.kind == ChatMessageType.FILE || pv.kind == ChatMessageType.VIDEO || pv.kind == ChatMessageType.AUDIO) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val previewParsedVideo = remember(pv.url, pv.kind) {
                                            if (pv.kind == ChatMessageType.VIDEO) ChatVideoLinkParser.parseVideoUrl(pv.url) else null
                                        }
                                        if (pv.thumbnailUrl.startsWith("https://", ignoreCase = true)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(150.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(enabled = pv.kind == ChatMessageType.VIDEO) { openVideoPlayback(pv) }
                                            ) {
                                                ChatMediaPreview(
                                                    url = pv.thumbnailUrl,
                                                    contentDescription = pv.title,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                                if (pv.kind == ChatMessageType.VIDEO) {
                                                    Icon(
                                                        Icons.Default.PlayCircle,
                                                        contentDescription = stringResource(R.string.chat_pack_play_video_cd),
                                                        tint = Color.White,
                                                        modifier = Modifier
                                                            .align(Alignment.Center)
                                                            .size(44.dp)
                                                            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                                    )
                                                }
                                            }
                                        } else if (pv.kind == ChatMessageType.VIDEO) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(110.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF0F172A))
                                                    .clickable { openVideoPlayback(pv) }
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayCircle,
                                                    contentDescription = stringResource(R.string.chat_pack_play_video_cd),
                                                    tint = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(44.dp)
                                                        .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color.Black.copy(alpha = 0.55f),
                                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                                ) {
                                                    val badgeText = previewParsedVideo?.formatLabel
                                                        ?: previewParsedVideo?.platform?.displayName
                                                        ?: pv.source
                                                    Text(
                                                        text = badgeText.ifBlank { stringResource(R.string.chat_mpick_video_https) },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                if (pv.kind == ChatMessageType.VIDEO) Icons.Default.PlayCircle else Icons.Default.Description,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(30.dp)
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    pv.title.ifBlank { pv.kind.name },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    stringResource(R.string.chat_mpick_ready_send_fmt, pv.source),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (pv.url.startsWith("https://", ignoreCase = true)) {
                                                    Text(
                                                        pv.url,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (pv.kind == ChatMessageType.VIDEO) {
                                            val supportsInternal = previewParsedVideo != null &&
                                                ChatVideoLinkParser.canPlayInternally(previewParsedVideo)
                                            OutlinedButton(
                                                onClick = { openVideoPlayback(pv) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(if (supportsInternal) R.string.chat_mpick_play_in_chat else R.string.chat_mpick_preview_open_ext))
                                            }
                                        }
                                        if (pv.sourceMessageId.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    onDismiss()
                                                    onJumpToMessage(pv.sourceMessageId)
                                                },
                                                modifier = Modifier.align(Alignment.End)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.chat_pack_jump_chat), Icons.AutoMirrored.Filled.Chat, iconSize = 16.dp)
                                            }
                                        }
                                    }
                                }
                            } else {
                                ChatMediaPreview(
                                    url = pv.url,
                                    contentDescription = pv.title,
                                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            if (pv.kind != ChatMessageType.STICKER) {
                                OutlinedTextField(
                                    value = caption,
                                    onValueChange = { if (it.length <= 250) caption = it },
                                    label = { Text(stringResource(R.string.chat_mpick_caption_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                            Button(
                                onClick = {
                                    onSendMedia(pv.kind, pv.url, pv.thumbnailUrl, pv.title, caption.trim())
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.chat_mpick_send_to_chat), Icons.AutoMirrored.Filled.Send)
                            }
                        }
                    }
                    return@Column
                }

                // 2. Apartados internos: Todos, Recientes, Favoritos y Packs (en Stickers, GIFs, Imágenes y Videos)
                val recentsCount = remember(mediaPrefs.recents, selectedCategory) {
                    ChatMediaLibraryPolicy.filterCategoryItems(mediaPrefs.recents, selectedCategory).size
                }
                val favoritesCount = remember(mediaPrefs.favorites, selectedCategory) {
                    ChatMediaLibraryPolicy.filterCategoryItems(mediaPrefs.favorites, selectedCategory).size
                }
                val packsCount = categoryPacks.size
                val visibleSections = remember(selectedCategory) {
                    ChatMediaLibraryPolicy.sectionsFor(selectedCategory)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    visibleSections.forEach { section ->
                        val isSelected = selectedSection == section
                        val sectionCount = when (section) {
                            MediaLibraryFilterSection.ALL -> 0
                            MediaLibraryFilterSection.RECENTS -> recentsCount
                            MediaLibraryFilterSection.FAVORITES -> favoritesCount
                            MediaLibraryFilterSection.PACKS -> packsCount
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedSection = section
                                if (section != MediaLibraryFilterSection.PACKS) {
                                    activePackId = null
                                }
                                errorMsg = null
                                if (section == MediaLibraryFilterSection.ALL &&
                                    selectedCategory != MediaPickerCategory.HTTP &&
                                    (loadedCategory != selectedCategory || loadedQuery != searchQuery.trim() || activeSearchError != null)
                                ) {
                                    executeRemoteSearch(
                                        targetCategory = selectedCategory,
                                        rawQuery = searchQuery,
                                        page = 1,
                                        append = false,
                                        forceRefresh = activeSearchError != null
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when {
                                        isSelected -> Icons.Default.Check
                                        section == MediaLibraryFilterSection.ALL -> Icons.Default.GridView
                                        section == MediaLibraryFilterSection.RECENTS -> Icons.Default.History
                                        section == MediaLibraryFilterSection.FAVORITES -> Icons.Default.Star
                                        else -> Icons.Default.FolderSpecial
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                LabelWithCounterBadge(
                                    label = stringResource(section.labelRes()),
                                    count = sectionCount,
                                    tone = if (isSelected) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }

                // 3. Búsqueda respetando estrictamente categoría activa + apartado interno activo
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it; errorMsg = null },
                        placeholder = {
                            val hint = when {
                                selectedSection == MediaLibraryFilterSection.PACKS && activePack != null -> stringResource(R.string.chat_mpick_hint_in_pack_fmt, activePack.name)
                                selectedSection == MediaLibraryFilterSection.PACKS -> stringResource(R.string.chat_mpick_hint_packs_fmt, stringResource(selectedCategory.labelRes()))
                                selectedSection == MediaLibraryFilterSection.RECENTS -> stringResource(R.string.chat_mpick_hint_recents_fmt, stringResource(selectedCategory.labelRes()))
                                selectedSection == MediaLibraryFilterSection.FAVORITES -> stringResource(R.string.chat_mpick_hint_favs_fmt, stringResource(selectedCategory.labelRes()))
                                selectedCategory == MediaPickerCategory.GIFS -> stringResource(R.string.chat_mpick_hint_gifs)
                                selectedCategory == MediaPickerCategory.STICKERS -> stringResource(R.string.chat_mpick_hint_stickers)
                                selectedCategory == MediaPickerCategory.IMAGES -> stringResource(R.string.chat_mpick_hint_images)
                                selectedCategory == MediaPickerCategory.VIDEOS -> stringResource(R.string.chat_mpick_hint_videos)
                                else -> stringResource(R.string.chat_mpick_hint_http)
                            }
                            Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    errorMsg = null
                                    if (selectedSection == MediaLibraryFilterSection.ALL && selectedCategory != MediaPickerCategory.HTTP) {
                                        executeRemoteSearch(selectedCategory, "", page = 1, append = false)
                                    }
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (selectedSection == MediaLibraryFilterSection.ALL && selectedCategory != MediaPickerCategory.HTTP) {
                                    executeRemoteSearch(selectedCategory, searchQuery, page = 1, append = false)
                                }
                            }
                        ),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (selectedSection == MediaLibraryFilterSection.ALL && selectedCategory != MediaPickerCategory.HTTP) {
                        Button(
                            enabled = !isLoading,
                            onClick = {
                                executeRemoteSearch(
                                    targetCategory = selectedCategory,
                                    rawQuery = searchQuery,
                                    page = 1,
                                    append = false,
                                    forceRefresh = activeSearchError != null
                                )
                            }
                        ) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(R.string.chat_mpick_search_cd))
                        }
                    }
                }

                // 4. Entrada de enlace HTTPS dentro de HTTP -> Todos
                if (selectedCategory == MediaPickerCategory.HTTP && selectedSection == MediaLibraryFilterSection.ALL) {
                    Text(
                        stringResource(R.string.chat_mpick_http_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pastedUrl,
                        onValueChange = { pastedUrl = it; errorMsg = null },
                        label = { Text(stringResource(R.string.chat_mpick_paste_https_label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("https://...", maxLines = 1, softWrap = false) },
                        singleLine = true,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp, max = 56.dp),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Button(
                        enabled = pastedUrl.isNotBlank() && !isLoading,
                        onClick = {
                            val trimmed = pastedUrl.trim()
                            val onlineVideo = ChatVideoLinkParser.parseVideoUrl(trimmed)
                            if (onlineVideo != null) {
                                scope.launch {
                                    isLoading = true
                                    val resolved = ChatMediaService.resolveOnlineVideoMetadata(onlineVideo)
                                    isLoading = false
                                    previewItem = ChatMediaItem(
                                        id = "vid_${System.currentTimeMillis()}",
                                        title = resolved.title.ifBlank { context.getString(R.string.chat_bub_video_on_fmt, resolved.platform.displayName) },
                                        url = resolved.canonicalUrl.ifBlank { resolved.originalUrl },
                                        thumbnailUrl = resolved.thumbnailUrl,
                                        kind = ChatMessageType.VIDEO,
                                        source = resolved.platform.displayName
                                    )
                                }
                                return@Button
                            }
                            val mediaRes = ChatUrlValidator.validateMediaUrl(trimmed, allowGif = true)
                            if (mediaRes.isSuccess) {
                                val validUrl = mediaRes.getOrThrow()
                                val isGif = validUrl.lowercase().endsWith(".gif")
                                previewItem = ChatMediaItem(
                                    id = "url_${System.currentTimeMillis()}",
                                    title = context.getString(if (isGif) R.string.chat_mpick_gif_online else R.string.chat_mpick_img_online),
                                    url = validUrl,
                                    thumbnailUrl = validUrl,
                                    kind = if (isGif) ChatMessageType.GIF else ChatMessageType.IMAGE,
                                    source = context.getString(R.string.chat_mpick_img_gif_src)
                                )
                            } else {
                                val fileCheck = ChatUrlValidator.validateAttachmentUrl(trimmed, isFile = true)
                                if (fileCheck.isFailure) {
                                    errorMsg = fileCheck.exceptionOrNull()?.message
                                    return@Button
                                }
                                val validFileUrl = fileCheck.getOrThrow()
                                scope.launch {
                                    isLoading = true
                                    val linkPrev = ChatMediaService.resolveOnlineLinkPreview(validFileUrl)
                                    isLoading = false
                                    val resolvedTitle = linkPrev?.title?.ifBlank { null }
                                        ?: validFileUrl.substringAfterLast('/').substringBefore('?').ifBlank { context.getString(R.string.chat_mpick_doc_online) }
                                    val inferredKind = linkPrev?.kind ?: ChatMediaService.inferAttachmentType("", resolvedTitle.ifBlank { validFileUrl })
                                    previewItem = ChatMediaItem(
                                        id = "url_file_${System.currentTimeMillis()}",
                                        title = resolvedTitle,
                                        url = validFileUrl,
                                        thumbnailUrl = linkPrev?.thumbnailUrl.orEmpty(),
                                        kind = inferredKind,
                                        source = linkPrev?.description?.ifBlank { linkPrev.badgeLabel } ?: context.getString(R.string.chat_mpick_https_link_src)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.chat_mpick_validate_btn))
                        } else {
                            ActionButtonLabel(stringResource(R.string.chat_mpick_validate_btn), Icons.Default.Link)
                        }
                    }
                }

                // 5. Apartado Packs o rejilla compartida estrictamente aislada por categoría y apartado
                if (selectedSection == MediaLibraryFilterSection.PACKS) {
                    if (activePack != null) {
                        MediaPackDetailView(
                            pack = activePack,
                            category = selectedCategory,
                            mediaPrefs = mediaPrefs,
                            searchQuery = searchQuery,
                            onBackToPacks = {
                                activePackId = null
                                searchQuery = ""
                            },
                            onAddItemsClick = { addItemsPackTarget = activePack },
                            onRenamePackClick = { renamePackTarget = activePack },
                            onDeletePackClick = { deletePackTarget = activePack },
                            onToggleFavorite = onToggleFavorite,
                            onRemoveItem = { url ->
                                onRemoveItemFromPack(activePack.packId, url)
                                Toast.makeText(context, context.getString(R.string.chat_mpick_removed_from_fmt, activePack.name), Toast.LENGTH_SHORT).show()
                            },
                            onItemClick = { item -> actionMenuItem = item },
                            onPlayVideo = { item -> openVideoPlayback(item) }
                        )
                    } else {
                        MediaPacksSectionView(
                            category = selectedCategory,
                            packs = filteredCategoryPacks,
                            searchQuery = searchQuery,
                            onCreatePackClick = { showCreatePackDialog = true },
                            onOpenPack = { pack ->
                                activePackId = pack.packId
                                searchQuery = ""
                            },
                            onRenamePackClick = { pack -> renamePackTarget = pack },
                            onDeletePackClick = { pack -> deletePackTarget = pack }
                        )
                    }
                } else if (isLoading && selectedCategory != MediaPickerCategory.HTTP) {
                    Column(
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (searchQuery.isBlank()) stringResource(R.string.chat_mpick_loading_cat_fmt, stringResource(selectedCategory.labelRes())) else stringResource(R.string.chat_mpick_searching_fmt, searchQuery.trim()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (displayedItems.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (selectedCategory == MediaPickerCategory.HTTP && selectedSection == MediaLibraryFilterSection.ALL) 110.dp else 180.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val emptyText = when {
                            selectedSection == MediaLibraryFilterSection.FAVORITES ->
                                if (searchQuery.isBlank()) stringResource(R.string.chat_mpick_empty_favs_fmt, stringResource(selectedCategory.labelRes()))
                                else stringResource(R.string.chat_mpick_empty_favs_q_fmt, stringResource(selectedCategory.labelRes()), searchQuery.trim())
                            selectedSection == MediaLibraryFilterSection.RECENTS ->
                                if (searchQuery.isBlank()) stringResource(R.string.chat_mpick_empty_rec_fmt, stringResource(selectedCategory.labelRes()))
                                else stringResource(R.string.chat_mpick_empty_rec_q_fmt, stringResource(selectedCategory.labelRes()), searchQuery.trim())
                            selectedSection == MediaLibraryFilterSection.PACKS -> ""
                            activeSearchError == MediaSearchErrorKind.NETWORK_UNAVAILABLE ->
                                errorMsg ?: stringResource(R.string.chat_mpick_err_net)
                            activeSearchError == MediaSearchErrorKind.PROVIDER_ERROR ->
                                errorMsg ?: stringResource(R.string.chat_mpick_err_provider_fmt, stringResource(selectedCategory.labelRes()))
                            selectedCategory == MediaPickerCategory.HTTP ->
                                if (searchQuery.isBlank()) stringResource(R.string.chat_mpick_empty_http)
                                else stringResource(R.string.chat_mpick_empty_http_q_fmt, searchQuery.trim())
                            searchQuery.isNotBlank() ->
                                stringResource(R.string.chat_mpick_empty_search_fmt, stringResource(selectedCategory.labelRes()), searchQuery.trim())
                            selectedCategory == MediaPickerCategory.VIDEOS ->
                                stringResource(R.string.chat_mpick_empty_videos)
                            else -> stringResource(R.string.chat_mpick_empty_cat_fmt, stringResource(selectedCategory.labelRes()))
                        }
                        Text(
                            emptyText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeSearchError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedSection == MediaLibraryFilterSection.ALL && selectedCategory != MediaPickerCategory.HTTP && activeSearchError != null) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                executeRemoteSearch(
                                    targetCategory = selectedCategory,
                                    rawQuery = searchQuery,
                                    page = 1,
                                    append = false,
                                    forceRefresh = true
                                )
                            }) {
                                ActionButtonLabel(stringResource(R.string.chat_mpick_retry_search), Icons.Default.Refresh, iconSize = 16.dp)
                            }
                        }
                    }
                } else {
                    val gridHeight = if (selectedCategory == MediaPickerCategory.HTTP && selectedSection == MediaLibraryFilterSection.ALL) 140.dp else 250.dp
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 90.dp),
                        modifier = Modifier.height(gridHeight),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(displayedItems, key = { "${selectedCategory.name}_${selectedSection.name}_${it.url}" }) { item ->
                            val isStarred = ChatMediaLibraryPolicy.isFavorite(mediaPrefs, item.url)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.clickable { actionMenuItem = item }
                            ) {
                                Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(84.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                    ) {
                                        val parsedVideoTile = remember(item.url, item.kind) {
                                            if (item.kind == ChatMessageType.VIDEO) ChatVideoLinkParser.parseVideoUrl(item.url) else null
                                        }
                                        val hasVisualThumbnail = item.thumbnailUrl.isNotBlank() ||
                                            item.kind == ChatMessageType.IMAGE ||
                                            item.kind == ChatMessageType.GIF ||
                                            item.kind == ChatMessageType.STICKER
                                        if (hasVisualThumbnail) {
                                            ChatMediaPreview(
                                                url = item.thumbnailUrl.ifBlank { item.url },
                                                contentDescription = item.title,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else if (item.kind == ChatMessageType.VIDEO) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color(0xFF0F172A))
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.Description,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.align(Alignment.Center).size(32.dp)
                                            )
                                        }
                                        if (item.kind == ChatMessageType.VIDEO) {
                                            IconButton(
                                                onClick = { openVideoPlayback(item) },
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(34.dp)
                                                    .background(Color.Black.copy(alpha = 0.52f), CircleShape)
                                            ) {
                                                Icon(
                                                    Icons.Default.PlayCircle,
                                                    contentDescription = stringResource(R.string.chat_pack_play_video_cd),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            val tileFormat = parsedVideoTile?.formatLabel?.takeIf { it.isNotBlank() }
                                                ?: parsedVideoTile?.platform?.displayName?.takeIf { it.isNotBlank() }
                                            if (tileFormat != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = Color.Black.copy(alpha = 0.6f),
                                                    modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                                                ) {
                                                    Text(
                                                        text = tileFormat,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.52f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(24.dp)
                                                .clickable { onToggleFavorite(item) }
                                        ) {
                                            Icon(
                                                imageVector = if (isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = stringResource(if (isStarred) R.string.chat_pack_fav_remove else R.string.chat_pack_fav_add),
                                                tint = if (isStarred) Color(0xFFFACC15) else Color.White,
                                                modifier = Modifier.padding(4.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        item.title.ifBlank { item.kind.name },
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (selectedSection == MediaLibraryFilterSection.ALL && selectedCategory != MediaPickerCategory.HTTP && (hasMoreOnline || activeProviderName.isNotBlank())) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (activeProviderName.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.chat_mpick_source_fmt, activeProviderName),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            if (hasMoreOnline) {
                                TextButton(
                                    enabled = !isLoadingMore && !isLoading,
                                    onClick = {
                                        executeRemoteSearch(
                                            targetCategory = selectedCategory,
                                            rawQuery = searchQuery,
                                            page = currentPage + 1,
                                            append = true
                                        )
                                    }
                                ) {
                                    if (isLoadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.chat_mpick_loading_short))
                                    } else {
                                        ActionButtonLabel(stringResource(R.string.chat_mpick_load_more), Icons.Default.ExpandMore, iconSize = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                errorMsg?.let { if (displayedItems.isNotEmpty() || activeSearchError == null) Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
fun ChatPhotoDialog(
    currentPhotoUrl: String,
    onUpdatePhoto: (String) -> Unit,
    onDismiss: () -> Unit,
    onSavePhoto: ((String, (Result<Unit>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val originalUrl = currentPhotoUrl.trim()
    var pendingPhotoUrl by remember(originalUrl) { mutableStateOf(originalUrl) }
    var useCropFraming by remember { mutableStateOf(true) }
    var onlineQuery by remember { mutableStateOf("") }
    var onlineResults by remember { mutableStateOf<List<ChatMediaItem>>(emptyList()) }
    var isSearchingOnline by remember { mutableStateOf(false) }
    var searchAttempted by remember { mutableStateOf(false) }
    var pastedUrl by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hasChanges = pendingPhotoUrl.trim() != originalUrl
    val unsavedGuard = rememberChatUnsavedChangesGuard(
        hasUnsavedChanges = hasChanges && !isSaving,
        onConfirmExit = onDismiss
    )

    fun commitPhoto() {
        val target = pendingPhotoUrl.trim()
        if (!hasChanges || isSaving) return
        if (target.isNotEmpty()) {
            val check = ChatUrlValidator.validateMediaUrl(target, allowGif = false)
            if (check.isFailure) {
                errorMsg = check.exceptionOrNull()?.message ?: context.getString(R.string.chat_ph_invalid_url)
                return
            }
        }
        if (onSavePhoto != null) {
            isSaving = true
            errorMsg = null
            onSavePhoto(target) { res ->
                isSaving = false
                if (res.isSuccess) {
                    unsavedGuard.markSaved()
                    onDismiss()
                } else {
                    errorMsg = res.exceptionOrNull()?.message
                        ?: context.getString(R.string.chat_ph_update_err)
                }
            }
        } else {
            unsavedGuard.markSaved()
            onUpdatePhoto(target)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) unsavedGuard.requestExit() },
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(R.string.chat_ph_title),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = !isSaving,
                    onClick = { unsavedGuard.requestExit() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Vista previa antes de guardar + encuadre
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChatMediaPreview(
                            url = pendingPhotoUrl.ifBlank { "preset://ic_logo" },
                            contentDescription = stringResource(R.string.chat_ph_preview_cd),
                            modifier = Modifier
                                .size(116.dp)
                                .clip(CircleShape),
                            contentScale = if (useCropFraming) ContentScale.Crop else ContentScale.Fit
                        )
                        Text(
                            text = stringResource(if (hasChanges) R.string.chat_ph_preview_unsaved else R.string.chat_ph_current),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (hasChanges) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = useCropFraming,
                                onClick = { useCropFraming = true },
                                label = { Text(stringResource(R.string.chat_ph_crop_fill), style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = !useCropFraming,
                                onClick = { useCropFraming = false },
                                label = { Text(stringResource(R.string.chat_ph_crop_fit), style = MaterialTheme.typography.labelSmall) }
                            )
                            OutlinedButton(
                                enabled = !isSaving && pendingPhotoUrl.isNotBlank(),
                                onClick = { pendingPhotoUrl = ""; errorMsg = null },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.chat_ph_reset_short), Icons.Default.RestartAlt, iconSize = 15.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.chat_ph_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                var selectedGalleryCategory by remember { mutableStateOf("Todas") }
                val filteredPresets = remember(selectedGalleryCategory) {
                    if (selectedGalleryCategory == "Todas") {
                        ChatMediaService.groupPhotoCatalog
                    } else {
                        ChatMediaService.groupPhotoCatalog.filter { it.category == selectedGalleryCategory }
                    }
                }
                val fontScale = LocalDensity.current.fontScale

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.chat_ph_sec_gallery),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        pluralStringResource(R.plurals.chat_ph_options_count, filteredPresets.size, filteredPresets.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ChatMediaService.groupPhotoCategories) { category ->
                        FilterChip(
                            selected = selectedGalleryCategory == category,
                            onClick = { selectedGalleryCategory = category },
                            modifier = Modifier.heightIn(min = 32.dp),
                            label = {
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 68.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(248.dp)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredPresets, key = { it.id }) { item ->
                            val selected = pendingPhotoUrl == item.url
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable(enabled = !isSaving) {
                                        pendingPhotoUrl = item.url
                                        errorMsg = null
                                    }
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    ),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    ChatMediaPreview(
                                        url = item.url,
                                        contentDescription = item.title,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(if (item.useFitScale) 4.dp else 0.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = if (item.useFitScale) ContentScale.Fit else ContentScale.Crop
                                    )
                                }
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = stringResource(R.string.chat_wp_selected_cd),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Text(stringResource(R.string.chat_ph_sec_url), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackUrlBtn = maxWidth < 330.dp || fontScale >= 1.15f
                    val urlAction: () -> Unit = {
                        ChatUrlValidator.validateMediaUrl(pastedUrl, allowGif = false)
                            .onSuccess { valid -> pendingPhotoUrl = valid; errorMsg = null }
                            .onFailure { errorMsg = it.message }
                    }
                    val urlField: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedTextField(
                            value = pastedUrl,
                            onValueChange = { pastedUrl = it; errorMsg = null },
                            placeholder = {
                                Text(
                                    "https://.../familia.jpg",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            maxLines = 1,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = mod.heightIn(min = 48.dp, max = 56.dp)
                        )
                    }
                    val useButton: @Composable () -> Unit = {
                        Button(
                            enabled = !isSaving && pastedUrl.isNotBlank(),
                            onClick = urlAction,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.chat_ph_use_btn), maxLines = 1, softWrap = false)
                        }
                    }
                    if (stackUrlBtn) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            urlField(Modifier.fillMaxWidth())
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                useButton()
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            urlField(Modifier.weight(1f))
                            useButton()
                        }
                    }
                }

                Text(stringResource(R.string.chat_ph_sec_search), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val runOnlineSearch: () -> Unit = {
                    scope.launch {
                        isSearchingOnline = true
                        searchAttempted = true
                        errorMsg = null
                        ChatMediaService.searchImages(onlineQuery)
                            .onSuccess { list -> onlineResults = list }
                            .onFailure { err -> errorMsg = err.message ?: context.getString(R.string.chat_ph_search_err) }
                        isSearchingOnline = false
                    }
                }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackSearchBtn = maxWidth < 340.dp || fontScale >= 1.15f
                    val searchField: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedTextField(
                            value = onlineQuery,
                            onValueChange = { onlineQuery = it; errorMsg = null },
                            placeholder = {
                                Text(
                                    stringResource(R.string.chat_ph_search_ph),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            maxLines = 1,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runOnlineSearch() }),
                            modifier = mod.heightIn(min = 48.dp, max = 56.dp)
                        )
                    }
                    val searchButton: @Composable () -> Unit = {
                        Button(
                            enabled = !isSearchingOnline && !isSaving,
                            onClick = runOnlineSearch,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            if (isSearchingOnline) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.chat_ph_searching), maxLines = 1, softWrap = false)
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.chat_mpick_search_cd), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    if (stackSearchBtn) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            searchField(Modifier.fillMaxWidth())
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                searchButton()
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            searchField(Modifier.weight(1f))
                            searchButton()
                        }
                    }
                }
                if (onlineResults.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(onlineResults) { item ->
                            val selected = pendingPhotoUrl == item.url
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                ChatMediaPreview(
                                    url = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isSaving) {
                                            pendingPhotoUrl = item.url
                                            errorMsg = null
                                        }
                                )
                            }
                        }
                    }
                } else if (searchAttempted && !isSearchingOnline && errorMsg == null) {
                    Text(
                        stringResource(R.string.chat_ph_no_imgs_fmt, onlineQuery.trim()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = hasChanges && !isSaving,
                onClick = { commitPhoto() }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chat_sched_saving))
                } else {
                    ActionButtonLabel(stringResource(R.string.action_save_changes), Icons.Default.Save, iconSize = 16.dp)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = { unsavedGuard.requestExit() }) {
                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
            }
        }
    )
}

@Composable
fun TempDurationDialog(
    currentTtlSeconds: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        0L to stringResource(R.string.chat_tmp_off),
        300L to stringResource(R.string.chat_tmp_5m),
        3600L to stringResource(R.string.chat_tmp_1h),
        ChatPolicies.TTL_24_HOURS to stringResource(R.string.chat_tmp_24h),
        ChatPolicies.TTL_7_DAYS to stringResource(R.string.chat_tmp_7d),
        ChatPolicies.TTL_30_DAYS to stringResource(R.string.chat_tmp_30d)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            ContextualHelpHeaderRow(
                title = stringResource(R.string.chat_tmp_title),
                topic = HelpTopic.CHAT_TEMP_AND_SCHEDULE
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.chat_tmp_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                options.forEach { (sec, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(sec); onDismiss() }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = currentTtlSeconds == sec, onClick = { onSelect(sec); onDismiss() })
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@Composable
fun MuteChatDialog(
    currentPrefs: ChatUserPrefs,
    onMuteSelected: (Long?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val muted = ChatPolicies.isMuted(currentPrefs)
    val options = listOf(
        Triple(3_600_000L, false, stringResource(R.string.chat_mt_1h)),
        Triple(8 * 3_600_000L, false, stringResource(R.string.chat_mt_8h)),
        Triple(24 * 3_600_000L, false, stringResource(R.string.chat_mt_24h)),
        Triple(7 * 24 * 3_600_000L, false, stringResource(R.string.chat_mt_7d)),
        Triple(null, true, stringResource(R.string.chat_mt_indef))
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.chat_mt_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.chat_mt_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (muted) {
                    Button(
                        onClick = { onMuteSelected(0L, false); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) { ActionButtonLabel(stringResource(R.string.chat_mt_unmute), Icons.Default.NotificationsActive) }
                }
                options.forEach { (ms, indef, lbl) ->
                    OutlinedButton(
                        onClick = { onMuteSelected(ms, indef); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) { ActionButtonLabel(lbl, Icons.Default.NotificationsOff) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatAdminSettingsDialog(
    isAdmin: Boolean,
    config: FamilyChatConfig,
    userPrefs: ChatUserPrefs,
    canEditGroupInfo: Boolean = isAdmin,
    canManageParticipants: Boolean = isAdmin,
    canChangeGroupPhoto: Boolean = isAdmin,
    myPresenceVisibility: PresenceVisibilityMode = PresenceVisibilityMode.ALL_FAMILIES,
    myAwayMinutes: Int = 5,
    onUpdatePresencePrivacy: (PresenceVisibilityMode, Int) -> Unit = { _, _ -> },
    onToggleReadReceipts: (Boolean) -> Unit = {},
    onUpdateAdminConfig: (Map<String, Any>, String) -> Unit = { _, _ -> },
    onOpenScheduleSettings: () -> Unit = {},
    onUpdateSchedulePrefs: (
        notifyOpen: Boolean?,
        notifyClose: Boolean?,
        notifyScheduleChange: Boolean?,
        notifyExtraOpen: Boolean?,
        notifyExtraClose: Boolean?
    ) -> Unit = { _, _, _, _, _ -> },
    onSaveDraft: ((original: ChatSettingsDraft, updated: ChatSettingsDraft, onResult: (Result<Unit>) -> Unit) -> Unit)? = null,
    onOpenPhotoPicker: () -> Unit,
    onOpenEditGroupInfo: () -> Unit = {},
    onOpenManageParticipants: () -> Unit = {},
    onDismiss: () -> Unit
) {
    // Copia estable de los valores guardados al abrir la ventana: evita sobrescribir
    // ediciones locales si llegan snapshots remotos y garantiza restaurar al descartar.
    val context = LocalContext.current
    val initialDraft = remember {
        ChatSettingsDraft.fromState(
            config = config,
            userPrefs = userPrefs,
            presenceVisibility = myPresenceVisibility,
            awayMinutes = myAwayMinutes
        )
    }
    var draft by remember { mutableStateOf(initialDraft) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val isDirty = draft.hasChangesComparedTo(initialDraft, isAdmin = isAdmin)
    val unsavedGuard = rememberChatUnsavedChangesGuard(
        hasUnsavedChanges = isDirty && !isSaving,
        onConfirmExit = onDismiss
    )

    fun discardAndRun(next: () -> Unit) {
        if (isSaving) return
        unsavedGuard.requestAction {
            draft = initialDraft
            saveError = null
            next()
        }
    }

    fun commitDraft() {
        if (!isDirty || isSaving) return
        saveError = null
        if (onSaveDraft != null) {
            isSaving = true
            onSaveDraft(initialDraft, draft) { res ->
                isSaving = false
                if (res.isSuccess) {
                    unsavedGuard.markSaved()
                    onDismiss()
                } else {
                    saveError = res.exceptionOrNull()?.message
                        ?: context.getString(R.string.chat_adm_save_error)
                }
            }
        } else {
            if (draft.readReceiptsEnabled != initialDraft.readReceiptsEnabled) {
                onToggleReadReceipts(draft.readReceiptsEnabled)
            }
            if (draft.hasPresenceChanges(initialDraft)) {
                onUpdatePresencePrivacy(draft.presenceVisibility, draft.awayMinutes)
            }
            if (draft.hasUserPrefsChanges(initialDraft)) {
                onUpdateSchedulePrefs(
                    draft.notifyOnChatOpen.takeIf { it != initialDraft.notifyOnChatOpen },
                    draft.notifyOnChatClose.takeIf { it != initialDraft.notifyOnChatClose },
                    draft.notifyOnScheduleChange.takeIf { it != initialDraft.notifyOnScheduleChange },
                    draft.notifyOnExtraordinaryOpen.takeIf { it != initialDraft.notifyOnExtraordinaryOpen },
                    draft.notifyOnExtraordinaryClose.takeIf { it != initialDraft.notifyOnExtraordinaryClose }
                )
            }
            if (isAdmin) {
                val (updates, audit) = draft.diffAdminConfigUpdates(initialDraft)
                if (updates.isNotEmpty()) {
                    onUpdateAdminConfig(updates, audit)
                }
            }
            unsavedGuard.markSaved()
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) discardAndRun(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chat_adm_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (isDirty) {
                            Text(
                                text = stringResource(R.string.chat_sched_unsaved_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MedTheme.colors.warning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(
                        enabled = !isSaving,
                        onClick = { discardAndRun(onDismiss) }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                HorizontalDivider(color = MedTheme.colors.subtleDivider)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.chat_adm_read_receipts_title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text(
                                stringResource(R.string.chat_adm_read_receipts_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draft.readReceiptsEnabled,
                            enabled = !isSaving,
                            onCheckedChange = { draft = draft.copy(readReceiptsEnabled = it); saveError = null }
                        )
                    }

                    HorizontalDivider()

                    PresencePrivacyConfigSection(
                        selectedVisibility = draft.presenceVisibility,
                        awayMinutes = draft.awayMinutes,
                        onSelectVisibility = { mode ->
                            if (!isSaving) {
                                draft = draft.copy(presenceVisibility = mode)
                                saveError = null
                            }
                        },
                        onSelectAwayMinutes = { mins ->
                            if (!isSaving) {
                                draft = draft.copy(awayMinutes = mins)
                                saveError = null
                            }
                        }
                    )

                    HorizontalDivider()

                    Text(stringResource(R.string.chat_adm_sched_notif_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    listOf(
                        Triple(stringResource(R.string.chat_adm_notif_open), draft.notifyOnChatOpen) { v: Boolean ->
                            draft = draft.copy(notifyOnChatOpen = v); saveError = null
                        },
                        Triple(stringResource(R.string.chat_adm_notif_close), draft.notifyOnChatClose) { v: Boolean ->
                            draft = draft.copy(notifyOnChatClose = v); saveError = null
                        },
                        Triple(stringResource(R.string.chat_adm_notif_change), draft.notifyOnScheduleChange) { v: Boolean ->
                            draft = draft.copy(notifyOnScheduleChange = v); saveError = null
                        },
                        Triple(stringResource(R.string.chat_adm_notif_extra_open), draft.notifyOnExtraordinaryOpen) { v: Boolean ->
                            draft = draft.copy(notifyOnExtraordinaryOpen = v); saveError = null
                        },
                        Triple(stringResource(R.string.chat_adm_notif_extra_close), draft.notifyOnExtraordinaryClose) { v: Boolean ->
                            draft = draft.copy(notifyOnExtraordinaryClose = v); saveError = null
                        }
                    ).forEach { (label, checked, onChange) ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = checked, enabled = !isSaving, onCheckedChange = onChange)
                        }
                    }

                    HorizontalDivider()

                    Text(stringResource(R.string.chat_sched_dialog_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (config.autoScheduleEnabled) {
                            if (config.autoSchedulePaused) stringResource(R.string.chat_adm_sched_paused) else stringResource(R.string.chat_adm_sched_active_fmt, config.scheduleTimeZone)
                        } else {
                            stringResource(R.string.chat_adm_sched_off)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        enabled = !isSaving,
                        onClick = { discardAndRun { onDismiss(); onOpenScheduleSettings() } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ActionButtonLabel(
                            text = stringResource(if (isAdmin) R.string.chat_adm_sched_btn_admin else R.string.chat_adm_sched_btn_member),
                            icon = Icons.Default.Schedule
                        )
                    }

                    HorizontalDivider()

                    if (canChangeGroupPhoto) {
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = { discardAndRun { onDismiss(); onOpenPhotoPicker() } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ActionButtonLabel(stringResource(R.string.chat_adm_change_photo), Icons.Default.Image)
                        }
                    }
                    if (canEditGroupInfo) {
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = { discardAndRun { onDismiss(); onOpenEditGroupInfo() } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ActionButtonLabel(stringResource(R.string.chat_adm_edit_info), Icons.Default.Edit)
                        }
                    }
                    if (canManageParticipants) {
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = { discardAndRun { onDismiss(); onOpenManageParticipants() } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ActionButtonLabel(stringResource(R.string.chat_adm_manage_members), Icons.Default.Group)
                        }
                    }

                    if (!isAdmin) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.chat_adm_active_perms), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                val allMembersLbl = stringResource(R.string.chat_adm_all_members)
                                val adminsOnlyLbl = stringResource(R.string.chat_adm_admins_only)
                                val permLabel = { enabled: Boolean -> if (enabled) allMembersLbl else adminsOnlyLbl }
                                Text(stringResource(R.string.chat_adm_perm_pin_line_fmt, permLabel(config.allowMemberPin)), style = MaterialTheme.typography.labelSmall)
                                Text(stringResource(R.string.chat_adm_perm_unpin_line_fmt, permLabel(config.allowMemberUnpin)), style = MaterialTheme.typography.labelSmall)
                                Text(stringResource(R.string.chat_adm_perm_edit_line_fmt, permLabel(config.allowMemberEditGroupInfo)), style = MaterialTheme.typography.labelSmall)
                                Text(stringResource(R.string.chat_adm_perm_members_line_fmt, permLabel(config.allowMemberManageParticipants)), style = MaterialTheme.typography.labelSmall)
                                Text(stringResource(R.string.chat_adm_perm_photo_line_fmt, permLabel(config.allowMemberChangeGroupPhoto)), style = MaterialTheme.typography.labelSmall)
                                Text(stringResource(R.string.chat_adm_perm_starred_line_fmt, permLabel(config.allowMemberManageStarred)), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        stringResource(R.string.chat_adm_grp_perms_title),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        stringResource(R.string.chat_adm_grp_perms_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                HorizontalDivider(color = MedTheme.colors.subtleDivider)
                                val groupPermItems = listOf(
                                    Triple(stringResource(R.string.chat_adm_perm_pin), "allowMemberPin", draft.allowMemberPin),
                                    Triple(stringResource(R.string.chat_adm_perm_unpin), "allowMemberUnpin", draft.allowMemberUnpin),
                                    Triple(stringResource(R.string.chat_adm_perm_edit_info), "allowMemberEditGroupInfo", draft.allowMemberEditGroupInfo),
                                    Triple(stringResource(R.string.chat_adm_perm_manage_members), "allowMemberManageParticipants", draft.allowMemberManageParticipants),
                                    Triple(stringResource(R.string.chat_adm_perm_change_photo), "allowMemberChangeGroupPhoto", draft.allowMemberChangeGroupPhoto),
                                    Triple(stringResource(R.string.chat_adm_perm_manage_starred), "allowMemberManageStarred", draft.allowMemberManageStarred)
                                )
                                groupPermItems.forEachIndexed { index, (label, key, allMembersAllowed) ->
                                    ChatPermissionChoiceRow(
                                        title = label,
                                        allMembersSelected = allMembersAllowed,
                                        onSelectAllMembers = {
                                            if (!isSaving && !allMembersAllowed) {
                                                draft = when (key) {
                                                    "allowMemberPin" -> draft.copy(allowMemberPin = true)
                                                    "allowMemberUnpin" -> draft.copy(allowMemberUnpin = true)
                                                    "allowMemberEditGroupInfo" -> draft.copy(allowMemberEditGroupInfo = true)
                                                    "allowMemberManageParticipants" -> draft.copy(allowMemberManageParticipants = true)
                                                    "allowMemberChangeGroupPhoto" -> draft.copy(allowMemberChangeGroupPhoto = true)
                                                    else -> draft.copy(allowMemberManageStarred = true)
                                                }
                                                saveError = null
                                            }
                                        },
                                        onSelectAdminsOnly = {
                                            if (!isSaving && allMembersAllowed) {
                                                draft = when (key) {
                                                    "allowMemberPin" -> draft.copy(allowMemberPin = false)
                                                    "allowMemberUnpin" -> draft.copy(allowMemberUnpin = false)
                                                    "allowMemberEditGroupInfo" -> draft.copy(allowMemberEditGroupInfo = false)
                                                    "allowMemberManageParticipants" -> draft.copy(allowMemberManageParticipants = false)
                                                    "allowMemberChangeGroupPhoto" -> draft.copy(allowMemberChangeGroupPhoto = false)
                                                    else -> draft.copy(allowMemberManageStarred = false)
                                                }
                                                saveError = null
                                            }
                                        }
                                    )
                                    if (index < groupPermItems.lastIndex) {
                                        HorizontalDivider(color = MedTheme.colors.subtleDivider.copy(alpha = 0.7f))
                                    }
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.chat_adm_admin_only_title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.chat_adm_admin_only_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = draft.adminOnly,
                                enabled = !isSaving,
                                onCheckedChange = { v -> draft = draft.copy(adminOnly = v); saveError = null }
                            )
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.chat_adm_pause_title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.chat_adm_pause_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = draft.chatPausedByAdmin,
                                enabled = !isSaving,
                                onCheckedChange = { v -> draft = draft.copy(chatPausedByAdmin = v); saveError = null }
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.chat_adm_temp_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                stringResource(R.string.chat_adm_temp_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(
                                    ChatPolicies.TTL_OFF to "Off",
                                    ChatPolicies.TTL_24_HOURS to "24 h",
                                    ChatPolicies.TTL_7_DAYS to "7 d",
                                    ChatPolicies.TTL_30_DAYS to "30 d"
                                ).forEach { (sec, lbl) ->
                                    FilterChip(
                                        selected = draft.disappearingDurationSeconds == sec,
                                        enabled = !isSaving,
                                        onClick = {
                                            draft = draft.copy(disappearingDurationSeconds = sec)
                                            saveError = null
                                        },
                                        modifier = Modifier.heightIn(min = 32.dp),
                                        label = {
                                            Text(
                                                lbl,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.chat_adm_allow_polls), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(
                                checked = draft.allowMemberPolls,
                                enabled = !isSaving,
                                onCheckedChange = { draft = draft.copy(allowMemberPolls = it); saveError = null }
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.chat_adm_allow_all), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(
                                checked = draft.allowMemberAllMention,
                                enabled = !isSaving,
                                onCheckedChange = { draft = draft.copy(allowMemberAllMention = it); saveError = null }
                            )
                        }
                    }

                    saveError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MedTheme.colors.subtleDivider)
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !isSaving,
                        onClick = { discardAndRun(onDismiss) }
                    ) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                    }
                    Button(
                        enabled = isDirty && !isSaving,
                        onClick = { commitDraft() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.chat_sched_saving), maxLines = 1, softWrap = false)
                        } else {
                            ActionButtonLabel(stringResource(R.string.action_save_changes), Icons.Default.Save, iconSize = 16.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatPermissionChoiceRow(
    title: String,
    allMembersSelected: Boolean,
    onSelectAllMembers: () -> Unit,
    onSelectAdminsOnly: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackVertically = maxWidth < 330.dp || fontScale >= 1.15f
            if (stackVertically) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = allMembersSelected,
                        onClick = onSelectAllMembers,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                        label = {
                            Text(
                                text = stringResource(R.string.chat_adm_all_members),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    )
                    FilterChip(
                        selected = !allMembersSelected,
                        onClick = onSelectAdminsOnly,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                        label = {
                            Text(
                                text = stringResource(R.string.chat_adm_admins_only),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = allMembersSelected,
                        onClick = onSelectAllMembers,
                        modifier = Modifier.heightIn(min = 36.dp),
                        label = {
                            Text(
                                text = stringResource(R.string.chat_adm_all_members),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    )
                    FilterChip(
                        selected = !allMembersSelected,
                        onClick = onSelectAdminsOnly,
                        modifier = Modifier.heightIn(min = 36.dp),
                        label = {
                            Text(
                                text = stringResource(R.string.chat_adm_admins_only),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PinMessageOptionsDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onConfirmPin: (ChatPinMode, Long) -> Unit
) {
    val initialMode = if (message.pinned) ChatPolicies.parsePinMode(message.pinMode) else ChatPinMode.PERMANENT
    val initialDuration = message.pinDurationSeconds.takeIf { it > 0L } ?: ChatPolicies.PIN_DURATION_24_HOURS

    var selectedMode by remember(message.messageId) { mutableStateOf(initialMode) }
    var selectedPresetSeconds by remember(message.messageId) {
        mutableLongStateOf(
            if (initialDuration in listOf(
                    ChatPolicies.PIN_DURATION_1_HOUR,
                    ChatPolicies.PIN_DURATION_12_HOURS,
                    ChatPolicies.PIN_DURATION_24_HOURS,
                    ChatPolicies.PIN_DURATION_3_DAYS,
                    ChatPolicies.PIN_DURATION_7_DAYS,
                    ChatPolicies.PIN_DURATION_30_DAYS
                )
            ) initialDuration else -1L
        )
    }
    var customAmountStr by remember(message.messageId) {
        mutableStateOf(
            if (initialDuration > 0L && initialDuration % 86_400L == 0L) (initialDuration / 86_400L).toString()
            else ((initialDuration / 3_600L).coerceAtLeast(1L)).toString()
        )
    }
    var customUnitDays by remember(message.messageId) {
        mutableStateOf(initialDuration > 0L && initialDuration % 86_400L == 0L)
    }
    var err by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val effectiveDurationSeconds = remember(selectedMode, selectedPresetSeconds, customAmountStr, customUnitDays) {
        if (selectedMode == ChatPinMode.PERMANENT) 0L
        else if (selectedPresetSeconds > 0L) selectedPresetSeconds
        else {
            val amt = customAmountStr.toLongOrNull() ?: 0L
            if (customUnitDays) amt * 86_400L else amt * 3_600L
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        icon = { Icon(Icons.Default.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            ContextualHelpHeaderRow(
                title = stringResource(if (message.pinned) R.string.chat_pm_manage_title else R.string.chat_pm_pin_title),
                topic = HelpTopic.CHAT_PIN_STAR_ACTION
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${message.senderName}: ${message.text.ifBlank { message.type }}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(stringResource(R.string.chat_pm_mode_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { selectedMode = ChatPinMode.PERMANENT; err = null }
                ) {
                    RadioButton(selected = selectedMode == ChatPinMode.PERMANENT, onClick = { selectedMode = ChatPinMode.PERMANENT; err = null })
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.chat_pm_perm_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.chat_pm_perm_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { selectedMode = ChatPinMode.TEMPORARY; err = null }
                ) {
                    RadioButton(selected = selectedMode == ChatPinMode.TEMPORARY, onClick = { selectedMode = ChatPinMode.TEMPORARY; err = null })
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.chat_pm_temp_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.chat_pm_temp_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (selectedMode == ChatPinMode.TEMPORARY) {
                    Text(stringResource(R.string.chat_pm_dur_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    listOf(
                        ChatPolicies.PIN_DURATION_1_HOUR to stringResource(R.string.chat_tmp_1h),
                        ChatPolicies.PIN_DURATION_12_HOURS to stringResource(R.string.chat_pm_dur_12h),
                        ChatPolicies.PIN_DURATION_24_HOURS to stringResource(R.string.chat_tmp_24h),
                        ChatPolicies.PIN_DURATION_3_DAYS to stringResource(R.string.chat_pm_dur_3d),
                        ChatPolicies.PIN_DURATION_7_DAYS to stringResource(R.string.chat_tmp_7d),
                        ChatPolicies.PIN_DURATION_30_DAYS to stringResource(R.string.chat_tmp_30d),
                        -1L to stringResource(R.string.chat_pm_dur_custom)
                    ).chunked(3).forEach { chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chunk.forEach { (sec, label) ->
                                FilterChip(
                                    selected = selectedPresetSeconds == sec,
                                    onClick = { selectedPresetSeconds = sec; err = null },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    if (selectedPresetSeconds < 0L) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customAmountStr,
                                onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 3) { customAmountStr = it; err = null } },
                                label = { Text(stringResource(R.string.chat_pm_amount)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = !customUnitDays,
                                onClick = { customUnitDays = false },
                                label = { Text(stringResource(R.string.chat_pm_unit_hours)) }
                            )
                            FilterChip(
                                selected = customUnitDays,
                                onClick = { customUnitDays = true },
                                label = { Text(stringResource(R.string.chat_pm_unit_days)) }
                            )
                        }
                    }

                    if (effectiveDurationSeconds > 0L) {
                        val previewExp = ChatPolicies.computePinExpiration(ChatPinMode.TEMPORARY, effectiveDurationSeconds)
                        Text(
                            stringResource(R.string.chat_pm_expires_fmt, ChatPolicies.formatPinDateTime(LocalContext.current, previewExp ?: 0L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                err?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (selectedMode == ChatPinMode.TEMPORARY && effectiveDurationSeconds <= 0L) {
                    err = context.getString(R.string.chat_pm_invalid_dur)
                } else {
                    onConfirmPin(selectedMode, effectiveDurationSeconds)
                    onDismiss()
                }
            }) {
                ActionButtonLabel(stringResource(if (message.pinned) R.string.chat_pm_update_btn else R.string.chat_bub_pin_msg), Icons.Default.PushPin)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

@Composable
fun PinnedMessagesDialog(
    pinnedMessages: List<ChatMessage>,
    canManagePins: Boolean,
    canEditPinDuration: Boolean = canManagePins,
    memberProfiles: Map<String, User> = emptyMap(),
    members: List<FamilyMember> = emptyList(),
    onJumpTo: (String) -> Unit,
    onEditPinDuration: (ChatMessage) -> Unit,
    onUnpin: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val now = System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            ContextualHelpHeaderRow(
                title = stringResource(R.string.chat_pm_list_title),
                topic = HelpTopic.CHAT_PIN_STAR_ACTION
            ) {
                LabelWithCounterBadge(
                    label = stringResource(R.string.chat_pm_list_title),
                    count = pinnedMessages.size,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.STANDARD,
                    showZero = true,
                    fontWeight = FontWeight.Bold,
                    fillTextWeight = true
                )
            }
        },
        text = {
            if (pinnedMessages.isEmpty()) {
                Text(stringResource(R.string.chat_pm_list_empty), style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 390.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(pinnedMessages, key = { it.messageId }) { msg ->
                        val pinMode = ChatPolicies.parsePinMode(msg.pinMode)
                        val isTemp = pinMode == ChatPinMode.TEMPORARY
                        val profileNames = memberProfiles.mapValues { it.value.nombre }
                        val senderProf = memberProfiles[msg.senderId]
                        val senderLabel = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                            candidateName = msg.senderName.ifBlank { members.firstOrNull { it.uid == msg.senderId }?.name.orEmpty() },
                            knownUid = msg.senderId,
                            resolvedProfiles = profileNames
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth().clickable { onJumpTo(msg.messageId); onDismiss() }
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    com.feliz.medfamilia.ui.components.UserAvatar(
                                        user = senderProf,
                                        fallbackUid = msg.senderId,
                                        fallbackName = senderLabel,
                                        size = 24.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text(senderLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isTemp) MedTheme.colors.warningContainer else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            if (isTemp) stringResource(R.string.chat_pm_temp_rem_fmt, ChatPolicies.formatPinRemainingLabel(LocalContext.current, msg.pinExpiresAt, now))
                                            else stringResource(R.string.chat_pm_fixed_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTemp) MedTheme.colors.onWarningContainer else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(msg.text.ifBlank { msg.type }, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                val pinnedBy = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                    candidateName = msg.pinnedByName.ifBlank { members.firstOrNull { it.uid == msg.pinnedByUid }?.name.orEmpty() },
                                    knownUid = msg.pinnedByUid,
                                    resolvedProfiles = profileNames
                                ).let {
                                    if (it == com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED) stringResource(R.string.chat_pm_auth_user) else it
                                }
                                val pinCtx = LocalContext.current
                                val pinnedWhen = ChatPolicies.formatPinDateTime(pinCtx, msg.pinnedAt).ifBlank { ChatPolicies.formatMessageTime(pinCtx, msg.createdAt) }
                                Text(
                                    stringResource(R.string.chat_pm_pinned_by_fmt, pinnedBy, pinnedWhen),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isTemp && msg.pinExpiresAt != null) {
                                    Text(
                                        stringResource(R.string.chat_pm_expires_on_fmt, ChatPolicies.formatPinDateTime(LocalContext.current, msg.pinExpiresAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MedTheme.colors.warning
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(
                                        onClick = { onJumpTo(msg.messageId); onDismiss() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) { ActionButtonLabel(stringResource(R.string.chat_star_jump_btn), Icons.AutoMirrored.Filled.Chat, iconSize = 15.dp, spacing = 4.dp) }
                                    if (canEditPinDuration) {
                                        TextButton(
                                            onClick = { onEditPinDuration(msg) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) { ActionButtonLabel(stringResource(R.string.chat_pm_duration_btn), Icons.Default.Schedule, iconSize = 15.dp, spacing = 4.dp) }
                                    }
                                    if (canManagePins) {
                                        TextButton(
                                            onClick = { onUnpin(msg) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) { ActionButtonLabel(stringResource(R.string.action_remove), Icons.Default.DeleteOutline, iconSize = 15.dp, spacing = 4.dp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@Composable
fun ChatSearchDialog(
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    results: List<ChatMessage>,
    isSearching: Boolean,
    onSearch: (query: String, authorId: String?, onlyPinned: Boolean, onlyMentions: Boolean, fromIso: String?, toIso: String?) -> Unit,
    onJumpTo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedAuthorId by remember { mutableStateOf<String?>(null) }
    var onlyPinned by remember { mutableStateOf(false) }
    var onlyMentions by remember { mutableStateOf(false) }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.chat_srch_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close)) }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.chat_srch_query_ph)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = onlyPinned, onClick = { onlyPinned = !onlyPinned }, label = { Text(stringResource(R.string.chat_srch_pinned_chip)) })
                    FilterChip(selected = onlyMentions, onClick = { onlyMentions = !onlyMentions }, label = { Text(stringResource(R.string.chat_srch_mentions_chip)) })
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = selectedAuthorId == null, onClick = { selectedAuthorId = null }, label = { Text(stringResource(R.string.chat_pack_tab_all)) })
                    }
                    items(members, key = { it.uid }) { m ->
                        val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                            candidateName = m.name,
                            knownUid = m.uid,
                            resolvedProfiles = memberProfiles.mapValues { it.value.nombre }
                        )
                        FilterChip(selected = selectedAuthorId == m.uid, onClick = { selectedAuthorId = m.uid }, label = { Text(name) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.smov_date_from),
                        isoDate = fromDate,
                        maxIsoDate = toDate.takeIf { it.isNotBlank() },
                        allowClear = true,
                        onDateSelected = { fromDate = it },
                        modifier = Modifier.weight(1f)
                    )
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.smov_date_to),
                        isoDate = toDate,
                        minIsoDate = fromDate.takeIf { it.isNotBlank() },
                        allowClear = true,
                        onDateSelected = { toDate = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = { onSearch(query, selectedAuthorId, onlyPinned, onlyMentions, fromDate.trim(), toDate.trim()) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chat_srch_btn))
                }

                if (isSearching) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(results, key = { it.messageId }) { msg ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth().clickable { onJumpTo(msg.messageId); onDismiss() }
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(msg.senderName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        val searchItemCtx = LocalContext.current
                                        Text("${DateTimeUtils.formatDateDisplay(msg.dateKey)} ${ChatPolicies.formatMessageTime(searchItemCtx, msg.createdAt)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    val searchItemText = if (ChatPolicies.isSystemEvent(msg)) {
                                        com.feliz.medfamilia.util.ChatSystemEventPolicy.resolveLocalizedText(LocalContext.current, msg)
                                    } else {
                                        msg.text.ifBlank { ChatPolicies.formatTypePreview(LocalContext.current, msg.type, msg.mediaTitle).ifBlank { msg.mediaTitle.ifBlank { msg.type } } }
                                    }
                                    Text(searchItemText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PollCreatorDialog(
    onCreatePoll: (ChatPoll) -> Unit,
    onDismiss: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    var allowMultiple by remember { mutableStateOf(false) }
    var anonymous by remember { mutableStateOf(false) }
    var hoursToClose by remember { mutableStateOf("24") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.chat_poll_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { if (it.length <= 200) question = it },
                    label = { Text(stringResource(R.string.chat_poll_question)) },
                    modifier = Modifier.fillMaxWidth()
                )
                options.forEachIndexed { idx, opt ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = opt,
                            onValueChange = { txt ->
                                options = options.toMutableList().apply { this[idx] = txt.take(100) }
                            },
                            label = { Text(stringResource(R.string.chat_poll_opt_fmt, idx + 1)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (options.size > 2) {
                            IconButton(onClick = { options = options.toMutableList().apply { removeAt(idx) } }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_remove))
                            }
                        }
                    }
                }
                if (options.size < 8) {
                    OutlinedButton(onClick = { options = options + "" }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.chat_poll_add_opt))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.chat_poll_allow_multi), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = allowMultiple, onCheckedChange = { allowMultiple = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.chat_poll_anon), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = anonymous, onCheckedChange = { anonymous = it })
                }
                OutlinedTextField(
                    value = hoursToClose,
                    onValueChange = { hoursToClose = it.filter { ch -> ch.isDigit() } },
                    label = { Text(stringResource(R.string.chat_poll_close_hours)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val q = question.trim()
                val validOpts = options.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                if (q.length < 3) {
                    errorMsg = context.getString(R.string.chat_poll_err_q)
                    return@Button
                }
                if (validOpts.size < 2) {
                    errorMsg = context.getString(R.string.chat_poll_err_opts)
                    return@Button
                }
                val hrs = hoursToClose.toLongOrNull()
                val closesAt = hrs?.takeIf { it > 0L }?.let { System.currentTimeMillis() + it * 3_600_000L }
                onCreatePoll(
                    ChatPoll(
                        question = q,
                        options = validOpts.map { ChatPollOption(optionId = UUID.randomUUID().toString(), text = it) },
                        allowMultiple = allowMultiple,
                        anonymous = anonymous,
                        closesAt = closesAt
                    )
                )
                onDismiss()
            }) { ActionButtonLabel(stringResource(R.string.chat_poll_publish), Icons.Default.Poll) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledMessagesDialog(
    families: List<Family>,
    activeFamily: Family?,
    scheduledMessages: List<ScheduledChatMessage>,
    onSaveScheduled: (ScheduledChatMessage) -> Unit,
    onCancelScheduled: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<ScheduledChatMessage?>(null) }
    var text by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(LocalDate.now().toString()) }
    var timeHm by remember { mutableStateOf(LocalTime.now().plusMinutes(15).format(DateTimeFormatter.ofPattern("HH:mm"))) }
    var targetFamilyId by remember { mutableStateOf(activeFamily?.familyId.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }
    var cancelTarget by remember { mutableStateOf<ScheduledChatMessage?>(null) }

    cancelTarget?.let { target ->
        com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.chat_schm_cancel_title),
            message = stringResource(R.string.chat_schm_cancel_msg),
            itemDescription = "${target.scheduledDate} ${target.scheduledTime} · ${target.text.take(120)}",
            confirmLabel = stringResource(R.string.chat_schm_cancel_yes),
            cancelLabel = stringResource(R.string.action_back),
            onConfirm = {
                cancelTarget = null
                if (editing?.scheduledId == target.scheduledId) {
                    editing = null
                    text = ""
                }
                onCancelScheduled(target.scheduledId)
            },
            onDismiss = { cancelTarget = null }
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(
                modifier = Modifier.padding(16.dp).heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.chat_schm_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ContextualHelpIcon(
                            topic = HelpTopic.CHAT_TEMP_AND_SCHEDULE,
                            size = ContextualHelpSize.INLINE
                        )
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                }

                if (families.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(families) { fam ->
                            FilterChip(
                                selected = targetFamilyId == fam.familyId,
                                onClick = { targetFamilyId = fam.familyId },
                                label = { Text(fam.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; errMsg = null },
                    label = { Text(stringResource(if (editing == null) R.string.chat_schm_new_label else R.string.chat_schm_editing_label)) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.chat_schm_date_req),
                        isoDate = dateIso,
                        minIsoDate = LocalDate.now().toString(),
                        onDateSelected = { dateIso = it; errMsg = null },
                        modifier = Modifier.weight(1f)
                    )
                    com.feliz.medfamilia.ui.components.MedTimeSelectorField(
                        label = stringResource(R.string.chat_schm_time_req),
                        timeHhMm = timeHm,
                        onTimeSelected = { timeHm = it; errMsg = null },
                        dialogTitle = stringResource(R.string.chat_schm_time_dialog_title),
                        modifier = Modifier.weight(1f)
                    )
                }

                errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                Button(
                    onClick = {
                        val clean = text.trim()
                        if (clean.isBlank()) {
                            errMsg = context.getString(R.string.chat_schm_err_empty)
                            return@Button
                        }
                        val parsedTime = runCatching { LocalTime.parse(timeHm.trim(), DateTimeFormatter.ofPattern("H:mm")) }.getOrNull()
                        val parsedDate = runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull()
                        if (parsedDate == null || parsedTime == null) {
                            errMsg = context.getString(R.string.chat_schm_err_datetime)
                            return@Button
                        }
                        val scheduledMs = LocalDateTime.of(parsedDate, parsedTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        val fam = families.firstOrNull { it.familyId == targetFamilyId } ?: activeFamily
                        onSaveScheduled(
                            (editing ?: ScheduledChatMessage()).copy(
                                familyId = fam?.familyId.orEmpty(),
                                familyName = fam?.name.orEmpty(),
                                text = clean,
                                scheduledDate = parsedDate.toString(),
                                scheduledTime = parsedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                                scheduledAtMillis = scheduledMs,
                                status = "PENDIENTE"
                            )
                        )
                        editing = null
                        text = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { ActionButtonLabel(stringResource(if (editing == null) R.string.chat_schm_schedule_btn else R.string.action_save_changes), Icons.Default.Schedule) }

                HorizontalDivider()
                LabelWithCounterBadge(
                    label = stringResource(R.string.chat_schm_queue_title),
                    count = scheduledMessages.size,
                    tone = CounterBadgeTone.NEUTRAL,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true,
                    textStyle = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    fillTextWeight = true,
                    modifier = Modifier.fillMaxWidth()
                )
                scheduledMessages.forEach { s ->
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.scheduledDate} ${s.scheduledTime}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(s.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            Text(s.text, style = MaterialTheme.typography.bodySmall)
                            if (s.deferredByClosure && s.status == "PENDIENTE") {
                                Text(
                                    text = stringResource(R.string.chat_schm_deferred),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            if (s.executedDateTimeDisplay.isNotBlank()) {
                                Text(stringResource(R.string.chat_schm_sent_on_fmt, s.executedDateTimeDisplay), style = MaterialTheme.typography.labelSmall, color = MedTheme.colors.success)
                            }
                            if (s.status == "PENDIENTE") {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = {
                                        editing = s; text = s.text; dateIso = s.scheduledDate; timeHm = s.scheduledTime
                                    }) { ActionButtonLabel(stringResource(R.string.note_edit_btn), Icons.Default.Edit, iconSize = 15.dp) }
                                    TextButton(onClick = { cancelTarget = s }) {
                                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 15.dp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MentionsListDialog(
    mentions: List<ChatMessage>,
    onJumpTo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            LabelWithCounterBadge(
                label = stringResource(R.string.chat_ment_title),
                count = mentions.size,
                tone = CounterBadgeTone.PRIMARY,
                size = CounterBadgeSize.STANDARD,
                showZero = true,
                fontWeight = FontWeight.Bold,
                fillTextWeight = true
            )
        },
        text = {
            if (mentions.isEmpty()) {
                Text(stringResource(R.string.chat_ment_empty), style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mentions.sortedByDescending { it.createdAt }, key = { it.messageId }) { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable { onJumpTo(msg.messageId); onDismiss() }
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (com.feliz.medfamilia.util.UserDisplayNameResolver.isValidDisplayName(msg.senderName, msg.senderId)) {
                                            msg.senderName.trim()
                                        } else {
                                            com.feliz.medfamilia.util.UserDisplayNameResolver.FALLBACK_UNNAMED
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text("${DateTimeUtils.formatDateDisplay(msg.dateKey)} ${ChatPolicies.formatMessageTime(LocalContext.current, msg.createdAt)}", style = MaterialTheme.typography.labelSmall)
                                }
                                Text(msg.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@Composable
fun MessageReadersDialog(
    message: ChatMessage,
    memberProfiles: Map<String, User>,
    members: List<FamilyMember>,
    canSeeReaders: Boolean,
    onDismiss: () -> Unit
) {
    val summary = remember(message, members) {
        ChatPolicies.computeReceiptSummary(message, members)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.chat_read_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(
                                when (summary.status) {
                                    MessageReadStatus.SENDING -> R.string.chat_read_st_sending
                                    MessageReadStatus.SENT -> R.string.chat_read_st_sent
                                    MessageReadStatus.DELIVERED -> R.string.chat_read_st_delivered
                                    MessageReadStatus.READ -> R.string.chat_read_st_read
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(
                                R.string.chat_read_summary_fmt,
                                summary.totalRecipients,
                                summary.deliveredCount,
                                summary.readCount,
                                summary.pendingReadCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (!canSeeReaders) {
                    Text(
                        stringResource(R.string.chat_read_restricted),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LabelWithCounterBadge(
                        label = stringResource(R.string.chat_read_by_title),
                        count = summary.readCount,
                        tone = CounterBadgeTone.CHAT,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true,
                        textStyle = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    val profileNames = memberProfiles.mapValues { it.value.nombre }
                    if (summary.readEntries.isEmpty()) {
                        Text(stringResource(R.string.chat_read_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        summary.readEntries.forEach { (uid, ts) ->
                            val member = members.firstOrNull { it.uid == uid }
                            val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = member?.name,
                                knownUid = uid,
                                resolvedProfiles = profileNames
                            )
                            val timeLabel = if (ts > 0L) ChatPolicies.formatMessageTime(LocalContext.current, ts) else stringResource(R.string.chat_read_confirmed)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.feliz.medfamilia.ui.components.UserAvatar(
                                    user = memberProfiles[uid],
                                    fallbackUid = uid,
                                    fallbackName = name,
                                    size = 22.dp
                                )
                                Icon(MedIcons.DoneAll, contentDescription = stringResource(R.string.chat_read_tag_read), modifier = Modifier.size(16.dp), tint = MedBrandBlue)
                                Text("$name · $timeLabel", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 2.dp))
                    LabelWithCounterBadge(
                        label = stringResource(R.string.chat_read_delivered_title),
                        count = summary.deliveredCount,
                        tone = CounterBadgeTone.PRIMARY,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true,
                        textStyle = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (summary.deliveredEntries.isEmpty()) {
                        Text(stringResource(R.string.chat_read_none_delivered), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        summary.deliveredEntries.forEach { (uid, ts) ->
                            val member = members.firstOrNull { it.uid == uid }
                            val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = member?.name,
                                knownUid = uid,
                                resolvedProfiles = profileNames
                            )
                            val hasRead = summary.readEntries.any { it.first == uid }
                            val tag = stringResource(if (hasRead) R.string.chat_read_tag_read else R.string.chat_read_tag_delivered)
                            val timeLabel = if (ts > 0L) ChatPolicies.formatMessageTime(LocalContext.current, ts) else ""
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.feliz.medfamilia.ui.components.UserAvatar(
                                    user = memberProfiles[uid],
                                    fallbackUid = uid,
                                    fallbackName = name,
                                    size = 22.dp
                                )
                                Icon(
                                    MedIcons.DoneAll,
                                    contentDescription = tag,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (hasRead) MedBrandBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("$name · $tag${if (timeLabel.isNotBlank()) " ($timeLabel)" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    if (summary.pendingReadUids.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                        LabelWithCounterBadge(
                            label = stringResource(R.string.chat_read_pending_title),
                            count = summary.pendingReadCount,
                            tone = CounterBadgeTone.NEUTRAL,
                            size = CounterBadgeSize.COMPACT,
                            showZero = false,
                            textStyle = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        summary.pendingReadUids.forEach { uid ->
                            val member = members.firstOrNull { it.uid == uid }
                            val name = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                candidateName = member?.name,
                                knownUid = uid,
                                resolvedProfiles = profileNames
                            )
                            val deliv = uid !in summary.pendingDeliveryUids
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.feliz.medfamilia.ui.components.UserAvatar(
                                    user = memberProfiles[uid],
                                    fallbackUid = uid,
                                    fallbackName = name,
                                    size = 22.dp
                                )
                                Text(
                                    "$name (${stringResource(if (deliv) R.string.chat_read_delivered_unread else R.string.chat_read_not_delivered)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

private data class ReactionParticipantEntry(
    val uid: String,
    val emoji: String,
    val isMe: Boolean,
    val displayName: String,
    val user: User?
)

@Composable
fun MessageReactionsDialog(
    message: ChatMessage,
    currentUid: String,
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    onRemoveMyReaction: (onResult: (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeLocale = AppLocaleManager.activeLocale()
    val profileNames = remember(memberProfiles) {
        memberProfiles.mapValues { it.value.nombre }
    }
    val memberByUid = remember(members) {
        members.associateBy { it.uid }
    }
    val emojiGroups = remember(message.reactions) {
        message.reactions.entries
            .map { (emoji, uids) -> emoji to uids.distinct() }
            .filter { it.second.isNotEmpty() }
            .sortedWith(compareByDescending<Pair<String, List<String>>> { it.second.size }.thenBy { it.first })
    }
    val allEntries = remember(emojiGroups, currentUid, memberByUid, memberProfiles, profileNames, activeLocale) {
        emojiGroups.flatMap { (emoji, uids) ->
            uids.map { uid ->
                val resolvedName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                    candidateName = memberByUid[uid]?.name,
                    knownUid = uid,
                    resolvedProfiles = profileNames
                )
                ReactionParticipantEntry(
                    uid = uid,
                    emoji = emoji,
                    isMe = uid == currentUid,
                    displayName = resolvedName,
                    user = memberProfiles[uid]
                )
            }
        }
            .distinctBy { it.uid to it.emoji }
            .sortedWith(
                compareByDescending<ReactionParticipantEntry> { it.isMe }
                    .thenBy { it.displayName.lowercase(activeLocale) }
                    .thenBy { it.emoji }
            )
    }
    val totalCount = allEntries.size
    val availableEmojis = remember(emojiGroups) { emojiGroups.map { it.first } }

    var selectedEmoji by remember(message.messageId) { mutableStateOf<String?>(null) }
    var isRemoving by remember(message.messageId) { mutableStateOf(false) }
    var removeError by remember(message.messageId) { mutableStateOf<String?>(null) }

    LaunchedEffect(availableEmojis) {
        if (selectedEmoji != null && selectedEmoji !in availableEmojis) {
            selectedEmoji = null
        }
    }
    LaunchedEffect(totalCount) {
        if (totalCount == 0) {
            onDismiss()
        }
    }

    val filteredEntries = remember(allEntries, selectedEmoji) {
        if (selectedEmoji == null) allEntries
        else allEntries.filter { it.emoji == selectedEmoji }
    }
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.72f).dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 420.dp)
                .heightIn(max = maxDialogHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Título centrado con botón de cierre arriba a la derecha
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_rxn_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 44.dp)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(40.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // Filtros dinámicos por emoji
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "filter_all") {
                        val allSelected = selectedEmoji == null
                        FilterChip(
                            selected = allSelected,
                            onClick = { selectedEmoji = null },
                            label = {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.chat_wp_all_f),
                                    count = totalCount,
                                    tone = if (allSelected) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                    items(emojiGroups, key = { "filter_${it.first}" }) { (emoji, uids) ->
                        val chipSelected = selectedEmoji == emoji
                        FilterChip(
                            selected = chipSelected,
                            onClick = { selectedEmoji = emoji },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = uids.size.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        )
                    }
                }

                HorizontalDivider(
                    color = com.feliz.medfamilia.ui.theme.MedTheme.colors.subtleDivider,
                    modifier = Modifier.padding(top = 4.dp)
                )

                removeError?.let { errText ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = com.feliz.medfamilia.ui.theme.MedTheme.colors.dangerContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodySmall,
                            color = com.feliz.medfamilia.ui.theme.MedTheme.colors.onDangerContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filteredEntries, key = { "${it.uid}_${it.emoji}" }) { entry ->
                        key(entry.uid, entry.emoji) {
                            val rowModifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .let { base ->
                                    if (entry.isMe) {
                                        base.clickable(enabled = !isRemoving) {
                                            isRemoving = true
                                            removeError = null
                                            onRemoveMyReaction { res ->
                                                isRemoving = false
                                                res.onFailure { err ->
                                                    removeError = err.message ?: context.getString(R.string.chat_rxn_remove_error)
                                                }
                                            }
                                        }
                                    } else {
                                        base
                                    }
                                }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (entry.isMe) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = rowModifier
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    com.feliz.medfamilia.ui.components.UserAvatar(
                                        user = entry.user,
                                        fallbackUid = entry.uid,
                                        fallbackName = entry.displayName,
                                        size = 40.dp
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (entry.isMe) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.chat_rxn_you_badge),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (entry.isMe) {
                                            Text(
                                                text = stringResource(R.string.chat_rxn_tap_remove),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (entry.isMe && isRemoving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = entry.emoji,
                                            fontSize = 22.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditHistoryDialog(
    message: ChatMessage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.chat_ehist_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.chat_ehist_current), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text(message.text, style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Text(stringResource(R.string.chat_ehist_previous), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                message.editHistory.reversed().forEach { entry ->
                    Column {
                        Text(entry.previousText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            stringResource(R.string.chat_ehist_edited_at_fmt, ChatPolicies.formatMessageTime(LocalContext.current, entry.editedAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) } }
    )
}

@Composable
fun FullMediaViewerDialog(
    message: ChatMessage,
    mediaMessages: List<ChatMessage> = listOf(message),
    mediaPrefs: ChatMediaPreferences = ChatMediaPreferences(),
    canReply: (ChatMessage) -> Boolean = { true },
    canStar: (ChatMessage) -> Boolean = { false },
    canForward: (ChatMessage) -> Boolean = { !it.deletedForAll && it.type != ChatMessageType.POLL.name },
    onReply: ((ChatMessage) -> Unit)? = null,
    onToggleStar: ((ChatMessage) -> Unit)? = null,
    onForward: ((ChatMessage) -> Unit)? = null,
    onShareMedia: ((ChatMessage) -> Unit)? = null,
    onToggleFavoriteMedia: ((ChatMessage) -> Unit)? = null,
    onOpenAddToPack: ((ChatMessage) -> Unit)? = null,
    onDownloadMedia: (ChatMessage) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val items = remember(mediaMessages, message.messageId) {
        val cleaned = mediaMessages.filter {
            !it.deletedForAll && it.mediaUrl.isNotBlank() &&
                it.type in setOf(
                    ChatMessageType.IMAGE.name,
                    ChatMessageType.GIF.name,
                    ChatMessageType.STICKER.name,
                    ChatMessageType.VIDEO.name
                )
        }
        if (cleaned.any { it.messageId == message.messageId }) cleaned else listOf(message) + cleaned
    }
    val initialIdx = remember(items, message.messageId) {
        items.indexOfFirst { it.messageId == message.messageId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { items.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val activeMessage = items.getOrNull(currentPage) ?: message

    var scale by remember(activeMessage.messageId) { mutableFloatStateOf(1f) }
    var offsetX by remember(activeMessage.messageId) { mutableFloatStateOf(0f) }
    var offsetY by remember(activeMessage.messageId) { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val isVideo = activeMessage.type == ChatMessageType.VIDEO.name

    DisposableEffect(Unit) {
        onDispose { ChatVideoPlaybackCoordinator.stopAll() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .onSizeChanged { viewportSize = it }
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isVideo && scale <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageMsg = items[page]
                val pageIsVideo = pageMsg.type == ChatMessageType.VIDEO.name
                val videoPreview = remember(pageMsg.messageId, pageMsg.mediaUrl, pageIsVideo) {
                    if (pageIsVideo) {
                        ChatVideoLinkParser.parseVideoUrl(pageMsg.mediaUrl)?.copy(
                            title = pageMsg.mediaTitle.ifBlank { context.getString(R.string.chat_vid_shared_fallback) },
                            thumbnailUrl = pageMsg.mediaThumbnailUrl,
                            sourceMessageId = pageMsg.messageId
                        )
                    } else null
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!pageIsVideo) {
                                Modifier
                                    .pointerInput(pageMsg.messageId) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                if (scale > 1.05f) {
                                                    scale = 1f; offsetX = 0f; offsetY = 0f
                                                } else {
                                                    scale = 2.5f
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(pageMsg.messageId) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                            scale = nextScale
                                            if (nextScale <= 1.01f) {
                                                offsetX = 0f; offsetY = 0f
                                            } else {
                                                val maxX = (viewportSize.width * (nextScale - 1f)) / 2f
                                                val maxY = (viewportSize.height * (nextScale - 1f)) / 2f
                                                offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                                offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                                            }
                                        }
                                    }
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (pageIsVideo && videoPreview != null) {
                        val isCurrent = page == currentPage
                        if (isCurrent) {
                            when (ChatVideoLinkParser.resolvePlaybackMechanism(videoPreview)) {
                                com.feliz.medfamilia.data.model.VideoPlaybackMechanism.NATIVE_EXOPLAYER ->
                                    NativeMedia3VideoPlayer(
                                        videoUrl = videoPreview.canonicalUrl.ifBlank { pageMsg.mediaUrl },
                                        isCompactInline = false,
                                        isFullscreen = true,
                                        onOpenExternal = { openVideoExternalUrl(context, videoPreview) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 96.dp)
                                            .aspectRatio(16f / 9f)
                                    )
                                com.feliz.medfamilia.data.model.VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED ->
                                    OfficialEmbedVideoPlayer(
                                        preview = videoPreview,
                                        autoplay = true,
                                        onOpenExternal = { openVideoExternalUrl(context, videoPreview) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 96.dp)
                                            .aspectRatio(16f / 9f)
                                    )
                                else ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ChatMediaPreview(
                                            url = pageMsg.mediaThumbnailUrl.ifBlank { videoPreview.thumbnailUrl },
                                            contentDescription = pageMsg.mediaTitle,
                                            modifier = Modifier.fillMaxWidth().height(260.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                        Button(onClick = { openVideoExternalUrl(context, videoPreview) }) {
                                            Text(stringResource(R.string.chat_pack_open_video))
                                        }
                                    }
                            }
                        }
                    } else {
                        ChatMediaPreview(
                            url = pageMsg.mediaUrl,
                            contentDescription = pageMsg.mediaTitle,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 84.dp)
                                .graphicsLayer(
                                    scaleX = if (page == currentPage) scale else 1f,
                                    scaleY = if (page == currentPage) scale else 1f,
                                    translationX = if (page == currentPage) offsetX else 0f,
                                    translationY = if (page == currentPage) offsetY else 0f
                                ),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }

            // Top bar: sender/date/index + zoom reset + download + close
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeMessage.senderName.ifBlank { stringResource(R.string.chat_mv_media_fallback) },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val viewerCtx = LocalContext.current
                    val metaLine = buildList {
                        if (activeMessage.createdAt > 0L) add(ChatPolicies.formatMessageTime(viewerCtx, activeMessage.createdAt))
                        if (items.size > 1) add("${currentPage + 1} / ${items.size}")
                    }.joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (!isVideo && scale > 1.05f) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.clickable {
                            scale = 1f; offsetX = 0f; offsetY = 0f
                        }
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chat_mv_zoom_reset_fmt,
                                String.format(AppLocaleManager.activeLocale(), "%.1f", scale)
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                if (activeMessage.mediaUrl.isNotBlank() && !isVideo) {
                    FilledTonalIconButton(
                        onClick = { onDownloadMedia(activeMessage) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.15f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Download, contentDescription = stringResource(R.string.action_download))
                    }
                }
                if (activeMessage.mediaUrl.isNotBlank() && (onToggleFavoriteMedia != null || onOpenAddToPack != null)) {
                    var showMoreMenu by remember(activeMessage.messageId) { mutableStateOf(false) }
                    val activeType = runCatching { ChatMessageType.valueOf(activeMessage.type) }
                        .getOrDefault(ChatMessageType.IMAGE)
                    val activeMediaItem = remember(activeMessage.messageId, activeMessage.mediaUrl, activeType) {
                        ChatMediaItem(
                            id = "chat_${activeMessage.messageId}",
                            title = activeMessage.mediaTitle.ifBlank { activeMessage.text.take(40) },
                            url = activeMessage.mediaUrl,
                            thumbnailUrl = activeMessage.mediaThumbnailUrl.ifBlank { activeMessage.mediaUrl },
                            kind = activeType,
                            source = context.getString(R.string.chat_family_fallback),
                            sourceMessageId = activeMessage.messageId
                        )
                    }
                    val activeCategory = ChatMediaLibraryPolicy.categoryFor(activeMediaItem)
                    val isFav = ChatMediaLibraryPolicy.isFavorite(mediaPrefs, activeMessage.mediaUrl)
                    val supportsPacks = ChatMediaLibraryPolicy.supportsPacks(activeCategory)
                    if (onToggleFavoriteMedia != null || (supportsPacks && onOpenAddToPack != null)) {
                        Box {
                            FilledTonalIconButton(
                                onClick = { showMoreMenu = true },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.15f),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_mv_more_cd))
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                if (onToggleFavoriteMedia != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(if (isFav) R.string.chat_pack_fav_remove else R.string.chat_pack_fav_add)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = null,
                                                tint = if (isFav) MedTheme.colors.warning else LocalContentColor.current
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            onToggleFavoriteMedia(activeMessage)
                                        }
                                    )
                                }
                                if (supportsPacks && onOpenAddToPack != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.chat_pack_add_to_pack)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.FolderSpecial,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            onOpenAddToPack(activeMessage)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.15f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            // Prev/Next navigation buttons when multiple media items exist
            if (items.size > 1 && currentPage > 0) {
                FilledTonalIconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(currentPage - 1) } },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.chat_mv_prev_cd))
                }
            }
            if (items.size > 1 && currentPage < items.lastIndex) {
                FilledTonalIconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(currentPage + 1) } },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.chat_mv_next_cd))
                }
            }

            // Bottom bar: optional caption + 4 equal-width actions (Reply, Star, Forward, Share)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val caption = activeMessage.text.ifBlank { activeMessage.mediaTitle }.trim()
                if (caption.isNotBlank()) {
                    Text(
                        text = caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                val viewerFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val actionLabelSizeSp = (11.5f * viewerFontScale.coerceAtMost(1.2f) / viewerFontScale).sp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onReply != null && canReply(activeMessage)) {
                        MediaViewerActionItem(
                            label = stringResource(R.string.chat_bub_reply),
                            icon = Icons.AutoMirrored.Filled.Reply,
                            contentColor = Color.White,
                            labelFontSize = actionLabelSizeSp,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onReply(activeMessage)
                                onDismiss()
                            }
                        )
                    }
                    if (onToggleStar != null && canStar(activeMessage)) {
                        MediaViewerActionItem(
                            label = stringResource(if (activeMessage.starred) R.string.chat_bub_starred else R.string.chat_mv_star_btn),
                            icon = if (activeMessage.starred) Icons.Default.Star else Icons.Default.StarBorder,
                            contentColor = if (activeMessage.starred) MedTheme.colors.warning else Color.White,
                            labelFontSize = actionLabelSizeSp,
                            modifier = Modifier.weight(1f),
                            onClick = { onToggleStar(activeMessage) }
                        )
                    }
                    if (onForward != null && canForward(activeMessage)) {
                        MediaViewerActionItem(
                            label = stringResource(R.string.chat_bub_forward),
                            icon = Icons.AutoMirrored.Filled.Forward,
                            contentColor = Color.White,
                            labelFontSize = actionLabelSizeSp,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onForward(activeMessage)
                                onDismiss()
                            }
                        )
                    }
                    if (activeMessage.mediaUrl.isNotBlank()) {
                        MediaViewerActionItem(
                            label = stringResource(R.string.action_share),
                            icon = Icons.Default.Share,
                            contentColor = Color.White,
                            labelFontSize = actionLabelSizeSp,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (onShareMedia != null) {
                                    onShareMedia(activeMessage)
                                } else {
                                    scope.launch {
                                        val msgType = runCatching { ChatMessageType.valueOf(activeMessage.type) }
                                            .getOrDefault(ChatMessageType.IMAGE)
                                        ChatMediaService.shareAttachment(
                                            context = context,
                                            rawUrl = activeMessage.mediaUrl,
                                            title = activeMessage.mediaTitle.ifBlank { "media" },
                                            type = msgType
                                        ).onFailure {
                                            Toast.makeText(context, it.message ?: context.getString(R.string.chat_gallery_share_failed), Toast.LENGTH_SHORT).show()
                                        }
                                    }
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
private fun MediaViewerActionItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentColor: Color,
    labelFontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = labelFontSize, lineHeight = labelFontSize * 1.2f),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Visualizador ampliado de la fotografía del grupo familiar (estilo WhatsApp).
 * Mantiene proporción original, admite pinch-to-zoom, desplazamiento, doble toque,
 * botón de cierre y lápiz de edición visible únicamente para usuarios autorizados.
 */
@Composable
fun GroupPhotoViewerDialog(
    photoUrl: String,
    groupName: String,
    canEditPhoto: Boolean,
    onEditPhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    val effectiveUrl = photoUrl.ifBlank { "preset://ic_logo" }
    var scale by remember(effectiveUrl) { mutableFloatStateOf(1f) }
    var offsetX by remember(effectiveUrl) { mutableFloatStateOf(0f) }
    var offsetY by remember(effectiveUrl) { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .onSizeChanged { viewportSize = it }
                .pointerInput(effectiveUrl) {
                    detectTapGestures(
                        onTap = {
                            if (scale <= 1.05f) onDismiss()
                        },
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(effectiveUrl) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        if (nextScale <= 1.01f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            val maxX = (viewportSize.width * (nextScale - 1f)) / 2f
                            val maxY = (viewportSize.height * (nextScale - 1f)) / 2f
                            offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                            offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            ChatMediaPreview(
                url = effectiveUrl,
                contentDescription = stringResource(R.string.chat_grp_photo_cd_fmt, groupName),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 72.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    ),
                contentScale = ContentScale.Fit
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = groupName.ifBlank { stringResource(R.string.chat_family_fallback) },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scale > 1.05f) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier.clickable {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.chat_mv_zoom_reset_fmt,
                                    String.format(AppLocaleManager.activeLocale(), "%.1f", scale)
                                ),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (canEditPhoto) {
                        FilledTonalIconButton(
                            onClick = onEditPhoto,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.65f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.chat_gpv_edit_cd))
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}
