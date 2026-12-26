package com.feliz.medfamilia.ui.components.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import com.feliz.medfamilia.ui.theme.MedBrandBlue
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.data.model.ChatPinMode
import com.feliz.medfamilia.data.model.ChatPoll
import com.feliz.medfamilia.data.model.OnlineVideoPreview
import com.feliz.medfamilia.data.model.VideoPlaybackMechanism
import com.feliz.medfamilia.util.ChatOnlineLinkParser
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.OnlineLinkPreview
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MessageReadStatus
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.util.ChatEmojiCatalog
import com.feliz.medfamilia.util.ChatMediaService
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.LinkPreviewCacheEntry

@Composable
fun ChatMediaPreview(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    hideOnError: Boolean = false,
    onImageError: (() -> Unit)? = null
) {
    val context = LocalContext.current
    when {
        url.startsWith("preset://") -> {
            val resName = url.removePrefix("preset://")
            val resId = remember(resName) {
                context.resources.getIdentifier(resName, "drawable", context.packageName)
            }
            if (resId != 0) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier
                )
            } else {
                Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.chat_bub_img_fallback), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        url.startsWith("data:image/") -> {
            val bmpState by produceState<Bitmap?>(initialValue = null, key1 = url) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val b64 = url.substringAfter("base64,", "")
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }.getOrNull()
                }
            }
            if (bmpState != null) {
                Image(
                    bitmap = bmpState!!.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier
                )
            } else {
                Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }
        else -> {
            val loader = remember(context) { ChatMediaService.getImageLoader(context) }
            val request = remember(url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .addHeader("User-Agent", "MedFamilyApp/1.1 (Android)")
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                imageLoader = loader,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier,
                onError = { _ -> onImageError?.invoke() },
                loading = {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    if (!hideOnError) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.common_unavailable), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    isOwn: Boolean,
    isHighlighted: Boolean,
    family: Family,
    currentMember: FamilyMember?,
    chatConfig: FamilyChatConfig,
    currentUid: String,
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    onReply: (ChatMessage) -> Unit,
    onJumpToMessage: (String) -> Unit,
    onToggleReaction: (String, String) -> Unit,
    onOpenReactionsDetail: (ChatMessage) -> Unit = {},
    onOpenEmojiReactionPicker: (ChatMessage) -> Unit,
    onVotePoll: (String, String) -> Unit,
    onTogglePin: (ChatMessage) -> Unit,
    onConfigurePin: (ChatMessage) -> Unit = onTogglePin,
    onToggleStar: (ChatMessage) -> Unit = {},
    onEdit: (ChatMessage) -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit = {},
    onDeleteForEveryone: (ChatMessage) -> Unit,
    onOpenEditHistory: (ChatMessage) -> Unit,
    onOpenReaders: (ChatMessage) -> Unit,
    onInspectMember: (String) -> Unit,
    onOpenFullImage: (ChatMessage) -> Unit,
    onOpenFile: (ChatMessage) -> Unit = {},
    onDownloadMedia: (ChatMessage) -> Unit = {},
    mediaPrefs: com.feliz.medfamilia.data.model.ChatMediaPreferences = com.feliz.medfamilia.data.model.ChatMediaPreferences(),
    onToggleFavoriteMedia: (ChatMessage) -> Unit = {},
    onOpenAddToPackFromMessage: (ChatMessage) -> Unit = {},
    onForward: (ChatMessage) -> Unit = {},
    onOpenVideoPlayer: (OnlineVideoPreview, Long) -> Unit = { _, _ -> },
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (ChatMessage) -> Unit = {},
    onStartSelection: (ChatMessage) -> Unit = {},
    onCopyText: (ChatMessage) -> Unit = {}
) {
    if (ChatPolicies.isSystemEvent(message)) {
        if (!com.feliz.medfamilia.util.ChatSystemEventPolicy.shouldDisplaySystemEvent(message)) return
        var showSysMenu by remember { mutableStateOf(false) }
        val isAutoEvent = com.feliz.medfamilia.util.ChatSystemEventPolicy.isAutomatedSystemAction(message.systemAction)
        val containerColor = if (isAutoEvent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.56f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.68f)
        }
        val contentColor = if (isAutoEvent) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        }
        val borderColor = if (isAutoEvent) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        }
        val bubbleContext = LocalContext.current
        val activeConfig = LocalConfiguration.current
        val timeTxt = ChatPolicies.formatMessageTime(bubbleContext, message.createdAt)
        val systemText = remember(message, activeConfig) {
            com.feliz.medfamilia.util.ChatSystemEventPolicy.resolveLocalizedText(bubbleContext, message)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = containerColor,
                contentColor = contentColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .combinedClickable(
                        onClick = { showSysMenu = true },
                        onLongClick = { showSysMenu = true }
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isAutoEvent) Icons.Default.Schedule else Icons.Default.Info,
                        contentDescription = stringResource(if (isAutoEvent) R.string.chat_bub_sys_auto_cd else R.string.chat_bub_sys_group_cd),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(14.dp),
                        tint = if (isAutoEvent) MaterialTheme.colorScheme.primary else contentColor.copy(alpha = 0.85f)
                    )
                    FlowRow(
                        modifier = Modifier.weight(1f, fill = false),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = systemText,
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                            fontWeight = FontWeight.Medium,
                            color = contentColor
                        )
                        if (timeTxt.isNotBlank()) {
                            Text(
                                text = timeTxt,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            DropdownMenu(expanded = showSysMenu, onDismissRequest = { showSysMenu = false }) {
                if (ChatPolicies.canDeleteForMe(family, currentMember, currentUid)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_bub_delete_for_me)) },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                        onClick = { showSysMenu = false; onDeleteForMe(message) }
                    )
                }
            }
        }
        return
    }

    var showMenu by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val swipeScope = rememberCoroutineScope()
    val dragOffsetPx = remember(message.messageId) { Animatable(0f) }
    val replyThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
    val maxSwipePx = remember(density) { with(density) { 96.dp.toPx() } }
    var hapticFired by remember(message.messageId) { mutableStateOf(false) }
    val canSwipeReply = remember(family, currentMember, chatConfig, message, currentUid, selectionMode) {
        !selectionMode && ChatPolicies.canReplyToMessage(family, currentMember, chatConfig, message, currentUid)
    }

    val bubbleColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isHighlighted -> MaterialTheme.colorScheme.tertiaryContainer
        isOwn -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        else -> MaterialTheme.colorScheme.surface
    }
    val bubbleContentColor = when {
        isSelected || isOwn -> MaterialTheme.colorScheme.onPrimaryContainer
        isHighlighted -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val senderProfile = memberProfiles[message.senderId]
    val dragProgress = (dragOffsetPx.value / replyThresholdPx).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                else Modifier
            )
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .then(
                if (canSwipeReply) {
                    Modifier.pointerInput(message.messageId, canSwipeReply) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val triggered = dragOffsetPx.value >= replyThresholdPx
                                hapticFired = false
                                swipeScope.launch {
                                    dragOffsetPx.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                                if (triggered) {
                                    onReply(message)
                                }
                            },
                            onDragCancel = {
                                hapticFired = false
                                swipeScope.launch {
                                    dragOffsetPx.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                val target = (dragOffsetPx.value + dragAmount).coerceIn(0f, maxSwipePx)
                                swipeScope.launch { dragOffsetPx.snapTo(target) }
                                if (!hapticFired && target >= replyThresholdPx) {
                                    hapticFired = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }
            ),
        horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (dragOffsetPx.value > 4f) {
                Surface(
                    shape = CircleShape,
                    color = if (dragProgress >= 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 4.dp)
                        .size(32.dp)
                        .scale(0.65f + 0.35f * dragProgress)
                        .alpha(dragProgress)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = stringResource(R.string.chat_bub_reply),
                            tint = if (dragProgress >= 1f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(dragOffsetPx.value.roundToInt(), 0) }
            ) {
                if (!isOwn) {
                    val resolvedSenderName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                        candidateName = message.senderName,
                        knownUid = message.senderId,
                        resolvedProfiles = memberProfiles.mapValues { it.value.nombre }
                    )
                    Box(modifier = Modifier.clickable { onInspectMember(message.senderId) }) {
                        UserAvatar(
                            user = senderProfile,
                            fallbackUid = message.senderId,
                            fallbackName = resolvedSenderName,
                            size = 32.dp
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }

                if (selectionMode) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = stringResource(if (isSelected) R.string.chat_bub_msg_selected_cd else R.string.chat_bub_select_msg_cd),
                        tint = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(22.dp)
                            .clickable { onToggleSelect(message) }
                    )
                }
                Box {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isOwn) 16.dp else 4.dp,
                            bottomEnd = if (isOwn) 4.dp else 16.dp
                        ),
                        color = bubbleColor,
                        contentColor = bubbleContentColor,
                        border = when {
                            isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
                            message.pinned -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                            message.starred -> BorderStroke(1.2.dp, MedTheme.colors.warning)
                            else -> null
                        },
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .widthIn(min = 110.dp, max = 310.dp)
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) onToggleSelect(message) else showMenu = true
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (selectionMode) onToggleSelect(message) else onStartSelection(message)
                                }
                            )
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Author header for incoming messages or pinned/starred/forwarded indicator
                            if (!isOwn || message.pinned || message.starred || (message.forwarded && !message.deletedForAll)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!isOwn) {
                                        val resolvedHeaderName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                            candidateName = message.senderName,
                                            knownUid = message.senderId,
                                            resolvedProfiles = memberProfiles.mapValues { it.value.nombre }
                                        )
                                        Text(
                                            text = resolvedHeaderName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { onInspectMember(message.senderId) }
                                        )
                                        if (message.senderRole == "admin") {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    stringResource(R.string.chat_role_admin),
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    if (ChatPolicies.isActivelyPinned(message)) {
                                        val isTempPin = ChatPolicies.parsePinMode(message.pinMode) == ChatPinMode.TEMPORARY
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(
                                                Icons.Default.PushPin,
                                                contentDescription = stringResource(R.string.chat_bub_pinned_cd),
                                                modifier = Modifier.size(13.dp),
                                                tint = if (isTempPin) MedTheme.colors.warning else MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                stringResource(if (isTempPin) R.string.chat_bub_pinned_temp else R.string.chat_bub_pinned),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isTempPin) MedTheme.colors.warning else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    if (message.starred && !message.deletedForAll) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Icon(
                                                Icons.Default.Star,
                                                contentDescription = stringResource(R.string.chat_bub_starred),
                                                modifier = Modifier.size(13.dp),
                                                tint = MedTheme.colors.warning
                                            )
                                            Text(
                                                stringResource(R.string.chat_bub_starred),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MedTheme.colors.warning
                                            )
                                        }
                                    }
                                    if (message.forwarded && !message.deletedForAll) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.Forward,
                                                contentDescription = stringResource(R.string.chat_bub_forwarded_cd),
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                stringResource(R.string.chat_bub_forwarded),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                        if (message.deletedForAll) {
                            val removedByAdmin = message.deletedByRole.equals("ADMIN", ignoreCase = true) ||
                                (message.deletedByUid.isNotBlank() && message.senderId.isNotBlank() && message.deletedByUid != message.senderId)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = stringResource(if (removedByAdmin) R.string.chat_bub_removed_admin else R.string.chat_bub_deleted_msg),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            // Reply quote block
                            if (message.replyToMessageId.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJumpToMessage(message.replyToMessageId) }
                                ) {
                                    Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                        val replyAuthor = if (com.feliz.medfamilia.util.UserDisplayNameResolver.isValidDisplayName(message.replyToSenderName)) {
                                            message.replyToSenderName.trim()
                                        } else stringResource(R.string.chat_bub_reply_fallback)
                                        Text(
                                            replyAuthor,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            ChatPolicies.localizeReplyPreview(LocalContext.current, message.replyToType, message.replyToPreview),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            when (message.type) {
                                ChatMessageType.GIF.name -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenFullImage(message) }
                                    ) {
                                        ChatMediaPreview(
                                            url = message.mediaUrl,
                                            contentDescription = message.mediaTitle.ifBlank { "GIF" },
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color.Black.copy(alpha = 0.6f),
                                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                        ) {
                                            Text("GIF", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (message.text.isNotBlank()) {
                                        ClickableLinkMessageText(
                                            text = message.text,
                                            onOpenUrl = { clickedUrl -> onOpenFile(message.copy(mediaUrl = clickedUrl)) }
                                        )
                                    }
                                }

                                ChatMessageType.STICKER.name -> {
                                    ChatMediaPreview(
                                        url = message.mediaUrl,
                                        contentDescription = message.mediaTitle.ifBlank { "Sticker" },
                                        modifier = Modifier.size(135.dp).align(Alignment.CenterHorizontally),
                                        contentScale = ContentScale.Fit
                                    )
                                }

                                ChatMessageType.IMAGE.name -> {
                                    ChatMediaPreview(
                                        url = message.mediaUrl,
                                        contentDescription = message.mediaTitle.ifBlank { stringResource(R.string.chat_bub_img_fallback) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(190.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenFullImage(message) },
                                        contentScale = ContentScale.Crop
                                    )
                                    if (message.text.isNotBlank()) {
                                        ClickableLinkMessageText(
                                            text = message.text,
                                            onOpenUrl = { clickedUrl -> onOpenFile(message.copy(mediaUrl = clickedUrl)) }
                                        )
                                    }
                                }

                                ChatMessageType.VIDEO.name -> {
                                    val videoPreview = rememberResolvedOnlineVideoPreview(
                                        message = message,
                                        explicitUrl = message.mediaUrl
                                    )
                                    if (videoPreview != null) {
                                        OnlineVideoCard(
                                            sessionId = "inline_${message.messageId}",
                                            preview = videoPreview,
                                            onOpenExpandedPlayer = { startPosMs ->
                                                onOpenVideoPlayer(videoPreview, startPosMs)
                                            },
                                            onOpenExternal = {
                                                onOpenFile(message.copy(mediaUrl = videoPreview.canonicalUrl.ifBlank { videoPreview.originalUrl }))
                                            }
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenFile(message) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primary
                                                ) {
                                                    Icon(
                                                        Icons.Default.PlayCircle,
                                                        contentDescription = stringResource(R.string.chat_bub_video_cd),
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.padding(8.dp).size(24.dp)
                                                    )
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = message.mediaTitle.ifBlank { stringResource(R.string.chat_bub_video_attached) },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.chat_bub_tap_open_video),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (message.text.isNotBlank()) {
                                        ClickableLinkMessageText(
                                            text = message.text,
                                            onOpenUrl = { clickedUrl -> onOpenFile(message.copy(mediaUrl = clickedUrl)) }
                                        )
                                    }
                                }

                                ChatMessageType.AUDIO.name -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenFile(message) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.tertiary
                                            ) {
                                                Icon(
                                                    Icons.Default.Audiotrack,
                                                    contentDescription = stringResource(R.string.chat_bub_audio_cd),
                                                    tint = MaterialTheme.colorScheme.onTertiary,
                                                    modifier = Modifier.padding(8.dp).size(20.dp)
                                                )
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = message.mediaTitle.ifBlank { stringResource(R.string.chat_bub_audio_note) },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = stringResource(R.string.chat_bub_tap_listen_audio),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
                                            }
                                        }
                                    }
                                    if (message.text.isNotBlank()) {
                                        ClickableLinkMessageText(
                                            text = message.text,
                                            onOpenUrl = { clickedUrl -> onOpenFile(message.copy(mediaUrl = clickedUrl)) }
                                        )
                                    }
                                }

                                ChatMessageType.FILE.name -> {
                                    val fileVideoPreview = rememberResolvedOnlineVideoPreview(
                                        message = message,
                                        explicitUrl = message.mediaUrl
                                    )
                                    if (fileVideoPreview != null) {
                                        OnlineVideoCard(
                                            sessionId = "inline_${message.messageId}",
                                            preview = fileVideoPreview,
                                            onOpenExpandedPlayer = { startPosMs ->
                                                onOpenVideoPlayer(fileVideoPreview, startPosMs)
                                            },
                                            onOpenExternal = {
                                                onOpenFile(message.copy(mediaUrl = fileVideoPreview.canonicalUrl.ifBlank { fileVideoPreview.originalUrl }))
                                            }
                                        )
                                    } else {
                                    val docPreview = rememberResolvedOnlineLinkPreview(
                                        message = message,
                                        baseUrlOverride = message.mediaUrl
                                    )
                                    if (docPreview != null) {
                                        OnlineDocumentPreviewCard(
                                            preview = docPreview,
                                            onOpen = { onOpenFile(message.copy(mediaUrl = docPreview.url)) }
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenFile(message) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Icon(
                                                        Icons.Default.Description,
                                                        contentDescription = stringResource(R.string.chat_bub_file_attached_cd),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(8.dp).size(22.dp)
                                                    )
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = message.mediaTitle.ifBlank { stringResource(R.string.chat_bub_doc_attached) },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.chat_bub_tap_open_doc),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    }
                                    if (message.text.isNotBlank()) {
                                        Text(message.text, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }

                                ChatMessageType.POLL.name -> {
                                    message.poll?.let { poll ->
                                        PollBubbleContent(
                                            poll = poll,
                                            message = message,
                                            canVote = ChatPolicies.canVotePoll(family, currentMember, chatConfig, poll, message, currentUid),
                                            currentUid = currentUid,
                                            onVote = { optId -> onVotePoll(message.messageId, optId) }
                                        )
                                    }
                                }

                                else -> {
                                    ClickableLinkMessageText(
                                        text = message.text,
                                        onOpenUrl = { clickedUrl -> onOpenFile(message.copy(mediaUrl = clickedUrl)) }
                                    )
                                    val textVideoPreview = rememberResolvedOnlineVideoPreview(message = message)
                                    if (textVideoPreview != null) {
                                        OnlineVideoCard(
                                            sessionId = "inline_${message.messageId}",
                                            preview = textVideoPreview,
                                            onOpenExpandedPlayer = { startPosMs ->
                                                onOpenVideoPlayer(textVideoPreview, startPosMs)
                                            },
                                            onOpenExternal = {
                                                onOpenFile(message.copy(mediaUrl = textVideoPreview.canonicalUrl.ifBlank { textVideoPreview.originalUrl }))
                                            }
                                        )
                                    } else {
                                        val textWebPreview = rememberResolvedOnlineLinkPreview(message = message)
                                        if (textWebPreview != null) {
                                            OnlineDocumentPreviewCard(
                                                preview = textWebPreview,
                                                onOpen = { onOpenFile(message.copy(mediaUrl = textWebPreview.url)) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Mention pills for quick profile inspection
                            val targetUids = message.mentionedUserIds.filter { it in memberProfiles }
                            if (targetUids.isNotEmpty() || message.mentionAll) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (message.mentionAll) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                "@all",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    targetUids.take(3).forEach { mUid ->
                                        val handle = memberProfiles[mUid]?.username?.takeIf { it.isNotBlank() }
                                            ?: memberProfiles[mUid]?.nombre ?: stringResource(R.string.chat_member_fallback)
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            modifier = Modifier.clickable { onInspectMember(mUid) }
                                        ) {
                                            Text(
                                                "@$handle",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Timestamp + Edited + Temporary + Read Receipt
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (message.temporary && !message.deletedForAll) {
                                Icon(
                                    Icons.Default.Timer,
                                    contentDescription = stringResource(R.string.chat_bub_temp_cd),
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            if (message.edited && !message.deletedForAll) {
                                Text(
                                    text = stringResource(R.string.chat_bub_edited),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onOpenEditHistory(message) }
                                )
                            }
                            Text(
                                text = ChatPolicies.formatMessageTime(LocalContext.current, message.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isOwn && !message.deletedForAll) {
                                val receiptSummary = remember(message, members) {
                                    ChatPolicies.computeReceiptSummary(message, members)
                                }
                                val readStatus = receiptSummary.status
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.clickable(enabled = readStatus != MessageReadStatus.SENDING) {
                                        onOpenReaders(message)
                                    }
                                ) {
                                    if (receiptSummary.totalRecipients > 0 && readStatus != MessageReadStatus.SENDING) {
                                        Text(
                                            text = when {
                                                receiptSummary.readCount > 0 -> "${receiptSummary.readCount}/${receiptSummary.totalRecipients}"
                                                receiptSummary.deliveredCount > 0 -> "${receiptSummary.deliveredCount}/${receiptSummary.totalRecipients}"
                                                else -> ""
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (readStatus == MessageReadStatus.READ) MedTheme.colors.chatReadTick else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = when (readStatus) {
                                            MessageReadStatus.SENDING -> Icons.Default.Schedule
                                            MessageReadStatus.SENT -> Icons.Default.Check
                                            MessageReadStatus.DELIVERED, MessageReadStatus.READ -> Icons.Default.DoneAll
                                        },
                                        contentDescription = when (readStatus) {
                                            MessageReadStatus.SENDING -> stringResource(R.string.chat_bub_sending)
                                            MessageReadStatus.SENT -> stringResource(R.string.chat_bub_sent)
                                            MessageReadStatus.DELIVERED -> stringResource(R.string.chat_bub_delivered_fmt, receiptSummary.deliveredCount)
                                            MessageReadStatus.READ -> stringResource(R.string.chat_bub_read_fmt, receiptSummary.readCount)
                                        },
                                        modifier = Modifier.size(15.dp),
                                        tint = if (readStatus == MessageReadStatus.READ) MedTheme.colors.chatReadTick else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .combinedClickable(
                                onClick = { onToggleSelect(message) },
                                onLongClick = { onToggleSelect(message) }
                            )
                    )
                }

                // Message Context DropdownMenu
                val menuNow = remember(showMenu) { System.currentTimeMillis() }
                val isOrganizableMedia = !message.deletedForAll &&
                    message.mediaUrl.isNotBlank() &&
                    message.type in setOf(
                        ChatMessageType.IMAGE.name,
                        ChatMessageType.GIF.name,
                        ChatMessageType.STICKER.name,
                        ChatMessageType.VIDEO.name
                    )
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    if (!message.deletedForAll) {
                        DropdownMenuItem(
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChatEmojiCatalog.quickReactions.forEach { emoji ->
                                        Text(
                                            text = emoji,
                                            modifier = Modifier.clickable {
                                                showMenu = false
                                                onToggleReaction(message.messageId, emoji)
                                            }
                                        )
                                    }
                                }
                            },
                            onClick = {
                                showMenu = false
                                onOpenEmojiReactionPicker(message)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_bub_more_emojis)) },
                            onClick = { showMenu = false; onOpenEmojiReactionPicker(message) }
                        )
                        if (ChatPolicies.canReplyToMessage(family, currentMember, chatConfig, message, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_reply)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                                onClick = { showMenu = false; onReply(message) }
                            )
                        }
                        if (message.text.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_copy_text)) },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = { showMenu = false; onCopyText(message) }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_bub_select)) },
                            leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null) },
                            onClick = { showMenu = false; onStartSelection(message) }
                        )
                        if (message.type != ChatMessageType.POLL.name) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_forward)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                                onClick = { showMenu = false; onForward(message) }
                            )
                        }
                        if (isOrganizableMedia) {
                            val isMediaFav = com.feliz.medfamilia.util.ChatMediaLibraryPolicy.isFavorite(mediaPrefs, message.mediaUrl)
                            DropdownMenuItem(
                                text = { Text(stringResource(if (isMediaFav) R.string.chat_pack_fav_remove else R.string.chat_pack_fav_add)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isMediaFav) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = null,
                                        tint = if (isMediaFav) MedTheme.colors.warning else LocalContentColor.current
                                    )
                                },
                                onClick = { showMenu = false; onToggleFavoriteMedia(message) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_pack_add_to_pack)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.FolderSpecial,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = { showMenu = false; onOpenAddToPackFromMessage(message) }
                            )
                        }
                        if (message.type in setOf(ChatMessageType.IMAGE.name, ChatMessageType.GIF.name) && message.mediaUrl.isNotBlank()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_download_img)) },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                onClick = { showMenu = false; onDownloadMedia(message) }
                            )
                        }
                        val activelyPinned = ChatPolicies.isActivelyPinned(message)
                        if (!activelyPinned && ChatPolicies.canPinMessage(family, currentMember, chatConfig, message, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_pin_msg)) },
                                onClick = { showMenu = false; onConfigurePin(message) }
                            )
                        }
                        if (activelyPinned && ChatPolicies.canPinMessage(family, currentMember, chatConfig, message, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_edit_pin_dur)) },
                                onClick = { showMenu = false; onConfigurePin(message) }
                            )
                        }
                        if (activelyPinned && ChatPolicies.canUnpinMessage(family, currentMember, chatConfig, message, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_unpin_msg)) },
                                onClick = { showMenu = false; onTogglePin(message) }
                            )
                        }
                        if (ChatPolicies.canManageStarredMessages(family, currentMember, chatConfig, message, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (message.starred) R.string.chat_bub_unstar_msg else R.string.chat_bub_star_msg)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = MedTheme.colors.warning
                                    )
                                },
                                onClick = { showMenu = false; onToggleStar(message) }
                            )
                        }
                        if (ChatPolicies.canEditMessage(message, currentUid, menuNow)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_edit_msg)) },
                                onClick = { showMenu = false; onEdit(message) }
                            )
                        }
                        if (message.edited && message.editHistory.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_view_edit_hist)) },
                                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                onClick = { showMenu = false; onOpenEditHistory(message) }
                            )
                        }
                        if (isOwn || ChatPolicies.isAdmin(family, currentMember, currentUid)) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.chat_bub_read_receipts)) },
                                onClick = { showMenu = false; onOpenReaders(message) }
                            )
                        }
                    }
                    if (ChatPolicies.canDeleteForMe(family, currentMember, currentUid)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_bub_delete_for_me)) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                            onClick = { showMenu = false; onDeleteForMe(message) }
                        )
                    }
                    if (ChatPolicies.canDeleteForEveryone(family, currentMember, message, currentUid, menuNow)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_bub_delete_all_upper), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) },
                            onClick = { showMenu = false; onDeleteForEveryone(message) }
                        )
                    }
                }
            }
        }
        } // End outer swipe Box

        // Reaction Pills Row
        val visibleReactionEntries = remember(message.reactions) {
            message.reactions.entries
                .map { (emoji, uids) -> emoji to uids.distinct() }
                .filter { it.second.isNotEmpty() }
                .sortedWith(compareByDescending<Pair<String, List<String>>> { it.second.size }.thenBy { it.first })
        }
        if (!message.deletedForAll && visibleReactionEntries.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(start = if (isOwn) 0.dp else 38.dp, top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleReactionEntries.forEach { (emoji, uids) ->
                    val reactedByMe = currentUid in uids
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (reactedByMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (reactedByMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        border = if (reactedByMe) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onOpenReactionsDetail(message) }
                    ) {
                        Text(
                            text = "$emoji ${uids.size}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PollBubbleContent(
    poll: ChatPoll,
    message: ChatMessage,
    canVote: Boolean,
    currentUid: String,
    onVote: (String) -> Unit
) {
    val totalVoters = remember(poll) {
        poll.options.flatMap { it.voterUids }.distinct().size
    }
    val isClosed = poll.closed || (poll.closesAt != null && System.currentTimeMillis() > poll.closesAt)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(poll.question, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            buildString {
                append(stringResource(if (poll.allowMultiple) R.string.chat_bub_poll_multi else R.string.chat_bub_poll_single))
                if (poll.anonymous) append(stringResource(R.string.chat_bub_poll_anon_suffix))
                if (isClosed) append(stringResource(R.string.chat_bub_poll_closed_suffix))
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        poll.options.forEach { opt ->
            val votes = opt.voterUids.size
            val pct = if (totalVoters > 0) ((votes * 100f) / totalVoters).toInt() else 0
            val votedThis = currentUid in opt.voterUids

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (votedThis) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = if (votedThis) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = canVote) { onVote(opt.optionId) }
            ) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            opt.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (votedThis) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("$pct%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            com.feliz.medfamilia.ui.components.CircularCounterBadge(
                                count = votes,
                                tone = if (votedThis) com.feliz.medfamilia.ui.components.CounterBadgeTone.PRIMARY else com.feliz.medfamilia.ui.components.CounterBadgeTone.NEUTRAL,
                                size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                showZero = true
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        Text(
            pluralStringResource(R.plurals.chat_bub_poll_voters, totalVoters, totalVoters),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun rememberResolvedOnlineVideoPreview(
    message: ChatMessage,
    explicitUrl: String = ""
): OnlineVideoPreview? {
    val basePreview = remember(
        message.messageId,
        message.text,
        explicitUrl,
        message.linkPreviewUrl,
        message.linkPreviewTitle,
        message.linkPreviewThumbnailUrl,
        message.linkPreviewEmbedUrl,
        message.mediaTitle,
        message.mediaThumbnailUrl
    ) {
        val candidateUrl = message.linkPreviewUrl.ifBlank { explicitUrl }
        val parsed = if (candidateUrl.isNotBlank()) {
            ChatVideoLinkParser.parseVideoUrl(candidateUrl)
        } else {
            ChatVideoLinkParser.detectFirstVideoInText(message.text)
        } ?: return@remember null

        val cachedMeta = ChatMediaService.getCachedOnlineVideoMetadata(
            parsed.canonicalUrl.ifBlank { parsed.originalUrl }
        )
        parsed.copy(
            title = message.linkPreviewTitle
                .ifBlank { message.mediaTitle }
                .ifBlank { cachedMeta?.title.orEmpty() }
                .ifBlank { parsed.title },
            thumbnailUrl = message.linkPreviewThumbnailUrl
                .ifBlank { message.mediaThumbnailUrl }
                .ifBlank { cachedMeta?.thumbnailUrl.orEmpty() }
                .ifBlank { parsed.thumbnailUrl },
            embedUrl = message.linkPreviewEmbedUrl.ifBlank { parsed.embedUrl },
            sourceMessageId = message.messageId
        )
    } ?: return null

    var enrichedPreview by remember(message.messageId, basePreview.canonicalUrl) {
        mutableStateOf(basePreview)
    }

    LaunchedEffect(message.messageId, basePreview.canonicalUrl) {
        val needsLookup = basePreview.thumbnailUrl.isBlank() ||
            basePreview.title.startsWith("Video de ") ||
            basePreview.title.startsWith("Video en ")
        if (needsLookup) {
            val refreshed = ChatMediaService.resolveOnlineVideoMetadata(basePreview)
            enrichedPreview = refreshed.copy(sourceMessageId = message.messageId)
        }
    }

    return enrichedPreview
}

@Composable
private fun OnlineVideoCard(
    sessionId: String,
    preview: OnlineVideoPreview,
    onOpenExpandedPlayer: (Long) -> Unit,
    onOpenExternal: () -> Unit
) {
    val mechanism = remember(preview) { ChatVideoLinkParser.resolvePlaybackMechanism(preview) }
    val canPlayInternally = mechanism != VideoPlaybackMechanism.EXTERNAL_ONLY
    val activeSessionId by ChatVideoPlaybackCoordinator.activeSessionId.collectAsState()
    var inlineRequested by remember(sessionId) { mutableStateOf(false) }
    val isInlinePlaying = canPlayInternally && inlineRequested && activeSessionId == sessionId
    var thumbnailFailed by remember(preview.thumbnailUrl) { mutableStateOf(false) }

    var nativeWebFsView by remember { mutableStateOf<View?>(null) }
    var nativeWebFsCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    LaunchedEffect(activeSessionId) {
        if (inlineRequested && activeSessionId != sessionId) {
            inlineRequested = false
        }
    }

    DisposableEffect(isInlinePlaying) {
        onDispose {
            nativeWebFsCallback?.onCustomViewHidden()
            nativeWebFsView = null
            if (isInlinePlaying) {
                ChatVideoPlaybackCoordinator.releaseSession(sessionId)
            }
        }
    }

    if (nativeWebFsView != null) {
        Dialog(
            onDismissRequest = {
                nativeWebFsCallback?.onCustomViewHidden()
                nativeWebFsView = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = {
                        FrameLayout(it).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            (nativeWebFsView?.parent as? ViewGroup)?.removeView(nativeWebFsView)
                            addView(nativeWebFsView)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = {
                        nativeWebFsCallback?.onCustomViewHidden()
                        nativeWebFsView = null
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = stringResource(R.string.chat_vid_exit_fullscreen_cd), tint = Color.White)
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isInlinePlaying) Modifier
                else Modifier.clickable {
                    if (canPlayInternally) {
                        ChatVideoPlaybackCoordinator.claimSession(sessionId)
                        inlineRequested = true
                    } else {
                        onOpenExternal()
                    }
                }
            )
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (isInlinePlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                ) {
                    when (mechanism) {
                        VideoPlaybackMechanism.NATIVE_EXOPLAYER -> {
                            NativeMedia3VideoPlayer(
                                videoUrl = preview.canonicalUrl.ifBlank { preview.originalUrl },
                                initialPositionMs = 0L,
                                isCompactInline = true,
                                isFullscreen = false,
                                onExpand = { resumePosMs ->
                                    inlineRequested = false
                                    ChatVideoPlaybackCoordinator.releaseSession(sessionId)
                                    onOpenExpandedPlayer(resumePosMs)
                                },
                                onCloseInline = {
                                    inlineRequested = false
                                    ChatVideoPlaybackCoordinator.releaseSession(sessionId)
                                },
                                onOpenExternal = onOpenExternal,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        VideoPlaybackMechanism.OFFICIAL_IFRAME_EMBED -> {
                            OfficialEmbedVideoPlayer(
                                preview = preview,
                                autoplay = true,
                                onEnterNativeFullscreen = { fsView, cb ->
                                    nativeWebFsView = fsView
                                    nativeWebFsCallback = cb
                                },
                                onExitNativeFullscreen = { nativeWebFsView = null },
                                onOpenExternal = onOpenExternal,
                                modifier = Modifier.fillMaxSize()
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        inlineRequested = false
                                        ChatVideoPlaybackCoordinator.releaseSession(sessionId)
                                        onOpenExpandedPlayer(0L)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Fullscreen, contentDescription = stringResource(R.string.chat_vid_expand_cd), tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        inlineRequested = false
                                        ChatVideoPlaybackCoordinator.releaseSession(sessionId)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.chat_vid_stop_cd), tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                        VideoPlaybackMechanism.EXTERNAL_ONLY -> Unit
                    }
                }
            } else {
                val hasThumb = preview.thumbnailUrl.startsWith("https://", ignoreCase = true) && !thumbnailFailed
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (hasThumb) 142.dp else 104.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (hasThumb) Color.Black else Color(0xFF0F172A)
                        )
                ) {
                    if (hasThumb) {
                        ChatMediaPreview(
                            url = preview.thumbnailUrl,
                            contentDescription = preview.title.ifBlank { preview.platform.displayName },
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            hideOnError = true,
                            onImageError = { thumbnailFailed = true }
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.Center).size(44.dp)
                    ) {
                        Icon(
                            if (canPlayInternally) Icons.Default.PlayCircle else MedIcons.OpenExternal,
                            contentDescription = stringResource(if (canPlayInternally) R.string.action_play else R.string.chat_vid_open_external),
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    ) {
                        val badgeLabel = buildString {
                            append(preview.platform.displayName)
                            if (preview.formatLabel.isNotBlank()) append(" · ${preview.formatLabel}")
                        }
                        Text(
                            badgeLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = preview.title.ifBlank { stringResource(R.string.chat_bub_video_on_fmt, preview.platform.displayName) },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preview.canonicalUrl.ifBlank { preview.originalUrl },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!canPlayInternally) {
                Text(
                    text = stringResource(R.string.chat_bub_video_restricted_fmt, preview.platform.displayName),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canPlayInternally) {
                    if (!isInlinePlaying) {
                        FilledTonalButton(
                            onClick = {
                                ChatVideoPlaybackCoordinator.claimSession(sessionId)
                                inlineRequested = true
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_play), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (isInlinePlaying) {
                                inlineRequested = false
                                ChatVideoPlaybackCoordinator.releaseSession(sessionId)
                            }
                            onOpenExpandedPlayer(0L)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chat_bub_expand_btn), style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onOpenExternal,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(MedIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_open), style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (canPlayInternally) {
                    IconButton(onClick = onOpenExternal, modifier = Modifier.size(48.dp)) {
                        Icon(
                            MedIcons.OpenExternal,
                            contentDescription = stringResource(R.string.chat_bub_open_browser_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private val BUBBLE_URL_REGEX = Regex("https?://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+")

@Composable
private fun ClickableLinkMessageText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    onOpenUrl: (String) -> Unit
) {
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            for (match in BUBBLE_URL_REGEX.findAll(text)) {
                val raw = match.value
                val clean = raw.trimEnd('.', ',', ';', ')', ']', '!')
                val start = match.range.first
                val cleanEnd = start + clean.length
                if (start > cursor) {
                    append(text.substring(cursor, start))
                }
                val isClickableSafeUrl = clean.isNotBlank() && (
                    ChatOnlineLinkParser.isSafeWebUrl(clean) ||
                        ChatVideoLinkParser.parseVideoUrl(clean) != null
                    )
                if (isClickableSafeUrl) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "url_$start",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            ),
                            linkInteractionListener = { onOpenUrl(clean) }
                        )
                    ) {
                        append(clean)
                    }
                    cursor = cleanEnd
                } else {
                    append(raw)
                    cursor = match.range.last + 1
                }
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier
    )
}

@Composable
private fun rememberResolvedOnlineLinkPreview(
    message: ChatMessage,
    baseUrlOverride: String = ""
): OnlineLinkPreview? {
    val candidateBase = remember(
        message.messageId,
        message.text,
        message.linkPreviewUrl,
        baseUrlOverride
    ) {
        val directUrl = baseUrlOverride
            .takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
            ?: message.linkPreviewUrl.takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
        directUrl?.let { ChatOnlineLinkParser.buildFallbackPreview(it) }
            ?: ChatOnlineLinkParser.detectFirstWebLink(message.text)
    } ?: return null

    val hasPersistedMetadata = remember(
        message.messageId,
        message.linkPreviewTitle,
        message.linkPreviewDescription,
        message.linkPreviewThumbnailUrl,
        message.mediaTitle,
        baseUrlOverride
    ) {
        message.linkPreviewTitle.isNotBlank() ||
            message.linkPreviewDescription.isNotBlank() ||
            message.linkPreviewThumbnailUrl.isNotBlank() ||
            (baseUrlOverride.isNotBlank() && message.mediaTitle.isNotBlank())
    }

    var cacheState by remember(message.messageId, candidateBase.url) {
        mutableStateOf(ChatMediaService.getCachedRichWebPreview(candidateBase.url))
    }

    LaunchedEffect(message.messageId, candidateBase.url, hasPersistedMetadata) {
        if (!hasPersistedMetadata && cacheState == null) {
            cacheState = ChatMediaService.fetchRichWebPreviewCached(candidateBase.url)
        }
    }

    if (hasPersistedMetadata) {
        val resolvedTitle = message.linkPreviewTitle
            .ifBlank { if (baseUrlOverride.isNotBlank()) message.mediaTitle else "" }
            .ifBlank { candidateBase.title }
            .ifBlank { candidateBase.host }
        val resolvedThumb = message.linkPreviewThumbnailUrl
            .takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
            ?: message.mediaThumbnailUrl.takeIf { ChatOnlineLinkParser.isSafeWebUrl(it) }
            ?: candidateBase.thumbnailUrl
        val resolvedDesc = message.linkPreviewDescription
            .ifBlank { candidateBase.description }
        return candidateBase.copy(
            title = resolvedTitle,
            badgeLabel = message.linkPreviewPlatform.ifBlank { candidateBase.badgeLabel },
            description = resolvedDesc,
            thumbnailUrl = resolvedThumb
        )
    }

    return when (val entry = cacheState) {
        is LinkPreviewCacheEntry.Available -> entry.preview
        is LinkPreviewCacheEntry.Unavailable -> if (candidateBase.isExplicitDocumentOrCloud) candidateBase else null
        null -> if (candidateBase.isExplicitDocumentOrCloud) candidateBase else null
    }
}

@Composable
private fun OnlineDocumentPreviewCard(
    preview: OnlineLinkPreview,
    onOpen: () -> Unit
) {
    var thumbnailFailed by remember(preview.thumbnailUrl) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (preview.thumbnailUrl.startsWith("https://", ignoreCase = true) && !thumbnailFailed) {
                ChatMediaPreview(
                    url = preview.thumbnailUrl,
                    contentDescription = preview.title.ifBlank { preview.host },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                    hideOnError = true,
                    onImageError = { thumbnailFailed = true }
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        if (preview.isExplicitDocumentOrCloud) Icons.Default.Description else MedIcons.OpenExternal,
                        contentDescription = preview.badgeLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp).size(22.dp)
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = preview.badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (preview.host.isNotBlank() && !preview.host.equals(preview.badgeLabel, ignoreCase = true)) {
                            Text(
                                text = preview.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = preview.title.ifBlank { preview.host.ifBlank { stringResource(R.string.chat_bub_online_link_fallback) } },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (
                        preview.description.isNotBlank() &&
                        !preview.description.equals(preview.title, ignoreCase = true) &&
                        !preview.description.equals(preview.host, ignoreCase = true)
                    ) {
                        Text(
                            text = preview.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.chat_bub_tap_open_link),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    MedIcons.OpenExternal,
                    contentDescription = stringResource(R.string.chat_bub_open_link_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
