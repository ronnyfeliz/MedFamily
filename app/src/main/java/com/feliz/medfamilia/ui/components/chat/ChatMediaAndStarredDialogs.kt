package com.feliz.medfamilia.ui.components.chat

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.data.model.VideoPlaybackMechanism
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ChatGalleryEntry
import com.feliz.medfamilia.util.ChatMediaCategorized
import com.feliz.medfamilia.util.ChatMediaCategory
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.DateTimeUtils
import kotlinx.coroutines.launch

@Composable
fun StarredMessagesDialog(
    starredMessages: List<ChatMessage>,
    memberProfiles: Map<String, User>,
    canManageStarred: Boolean,
    allowMemberManageStarred: Boolean,
    onJumpTo: (String) -> Unit,
    onRemoveStar: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Star, contentDescription = null, tint = MedTheme.colors.warning)
                Column(modifier = Modifier.weight(1f)) {
                    LabelWithCounterBadge(
                        label = stringResource(R.string.chat_star_title),
                        count = starredMessages.size,
                        tone = CounterBadgeTone.WARNING,
                        size = CounterBadgeSize.STANDARD,
                        showZero = true,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (allowMemberManageStarred) {
                            stringResource(R.string.chat_star_sub_all)
                        } else {
                            stringResource(R.string.chat_star_sub_admins)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ContextualHelpIcon(
                    topic = HelpTopic.CHAT_PIN_STAR_ACTION,
                    size = ContextualHelpSize.INLINE
                )
            }
        },
        text = {
            if (starredMessages.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.chat_star_empty),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        stringResource(R.string.chat_star_empty_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(starredMessages, key = { it.messageId }) { msg ->
                        val prof = memberProfiles[msg.senderId]
                        val starredCtx = LocalContext.current
                        val dateTimeLabel = "${DateTimeUtils.formatDateDisplay(msg.dateKey)} · ${ChatPolicies.formatMessageTime(starredCtx, msg.createdAt)}"
                        val preview = if (ChatPolicies.isSystemEvent(msg)) {
                            com.feliz.medfamilia.util.ChatSystemEventPolicy.resolveLocalizedText(starredCtx, msg)
                        } else {
                            msg.text.ifBlank {
                                ChatPolicies.formatTypePreview(starredCtx, msg.type, msg.mediaTitle).ifBlank { msg.type }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MedTheme.colors.warning.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpTo(msg.messageId); onDismiss() }
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                val senderLabel = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                    candidateName = msg.senderName,
                                    knownUid = msg.senderId,
                                    resolvedProfiles = memberProfiles.mapValues { it.value.nombre }
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    UserAvatar(
                                        user = prof,
                                        fallbackUid = msg.senderId,
                                        fallbackName = senderLabel,
                                        size = 28.dp
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = senderLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = dateTimeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp), tint = MedTheme.colors.warning)
                                }
                                Text(
                                    text = preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (msg.starredByName.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.chat_star_by_fmt, msg.starredByName),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { onJumpTo(msg.messageId); onDismiss() }) {
                                        ActionButtonLabel(stringResource(R.string.chat_star_jump_btn), Icons.AutoMirrored.Filled.Chat, iconSize = 16.dp)
                                    }
                                    if (canManageStarred) {
                                        TextButton(onClick = { onRemoveStar(msg) }) {
                                            ActionButtonLabel(stringResource(R.string.chat_star_remove_btn), Icons.Default.StarBorder, iconSize = 16.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 16.dp) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatMediaGalleryDialog(
    familyName: String,
    isLoading: Boolean,
    categorized: ChatMediaCategorized,
    onJumpToMessage: (String) -> Unit,
    onOpenVideo: (OnlineVideoPreview) -> Unit = {},
    onOpenFullMedia: (ChatGalleryEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val categories = ChatMediaCategory.entries
    var busyEntryId by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(14.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(stringResource(R.string.chat_gallery_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = pluralStringResource(R.plurals.chat_gallery_subtitle, categorized.totalCount, familyName, categorized.totalCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 16.dp) }
                }

                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 4.dp) {
                    categories.forEachIndexed { idx, cat ->
                        val count = when (cat) {
                            ChatMediaCategory.PHOTOS -> categorized.photos.size
                            ChatMediaCategory.VIDEOS -> categorized.videos.size
                            ChatMediaCategory.DOCUMENTS -> categorized.documents.size
                            ChatMediaCategory.AUDIOS -> categorized.audios.size
                            ChatMediaCategory.LINKS -> categorized.links.size
                        }
                        val catLabel = stringResource(
                            when (cat) {
                                ChatMediaCategory.PHOTOS -> R.string.chat_gallery_cat_photos
                                ChatMediaCategory.VIDEOS -> R.string.chat_gallery_cat_videos
                                ChatMediaCategory.DOCUMENTS -> R.string.chat_gallery_cat_docs
                                ChatMediaCategory.AUDIOS -> R.string.chat_gallery_cat_audios
                                ChatMediaCategory.LINKS -> R.string.chat_gallery_cat_links
                            }
                        )
                        Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }) {
                            LabelWithCounterBadge(
                                label = catLabel,
                                count = count,
                                tone = if (selectedTab == idx) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                if (isLoading) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator()
                            Text(stringResource(R.string.chat_gallery_loading), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    return@Card
                }

                val currentCat = categories[selectedTab]
                val currentCatLabel = stringResource(
                    when (currentCat) {
                        ChatMediaCategory.PHOTOS -> R.string.chat_gallery_cat_photos
                        ChatMediaCategory.VIDEOS -> R.string.chat_gallery_cat_videos
                        ChatMediaCategory.DOCUMENTS -> R.string.chat_gallery_cat_docs
                        ChatMediaCategory.AUDIOS -> R.string.chat_gallery_cat_audios
                        ChatMediaCategory.LINKS -> R.string.chat_gallery_cat_links
                    }
                )
                val entries = when (currentCat) {
                    ChatMediaCategory.PHOTOS -> categorized.photos
                    ChatMediaCategory.VIDEOS -> categorized.videos
                    ChatMediaCategory.DOCUMENTS -> categorized.documents
                    ChatMediaCategory.AUDIOS -> categorized.audios
                    ChatMediaCategory.LINKS -> categorized.links
                }

                if (entries.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.chat_gallery_empty_fmt, currentCatLabel.lowercase(AppLocaleManager.activeLocale())),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    return@Card
                }

                if (currentCat == ChatMediaCategory.PHOTOS) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 135.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        gridItems(entries, key = { it.id }) { item ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clickable(enabled = item.isAvailable) {
                                                onDismiss()
                                                onOpenFullMedia(item)
                                            }
                                    ) {
                                        if (item.isAvailable) {
                                            ChatMediaPreview(
                                                url = item.url,
                                                contentDescription = item.title,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.BrokenImage, contentDescription = stringResource(R.string.common_unavailable))
                                            }
                                        }
                                    }
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(item.senderName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            ChatPolicies.formatMessageTime(context, item.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            IconButton(
                                                onClick = { onDismiss(); onJumpToMessage(item.messageId) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(MedIcons.OpenExternal, contentDescription = stringResource(R.string.chat_star_jump_btn), modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                enabled = busyEntryId != item.id && item.isAvailable,
                                                onClick = {
                                                    busyEntryId = item.id
                                                    scope.launch {
                                                        ChatMediaService.downloadAttachmentToDownloads(context, item.url, item.title, item.messageType)
                                                            .onSuccess {
                                                                Toast.makeText(context, context.getString(R.string.chat_gallery_saved_downloads), Toast.LENGTH_SHORT).show()
                                                            }
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: context.getString(R.string.common_unavailable), Toast.LENGTH_SHORT).show()
                                                            }
                                                        busyEntryId = null
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = stringResource(R.string.action_download), modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                enabled = busyEntryId != item.id && item.isAvailable,
                                                onClick = {
                                                    busyEntryId = item.id
                                                    scope.launch {
                                                        ChatMediaService.shareAttachment(context, item.url, item.title, item.messageType)
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: context.getString(R.string.chat_gallery_share_failed), Toast.LENGTH_SHORT).show()
                                                            }
                                                        busyEntryId = null
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Icon(
                                                imageVector = when (currentCat) {
                                                    ChatMediaCategory.VIDEOS -> Icons.Default.PlayCircle
                                                    ChatMediaCategory.AUDIOS -> Icons.Default.Audiotrack
                                                    ChatMediaCategory.LINKS -> Icons.Default.Link
                                                    else -> Icons.Default.Description
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(8.dp).size(22.dp)
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = item.title.ifBlank { currentCatLabel },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.senderName} · ${ChatPolicies.formatPinDateTime(context, item.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (currentCat == ChatMediaCategory.LINKS) {
                                                Text(
                                                    text = item.url,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        TextButton(
                                            onClick = { onDismiss(); onJumpToMessage(item.messageId) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.chat_star_jump_btn), Icons.AutoMirrored.Filled.Chat, iconSize = 15.dp, spacing = 4.dp)
                                        }
                                        val parsedVideoEntry = remember(item.url, currentCat) {
                                            if (currentCat == ChatMediaCategory.VIDEOS || currentCat == ChatMediaCategory.LINKS) {
                                                ChatVideoLinkParser.parseVideoUrl(item.url)
                                            } else {
                                                null
                                            }
                                        }
                                        if (currentCat == ChatMediaCategory.LINKS) {
                                            TextButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(item.url))
                                                    Toast.makeText(context, context.getString(R.string.chat_gallery_link_copied), Toast.LENGTH_SHORT).show()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.action_copy), Icons.Default.ContentCopy, iconSize = 15.dp, spacing = 4.dp)
                                            }
                                            if (parsedVideoEntry != null && ChatVideoLinkParser.canPlayInternally(parsedVideoEntry)) {
                                                TextButton(
                                                    enabled = item.isAvailable,
                                                    onClick = {
                                                        onOpenVideo(
                                                            parsedVideoEntry.copy(
                                                                title = item.title.ifBlank { parsedVideoEntry.title },
                                                                sourceMessageId = item.messageId
                                                            )
                                                        )
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) { ActionButtonLabel(stringResource(R.string.action_play), Icons.Default.PlayCircle, iconSize = 15.dp, spacing = 4.dp) }
                                            } else {
                                                TextButton(
                                                    onClick = {
                                                        runCatching {
                                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.url)).apply {
                                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                            }
                                                            context.startActivity(intent)
                                                        }.onFailure {
                                                            Toast.makeText(context, context.getString(R.string.chat_gallery_open_link_failed), Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) { ActionButtonLabel(stringResource(R.string.action_open), MedIcons.OpenExternal, iconSize = 15.dp, spacing = 4.dp) }
                                            }
                                        } else if (currentCat == ChatMediaCategory.VIDEOS && parsedVideoEntry != null) {
                                            val canPlayInternal = ChatVideoLinkParser.canPlayInternally(parsedVideoEntry)
                                            val mechanism = ChatVideoLinkParser.resolvePlaybackMechanism(parsedVideoEntry)
                                            TextButton(
                                                enabled = item.isAvailable,
                                                onClick = {
                                                    if (canPlayInternal) {
                                                        onOpenVideo(
                                                            parsedVideoEntry.copy(
                                                                title = item.title.ifBlank { parsedVideoEntry.title },
                                                                sourceMessageId = item.messageId
                                                            )
                                                        )
                                                    } else {
                                                        openVideoExternalUrl(context, parsedVideoEntry)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                ActionButtonLabel(
                                                    if (canPlayInternal) stringResource(R.string.action_play) else stringResource(R.string.action_open),
                                                    if (canPlayInternal) Icons.Default.PlayCircle else MedIcons.OpenExternal,
                                                    iconSize = 15.dp,
                                                    spacing = 4.dp
                                                )
                                            }
                                            if (mechanism == VideoPlaybackMechanism.NATIVE_EXOPLAYER) {
                                                TextButton(
                                                    enabled = busyEntryId != item.id && item.isAvailable,
                                                    onClick = {
                                                        busyEntryId = item.id
                                                        scope.launch {
                                                            ChatMediaService.downloadAttachmentToDownloads(context, item.url, item.title, item.messageType)
                                                                .onSuccess {
                                                                    Toast.makeText(context, context.getString(R.string.chat_gallery_saved_downloads), Toast.LENGTH_SHORT).show()
                                                                }
                                                                .onFailure {
                                                                    Toast.makeText(context, it.message ?: context.getString(R.string.common_unavailable), Toast.LENGTH_SHORT).show()
                                                                }
                                                            busyEntryId = null
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) { ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Download, iconSize = 15.dp, spacing = 4.dp) }
                                            }
                                            TextButton(
                                                enabled = busyEntryId != item.id && item.isAvailable,
                                                onClick = {
                                                    busyEntryId = item.id
                                                    scope.launch {
                                                        ChatMediaService.shareAttachment(context, item.url, item.title, item.messageType)
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: context.getString(R.string.chat_gallery_share_failed), Toast.LENGTH_SHORT).show()
                                                            }
                                                        busyEntryId = null
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) { ActionButtonLabel(stringResource(R.string.action_share), Icons.Default.Share, iconSize = 15.dp, spacing = 4.dp) }
                                        } else {
                                            TextButton(
                                                enabled = item.isAvailable,
                                                onClick = {
                                                    ChatMediaService.openAttachmentFile(context, item.url, item.title)
                                                        .onFailure {
                                                            Toast.makeText(context, it.message ?: context.getString(R.string.chat_gallery_file_unavailable), Toast.LENGTH_SHORT).show()
                                                        }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) { ActionButtonLabel(stringResource(R.string.action_open), Icons.Default.OpenInNew, iconSize = 15.dp, spacing = 4.dp) }
                                            TextButton(
                                                enabled = busyEntryId != item.id && item.isAvailable,
                                                onClick = {
                                                    busyEntryId = item.id
                                                    scope.launch {
                                                        ChatMediaService.downloadAttachmentToDownloads(context, item.url, item.title, item.messageType)
                                                            .onSuccess {
                                                                Toast.makeText(context, context.getString(R.string.chat_gallery_saved_downloads), Toast.LENGTH_SHORT).show()
                                                            }
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: context.getString(R.string.common_unavailable), Toast.LENGTH_SHORT).show()
                                                            }
                                                        busyEntryId = null
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) { ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Download, iconSize = 15.dp, spacing = 4.dp) }
                                            TextButton(
                                                enabled = busyEntryId != item.id && item.isAvailable,
                                                onClick = {
                                                    busyEntryId = item.id
                                                    scope.launch {
                                                        ChatMediaService.shareAttachment(context, item.url, item.title, item.messageType)
                                                            .onFailure {
                                                                Toast.makeText(context, it.message ?: context.getString(R.string.chat_gallery_share_failed), Toast.LENGTH_SHORT).show()
                                                            }
                                                        busyEntryId = null
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) { ActionButtonLabel(stringResource(R.string.action_share), Icons.Default.Share, iconSize = 15.dp, spacing = 4.dp) }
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
}
