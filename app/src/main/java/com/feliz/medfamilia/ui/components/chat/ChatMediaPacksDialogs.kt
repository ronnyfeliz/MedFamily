package com.feliz.medfamilia.ui.components.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatMediaItem
import com.feliz.medfamilia.data.model.ChatMediaPack
import com.feliz.medfamilia.data.model.ChatMediaPreferences
import com.feliz.medfamilia.data.model.ChatMessageType
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ChatMediaLibraryPolicy
import com.feliz.medfamilia.util.ChatVideoLinkParser
import com.feliz.medfamilia.util.MediaPickerCategory

private fun categoryIcon(category: MediaPickerCategory): ImageVector = when (category) {
    MediaPickerCategory.STICKERS -> Icons.Default.SentimentSatisfiedAlt
    MediaPickerCategory.GIFS -> Icons.Default.Gif
    MediaPickerCategory.IMAGES -> Icons.Default.Image
    MediaPickerCategory.VIDEOS -> Icons.Default.VideoLibrary
    MediaPickerCategory.HTTP -> Icons.Default.FolderSpecial
}

/**
 * Menú contextual común para Stickers, GIFs, Imágenes, Videos y recursos HTTP.
 * Garantiza que pulsar un recurso muestre sus acciones explícitas antes de enviarlo.
 */
@Composable
fun MediaItemActionDialog(
    item: ChatMediaItem,
    mediaPrefs: ChatMediaPreferences,
    activePack: ChatMediaPack? = null,
    onSend: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAddToPack: () -> Unit,
    onRemoveFromActivePack: (() -> Unit)? = null,
    onPlayVideo: (() -> Unit)? = null,
    onJumpToMessage: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val category = remember(item.kind) { ChatMediaLibraryPolicy.categoryFor(item) }
    val supportsPacks = ChatMediaLibraryPolicy.supportsPacks(category)
    val isFavorite = ChatMediaLibraryPolicy.isFavorite(mediaPrefs, item.url)
    val containingPacksCount = remember(mediaPrefs.packs, category, item.url) {
        if (supportsPacks) ChatMediaLibraryPolicy.packsContainingItem(mediaPrefs, category, item.url).size else 0
    }
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.85f).dp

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
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 390.dp)
                .heightIn(max = maxDialogHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = item.title.ifBlank { stringResource(category.labelRes()) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // Vista previa compacta con manejo seguro de enlaces no disponibles
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (item.kind == ChatMessageType.VIDEO && item.thumbnailUrl.isBlank()) {
                                Color(0xFF0F172A)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                        )
                        .let { mod ->
                            if (onPlayVideo != null && item.kind == ChatMessageType.VIDEO) {
                                mod.clickable { onPlayVideo() }
                            } else {
                                mod
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val hasVisual = item.thumbnailUrl.isNotBlank() ||
                        item.kind == ChatMessageType.IMAGE ||
                        item.kind == ChatMessageType.GIF ||
                        item.kind == ChatMessageType.STICKER
                    if (hasVisual) {
                        ChatMediaPreview(
                            url = item.thumbnailUrl.ifBlank { item.url },
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = if (item.kind == ChatMessageType.STICKER) ContentScale.Fit else ContentScale.Crop
                        )
                    } else if (item.kind != ChatMessageType.VIDEO) {
                        Icon(
                            imageVector = categoryIcon(category),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    if (item.kind == ChatMessageType.VIDEO && onPlayVideo != null) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = stringResource(R.string.chat_pack_play_video_cd),
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    if (item.source.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "${stringResource(category.labelRes())} · ${item.source}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MedTheme.colors.subtleDivider)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MediaActionRow(
                        label = stringResource(if (item.kind == ChatMessageType.STICKER) R.string.chat_pack_send else R.string.chat_pack_preview_send),
                        icon = Icons.AutoMirrored.Filled.Send,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = onSend
                    )

                    if (item.kind == ChatMessageType.VIDEO && onPlayVideo != null) {
                        val parsed = remember(item.url) { ChatVideoLinkParser.parseVideoUrl(item.url) }
                        val supportsInternal = parsed != null && ChatVideoLinkParser.canPlayInternally(parsed)
                        MediaActionRow(
                            label = stringResource(if (supportsInternal) R.string.chat_pack_play_video_cd else R.string.chat_pack_open_video),
                            icon = Icons.Default.PlayCircle,
                            onClick = onPlayVideo
                        )
                    }

                    MediaActionRow(
                        label = stringResource(if (isFavorite) R.string.chat_pack_fav_remove else R.string.chat_pack_fav_add),
                        icon = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        iconTint = if (isFavorite) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onToggleFavorite
                    )

                    if (supportsPacks) {
                        MediaActionRow(
                            label = stringResource(R.string.chat_pack_add_to_pack),
                            icon = Icons.Default.FolderSpecial,
                            badgeCount = containingPacksCount,
                            onClick = onOpenAddToPack
                        )
                    }

                    if (activePack != null && onRemoveFromActivePack != null) {
                        MediaActionRow(
                            label = stringResource(R.string.chat_pack_remove_from_fmt, activePack.name),
                            icon = Icons.Default.RemoveCircleOutline,
                            containerColor = MedTheme.colors.dangerContainer.copy(alpha = 0.55f),
                            contentColor = MedTheme.colors.onDangerContainer,
                            iconTint = MedTheme.colors.danger,
                            onClick = onRemoveFromActivePack
                        )
                    }

                    if (item.sourceMessageId.isNotBlank() && onJumpToMessage != null) {
                        MediaActionRow(
                            label = stringResource(R.string.chat_pack_jump_chat),
                            icon = Icons.AutoMirrored.Filled.Chat,
                            onClick = onJumpToMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaActionRow(
    label: String,
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = contentColor,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                CircularCounterBadge(
                    count = badgeCount,
                    tone = CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    showZero = false
                )
            }
        }
    }
}

@Composable
fun PackNameInputDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    onConfirm: (name: String, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val fontScale = LocalDensity.current.fontScale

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
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 420.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= ChatMediaLibraryPolicy.MAX_PACK_NAME_LENGTH) {
                            name = it
                            errorText = null
                        }
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_pack_name_ph),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    maxLines = 1,
                    isError = errorText != null,
                    supportingText = {
                        Text(errorText ?: "${name.length}/${ChatMediaLibraryPolicy.MAX_PACK_NAME_LENGTH}")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { base ->
                            if (fontScale <= 1.2f) base.heightIn(min = 48.dp) else base
                        }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                    }
                    Button(
                        onClick = {
                            onConfirm(name) { err -> errorText = err }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        ActionButtonLabel(confirmLabel, Icons.Default.Check, iconSize = 16.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeletePackConfirmDialog(
    packName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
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
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MedTheme.colors.dangerContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MedTheme.colors.danger,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.chat_pack_delete_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = packName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.chat_pack_delete_msg),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                    }
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MedTheme.colors.danger,
                            contentColor = MedTheme.colors.onDanger
                        )
                    ) {
                        ActionButtonLabel(stringResource(R.string.action_delete), Icons.Default.DeleteOutline, iconSize = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPackDialog(
    item: ChatMediaItem,
    mediaPrefs: ChatMediaPreferences,
    onCreatePackWithItem: (category: MediaPickerCategory, name: String, item: ChatMediaItem, onResult: (Result<ChatMediaPack>) -> Unit) -> Unit,
    onSaveMemberships: (item: ChatMediaItem, selectedPackIds: Set<String>, onResult: (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val category = remember(item.kind) { ChatMediaLibraryPolicy.categoryFor(item) }
    val categoryPacks = remember(mediaPrefs.packs, category) {
        ChatMediaLibraryPolicy.packsForCategory(mediaPrefs, category)
    }
    var selectedPackIds by remember(item.url, category) {
        mutableStateOf(
            ChatMediaLibraryPolicy.packsContainingItem(mediaPrefs, category, item.url)
                .map { it.packId }
                .toSet()
        )
    }
    var showCreatePackDialog by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.80f).dp

    if (showCreatePackDialog) {
        PackNameInputDialog(
            title = stringResource(R.string.chat_pack_create_new),
            confirmLabel = stringResource(R.string.chat_pack_create_btn),
            onConfirm = { newName, onError ->
                onCreatePackWithItem(category, newName, item) { res ->
                    res.onSuccess { created ->
                        selectedPackIds = selectedPackIds + created.packId
                        showCreatePackDialog = false
                        errorMsg = null
                    }.onFailure { err ->
                        onError(err.message ?: context.getString(R.string.chat_pack_create_error))
                    }
                }
            },
            onDismiss = { showCreatePackDialog = false }
        )
    }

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
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 420.dp)
                .heightIn(max = maxDialogHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_pack_add_to_pack),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.chat_pack_sub_cat_fmt, stringResource(category.labelRes())),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    OutlinedButton(
                        onClick = { showCreatePackDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ActionButtonLabel(stringResource(R.string.chat_pack_create_new), Icons.Default.CreateNewFolder, iconSize = 18.dp)
                    }
                }

                HorizontalDivider(color = MedTheme.colors.subtleDivider)

                errorMsg?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MedTheme.colors.dangerContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MedTheme.colors.onDangerContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (categoryPacks.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderSpecial,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.chat_pack_empty_cat_fmt, stringResource(category.labelRes())),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.chat_pack_empty_cat_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(categoryPacks, key = { it.packId }) { pack ->
                            val isChecked = pack.packId in selectedPackIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedPackIds = if (isChecked) {
                                            selectedPackIds - pack.packId
                                        } else {
                                            selectedPackIds + pack.packId
                                        }
                                        errorMsg = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedPackIds = if (checked) {
                                                selectedPackIds + pack.packId
                                            } else {
                                                selectedPackIds - pack.packId
                                            }
                                            errorMsg = null
                                        }
                                    )
                                    MediaPackThumbnail(
                                        pack = pack,
                                        category = category,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pack.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(category.labelRes()),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    CircularCounterBadge(
                                        count = pack.items.size,
                                        tone = if (isChecked) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MedTheme.colors.subtleDivider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                    }
                    if (categoryPacks.isNotEmpty()) {
                        Button(
                            onClick = {
                                onSaveMemberships(item, selectedPackIds) { res ->
                                    res.onSuccess { onDismiss() }
                                        .onFailure { err ->
                                            errorMsg = err.message ?: context.getString(R.string.chat_pack_update_error)
                                        }
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Check, iconSize = 16.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaPackThumbnail(
    pack: ChatMediaPack,
    category: MediaPickerCategory,
    modifier: Modifier = Modifier
) {
    val previewUrls = remember(pack.items) {
        pack.items.take(4).map { it.thumbnailUrl.ifBlank { it.url } }
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        when {
            previewUrls.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            previewUrls.size == 1 -> {
                ChatMediaPreview(
                    url = previewUrls[0],
                    contentDescription = pack.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = if (category == MediaPickerCategory.STICKERS) ContentScale.Fit else ContentScale.Crop
                )
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ChatMediaPreview(
                            url = previewUrls[0],
                            contentDescription = null,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentScale = ContentScale.Crop
                        )
                        ChatMediaPreview(
                            url = previewUrls[1],
                            contentDescription = null,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (previewUrls.size > 2) {
                            ChatMediaPreview(
                                url = previewUrls[2],
                                contentDescription = null,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                        if (previewUrls.size > 3) {
                            ChatMediaPreview(
                                url = previewUrls[3],
                                contentDescription = null,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaPacksSectionView(
    category: MediaPickerCategory,
    packs: List<ChatMediaPack>,
    searchQuery: String,
    onCreatePackClick: () -> Unit,
    onOpenPack: (ChatMediaPack) -> Unit,
    onRenamePackClick: (ChatMediaPack) -> Unit,
    onDeletePackClick: (ChatMediaPack) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabelWithCounterBadge(
                label = stringResource(R.string.chat_pack_my_packs_fmt, stringResource(category.labelRes())),
                count = packs.size,
                tone = CounterBadgeTone.PRIMARY,
                size = CounterBadgeSize.COMPACT,
                showZero = true,
                textStyle = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                fillTextWeight = true,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onCreatePackClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 38.dp)
            ) {
                ActionButtonLabel(stringResource(R.string.chat_pack_new_btn), Icons.Default.CreateNewFolder, iconSize = 16.dp, spacing = 5.dp)
            }
        }

        if (packs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FolderSpecial,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (searchQuery.isBlank()) {
                        stringResource(R.string.chat_pack_none_custom_fmt, stringResource(category.labelRes()))
                    } else {
                        stringResource(R.string.chat_pack_none_search_fmt, stringResource(category.labelRes()), searchQuery.trim())
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.chat_pack_personal_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onCreatePackClick, shape = RoundedCornerShape(12.dp)) {
                        ActionButtonLabel(stringResource(R.string.chat_pack_create_new), Icons.Default.Add, iconSize = 18.dp)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 132.dp),
                modifier = Modifier.height(250.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(packs, key = { it.packId }) { pack ->
                    var showMenu by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenPack(pack) }
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                MediaPackThumbnail(
                                    pack = pack,
                                    category = category,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(86.dp)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { showMenu = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.chat_pack_options_cd),
                                        tint = Color.White,
                                        modifier = Modifier.padding(5.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                        text = { Text(stringResource(R.string.chat_pack_rename_menu)) },
                                        onClick = {
                                            showMenu = false
                                            onRenamePackClick(pack)
                                        }
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = null,
                                                tint = MedTheme.colors.danger
                                            )
                                        },
                                        text = {
                                            Text(
                                                stringResource(R.string.chat_pack_delete_menu),
                                                color = MedTheme.colors.danger,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            onDeletePackClick(pack)
                                        }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = pack.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                CircularCounterBadge(
                                    count = pack.items.size,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPackDetailView(
    pack: ChatMediaPack,
    category: MediaPickerCategory,
    mediaPrefs: ChatMediaPreferences,
    searchQuery: String,
    onBackToPacks: () -> Unit,
    onAddItemsClick: () -> Unit,
    onRenamePackClick: () -> Unit,
    onDeletePackClick: () -> Unit,
    onToggleFavorite: (ChatMediaItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onItemClick: (ChatMediaItem) -> Unit,
    onPlayVideo: (ChatMediaItem) -> Unit
) {
    val displayedItems = remember(pack.items, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) pack.items
        else pack.items.filter { ChatMediaLibraryPolicy.matchesLocalSearchQuery(it, q) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBackToPacks, modifier = Modifier.size(38.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.chat_pack_back_cd))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    CircularCounterBadge(
                        count = pack.items.size,
                        tone = CounterBadgeTone.PRIMARY,
                        size = CounterBadgeSize.COMPACT,
                        showZero = true
                    )
                }
                Text(
                    text = stringResource(category.labelRes()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilledTonalButton(
                onClick = onAddItemsClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                ActionButtonLabel(stringResource(R.string.chat_pack_add_short), Icons.Default.Add, iconSize = 16.dp, spacing = 4.dp)
            }
            OutlinedButton(
                onClick = onRenamePackClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                ActionButtonLabel(stringResource(R.string.chat_pack_rename_menu), Icons.Default.Edit, iconSize = 15.dp, spacing = 4.dp)
            }
            OutlinedButton(
                onClick = onDeletePackClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                ActionButtonLabel(
                    text = stringResource(R.string.action_delete),
                    icon = Icons.Default.DeleteOutline,
                    iconSize = 15.dp,
                    spacing = 4.dp,
                    color = MedTheme.colors.danger
                )
            }
        }

        if (displayedItems.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = categoryIcon(category),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (searchQuery.isBlank()) {
                        stringResource(R.string.chat_pack_empty_pack)
                    } else {
                        stringResource(R.string.chat_pack_empty_search_item_fmt, searchQuery.trim())
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onAddItemsClick, shape = RoundedCornerShape(10.dp)) {
                        ActionButtonLabel(stringResource(R.string.chat_pack_add_items), Icons.Default.Add, iconSize = 16.dp)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 90.dp),
                modifier = Modifier.height(230.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(displayedItems, key = { "${pack.packId}_${it.url}" }) { item ->
                    val isStarred = ChatMediaLibraryPolicy.isFavorite(mediaPrefs, item.url)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onItemClick(item) }
                    ) {
                        Column(
                            modifier = Modifier.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(82.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                val hasVisual = item.thumbnailUrl.isNotBlank() ||
                                    item.kind == ChatMessageType.IMAGE ||
                                    item.kind == ChatMessageType.GIF ||
                                    item.kind == ChatMessageType.STICKER
                                if (hasVisual) {
                                    ChatMediaPreview(
                                        url = item.thumbnailUrl.ifBlank { item.url },
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = if (item.kind == ChatMessageType.STICKER) ContentScale.Fit else ContentScale.Crop
                                    )
                                } else if (item.kind == ChatMessageType.VIDEO) {
                                    Box(Modifier.fillMaxSize().background(Color(0xFF0F172A)))
                                }
                                if (item.kind == ChatMessageType.VIDEO) {
                                    IconButton(
                                        onClick = { onPlayVideo(item) },
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(34.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                    ) {
                                        Icon(
                                            Icons.Default.PlayCircle,
                                            contentDescription = stringResource(R.string.chat_pack_play_video_cd),
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable { onRemoveItem(item.url) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_pack_remove_item_cd),
                                        tint = Color.White,
                                        modifier = Modifier.padding(4.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.52f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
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
                                text = item.title.ifBlank { item.kind.name },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddItemsToPackDialog(
    pack: ChatMediaPack,
    category: MediaPickerCategory,
    allCandidates: List<ChatMediaItem>,
    recentCandidates: List<ChatMediaItem>,
    favoriteCandidates: List<ChatMediaItem>,
    onAddItem: (ChatMediaItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var sourceTab by remember { mutableStateOf(0) } // 0 = Todos, 1 = Recientes, 2 = Favoritos
    val itemsToShow = remember(sourceTab, allCandidates, recentCandidates, favoriteCandidates, category) {
        val raw = when (sourceTab) {
            1 -> recentCandidates
            2 -> favoriteCandidates
            else -> allCandidates
        }
        raw.filter { ChatMediaLibraryPolicy.categoryFor(it) == category }.distinctBy { it.url }
    }
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp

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
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 460.dp)
                .heightIn(max = maxDialogHeight)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_pack_add_to_title_fmt, pack.name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.chat_pack_only_cat_fmt, stringResource(category.labelRes())),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple(0, stringResource(R.string.chat_pack_tab_all), allCandidates.size),
                        Triple(1, stringResource(R.string.chat_pack_tab_recent), recentCandidates.size),
                        Triple(2, stringResource(R.string.chat_pack_tab_favorites), favoriteCandidates.size)
                    ).forEach { (idx, baseLabel, cnt) ->
                        FilterChip(
                            selected = sourceTab == idx,
                            onClick = { sourceTab = idx },
                            label = {
                                LabelWithCounterBadge(
                                    label = baseLabel,
                                    count = cnt,
                                    tone = if (sourceTab == idx) CounterBadgeTone.PRIMARY else CounterBadgeTone.NEUTRAL,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = false,
                                    textStyle = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }

                if (itemsToShow.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(R.string.chat_pack_no_items_section_fmt, stringResource(category.labelRes())),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(itemsToShow, key = { "add_${sourceTab}_${it.url}" }) { item ->
                            val alreadyAdded = ChatMediaLibraryPolicy.isItemInPack(pack, item.url)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (alreadyAdded) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                },
                                border = if (alreadyAdded) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (alreadyAdded) onRemoveItem(item.url) else onAddItem(item)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(82.dp)
                                        .padding(4.dp)
                                ) {
                                    ChatMediaPreview(
                                        url = item.thumbnailUrl.ifBlank { item.url },
                                        contentDescription = item.title,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = if (category == MediaPickerCategory.STICKERS) ContentScale.Fit else ContentScale.Crop
                                    )
                                    if (alreadyAdded) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(22.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = stringResource(R.string.chat_pack_added_cd),
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                        ActionButtonLabel(stringResource(R.string.action_done), Icons.Default.Check, iconSize = 16.dp)
                    }
                }
            }
        }
    }
}
