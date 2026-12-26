package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.NotificationCategory
import com.feliz.medfamilia.util.NotificationCenterEngine
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.NotificationStatusFilter
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNavigate: (AppNotification) -> Unit = {}
) {
    val context = LocalContext.current
    val semantic = MedTheme.colors
    val sourceNotifications by NotificationHistory.notifications.collectAsState()
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var statusFilter by remember { mutableStateOf(NotificationStatusFilter.ALL) }
    var categoryFilter by remember { mutableStateOf(NotificationCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }

    var detailTarget by remember { mutableStateOf<AppNotification?>(null) }
    var pendingSingleDelete by remember { mutableStateOf<AppNotification?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    fun refreshFromFirestore() {
        scope.launch {
            isRefreshing = true
            try {
                val uid = withContext(Dispatchers.IO) { repository.getCurrentUserId() }
                if (!uid.isNullOrBlank()) {
                    val remote = withContext(Dispatchers.IO) { repository.getUserNotifications(uid) }
                    NotificationHistory.setFromFirestore(remote)
                }
            } finally {
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) { refreshFromFirestore() }

    val counters = remember(sourceNotifications) {
        NotificationCenterEngine.computeCounters(sourceNotifications)
    }

    val displayedNotifications = remember(sourceNotifications, statusFilter, categoryFilter, searchQuery) {
        NotificationCenterEngine.filterNotifications(
            notifications = sourceNotifications,
            statusFilter = statusFilter,
            categoryFilter = categoryFilter,
            query = searchQuery
        )
    }

    fun markRead(notif: AppNotification) {
        NotificationHistory.markAsRead(notif.id)
        scope.launch(Dispatchers.IO) { repository.markNotificationAsRead(notif.id) }
    }

    fun markUnread(notif: AppNotification) {
        NotificationHistory.markAsUnread(notif.id)
        scope.launch(Dispatchers.IO) { repository.markNotificationAsUnread(notif.id) }
    }

    detailTarget?.let { notif ->
        NotificationDetailDialog(
            notification = notif,
            onDismiss = { detailTarget = null },
            onToggleRead = {
                if (notif.leido) markUnread(notif) else markRead(notif)
                detailTarget = notif.copy(leido = !notif.leido)
            },
            onDeleteRequest = {
                detailTarget = null
                pendingSingleDelete = notif
            },
            onOpenRelated = {
                detailTarget = null
                if (!notif.leido) markRead(notif)
                onNavigate(notif)
            }
        )
    }

    pendingSingleDelete?.let { target ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.notif_delete_one_title),
            itemDescription = "${stringResource(notificationCategoryLabelRes(NotificationCenterEngine.resolveCategory(target)))} · ${target.fecha} ${target.hora}",
            message = target.mensaje,
            consequences = stringResource(R.string.notif_delete_one_consequences),
            confirmLabel = stringResource(R.string.action_delete_upper),
            cancelLabel = stringResource(R.string.action_cancel_upper),
            onConfirm = {
                SoundManager.playClick(context)
                NotificationHistory.remove(target.id)
                pendingSingleDelete = null
                scope.launch(Dispatchers.IO) {
                    repository.deleteNotification(target.id)
                }
                Toast.makeText(context, context.getString(R.string.notif_deleted_toast), Toast.LENGTH_SHORT).show()
            },
            onDismiss = {
                pendingSingleDelete = null
            }
        )
    }

    if (showClearAllDialog) {
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.notif_delete_all_title),
            itemDescription = stringResource(R.string.notif_delete_all_item, counters.total, counters.unread),
            message = stringResource(R.string.notif_delete_all_msg),
            consequences = stringResource(R.string.notif_delete_all_consequences),
            confirmLabel = stringResource(R.string.action_delete_all_upper),
            cancelLabel = stringResource(R.string.action_cancel_upper),
            onConfirm = {
                SoundManager.playClick(context)
                val idsToDelete = sourceNotifications.map { it.id }
                NotificationHistory.clearAll()
                showClearAllDialog = false
                scope.launch(Dispatchers.IO) {
                    idsToDelete.forEach { id -> repository.deleteNotification(id) }
                }
                Toast.makeText(context, context.getString(R.string.notif_deleted_all_toast), Toast.LENGTH_SHORT).show()
            },
            onDismiss = {
                showClearAllDialog = false
            }
        )
    }

    MedScaffold(
        title = stringResource(R.string.notif_center_title),
        subtitle = stringResource(R.string.notif_center_subtitle, counters.unread, counters.pending),
        helpTopic = HelpTopic.NOTIFICATIONS,
        onOpenDrawer = {
            SoundManager.playClick(context)
            onOpenDrawer()
        },
        actions = {
            MedIconButton(
                icon = MedIcons.Refresh,
                contentDescription = stringResource(R.string.notif_refresh_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = {
                    SoundManager.playClick(context)
                    refreshFromFirestore()
                }
            )
            if (counters.unread > 0) {
                MedIconButton(
                    icon = MedIcons.DoneAll,
                    contentDescription = stringResource(R.string.notif_mark_all_read_desc),
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        SoundManager.playClick(context)
                        val unreadIds = sourceNotifications.filter { !it.leido }.map { it.id }
                        NotificationHistory.markAllAsRead()
                        scope.launch(Dispatchers.IO) {
                            unreadIds.forEach { repository.markNotificationAsRead(it) }
                        }
                        Toast.makeText(context, context.getString(R.string.notif_mark_all_read_toast), Toast.LENGTH_SHORT).show()
                    }
                )
            }
            if (counters.total > 0) {
                MedIconButton(
                    icon = MedIcons.DeleteSweep,
                    contentDescription = stringResource(R.string.notif_delete_all_desc),
                    tint = semantic.danger,
                    onClick = {
                        SoundManager.playClick(context)
                        showClearAllDialog = true
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Visual Counters Summary con badges circulares
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NotificationCounterPill(
                    label = stringResource(R.string.notif_counter_total),
                    count = counters.total,
                    badgeTone = CounterBadgeTone.PRIMARY,
                    selected = statusFilter == NotificationStatusFilter.ALL,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { statusFilter = NotificationStatusFilter.ALL },
                    modifier = Modifier.weight(1f)
                )
                NotificationCounterPill(
                    label = stringResource(R.string.notif_counter_unread),
                    count = counters.unread,
                    badgeTone = CounterBadgeTone.ALERT,
                    selected = statusFilter == NotificationStatusFilter.UNREAD,
                    accent = semantic.danger,
                    onClick = { statusFilter = NotificationStatusFilter.UNREAD },
                    modifier = Modifier.weight(1f)
                )
                NotificationCounterPill(
                    label = stringResource(R.string.notif_counter_read),
                    count = counters.read,
                    badgeTone = CounterBadgeTone.CHAT,
                    selected = statusFilter == NotificationStatusFilter.READ,
                    accent = semantic.success,
                    onClick = { statusFilter = NotificationStatusFilter.READ },
                    modifier = Modifier.weight(1f)
                )
                NotificationCounterPill(
                    label = stringResource(R.string.notif_counter_pending),
                    count = counters.pending,
                    badgeTone = CounterBadgeTone.WARNING,
                    selected = statusFilter == NotificationStatusFilter.PENDING_ACTION,
                    accent = semantic.warning,
                    onClick = { statusFilter = NotificationStatusFilter.PENDING_ACTION },
                    modifier = Modifier.weight(1f)
                )
            }

            if (counters.total > 0) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.notif_search_placeholder)) },
                    leadingIcon = { Icon(MedIcons.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            MedIconButton(
                                icon = MedIcons.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                                onClick = { searchQuery = "" }
                            )
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )

                // Status filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NotificationStatusFilter.entries.forEach { sf ->
                        FilterChip(
                            selected = statusFilter == sf,
                            onClick = { statusFilter = sf },
                            label = { Text(stringResource(notificationStatusFilterLabelRes(sf)), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NotificationCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { categoryFilter = cat },
                            label = { Text(stringResource(notificationCategoryLabelRes(cat)), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            when {
                counters.total == 0 -> {
                    MedEmptyState(
                        icon = MedIcons.NotificationsNone,
                        title = stringResource(R.string.notif_empty_title),
                        subtitle = stringResource(R.string.notif_empty_subtitle),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                displayedNotifications.isEmpty() -> {
                    MedEmptyState(
                        icon = MedIcons.FilterOff,
                        title = stringResource(R.string.notif_no_matches_title),
                        subtitle = stringResource(R.string.notif_no_matches_subtitle),
                        actionLabel = stringResource(R.string.action_reset_filters),
                        actionIcon = MedIcons.FilterOff,
                        onAction = {
                            statusFilter = NotificationStatusFilter.ALL
                            categoryFilter = NotificationCategory.ALL
                            searchQuery = ""
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(
                            items = displayedNotifications,
                            key = { it.id.ifBlank { "${it.createdAt}_${it.mensaje.hashCode()}" } }
                        ) { notif ->
                            SwipeNotificationCard(
                                notification = notif,
                                hasPendingDeleteConfirmation = pendingSingleDelete?.id == notif.id,
                                onSwipeDeleteRequest = { pendingSingleDelete = notif },
                                onOpenDetails = { detailTarget = notif },
                                onToggleRead = {
                                    SoundManager.playClick(context)
                                    if (notif.leido) markUnread(notif) else markRead(notif)
                                },
                                onDeleteClick = {
                                    SoundManager.playClick(context)
                                    pendingSingleDelete = notif
                                },
                                onNavigate = {
                                    SoundManager.playClick(context)
                                    if (!notif.leido) markRead(notif)
                                    onNavigate(notif)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCounterPill(
    label: String,
    count: Int,
    badgeTone: CounterBadgeTone,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MedTheme.colors.cardBorder
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CircularCounterBadge(
                count = count,
                tone = badgeTone,
                size = CounterBadgeSize.STANDARD,
                showZero = true
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeNotificationCard(
    notification: AppNotification,
    hasPendingDeleteConfirmation: Boolean,
    onSwipeDeleteRequest: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggleRead: () -> Unit,
    onDeleteClick: () -> Unit,
    onNavigate: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onSwipeDeleteRequest()
            }
            false
        }
    )

    LaunchedEffect(hasPendingDeleteConfirmation) {
        if (!hasPendingDeleteConfirmation && dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.reset()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    MedIcons.DeleteFilled,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    ) {
        NotificationCard(
            notification = notification,
            onOpenDetails = onOpenDetails,
            onToggleRead = onToggleRead,
            onDeleteClick = onDeleteClick,
            onNavigate = onNavigate
        )
    }
}

@Composable
private fun NotificationCard(
    notification: AppNotification,
    onOpenDetails: () -> Unit,
    onToggleRead: () -> Unit,
    onDeleteClick: () -> Unit,
    onNavigate: () -> Unit
) {
    val category = NotificationCenterEngine.resolveCategory(notification)
    val isPending = NotificationCenterEngine.isPendingAttention(notification)
    val semantic = MedTheme.colors
    val categoryBadge = when (category) {
        NotificationCategory.MEDICATIONS -> MedBadgeTone.INFO to MedIcons.Medication
        NotificationCategory.TREATMENTS -> MedBadgeTone.INFO to MedIcons.Treatment
        NotificationCategory.APPOINTMENTS -> MedBadgeTone.WARNING to MedIcons.Appointment
        NotificationCategory.THERAPIES -> MedBadgeTone.FAMILY to MedIcons.Therapy
        NotificationCategory.FAMILY -> MedBadgeTone.SUCCESS to MedIcons.Family
        NotificationCategory.CHAT -> MedBadgeTone.INFO to MedIcons.Chat
        NotificationCategory.STOCK_SHOPPING -> MedBadgeTone.WARNING to MedIcons.ShoppingCart
        else -> MedBadgeTone.NEUTRAL to MedIcons.Notifications
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onOpenDetails() },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = if (!notification.leido) 1.2.dp else 1.dp,
            color = if (!notification.leido) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else semantic.cardBorder
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (notification.leido) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (notification.leido) MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.primary
                        )
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            MedStatusBadge(
                                label = stringResource(notificationCategoryLabelRes(category)),
                                icon = categoryBadge.second,
                                tone = categoryBadge.first
                            )
                            if (isPending) {
                                MedStatusBadge(
                                    label = stringResource(R.string.common_pending),
                                    icon = MedIcons.Schedule,
                                    tone = MedBadgeTone.WARNING
                                )
                            }
                        }
                        Text(
                            text = "${notification.fecha} · ${notification.hora}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = notification.mensaje,
                        fontSize = 14.sp,
                        fontWeight = if (notification.leido) FontWeight.Normal else FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = onToggleRead,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        ActionButtonLabel(
                            text = if (notification.leido) stringResource(R.string.notif_mark_unread) else stringResource(R.string.notif_mark_read),
                            icon = if (notification.leido) MedIcons.MarkUnread else MedIcons.MarkRead,
                            iconSize = 16.dp,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    TextButton(
                        onClick = onOpenDetails,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        ActionButtonLabel(
                            text = stringResource(R.string.notif_details),
                            icon = MedIcons.Visibility,
                            iconSize = 16.dp,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onNavigate,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        ActionButtonLabel(
                            text = stringResource(R.string.notif_open),
                            icon = MedIcons.OpenExternal,
                            iconSize = 14.dp,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    MedIconButton(
                        icon = MedIcons.Delete,
                        contentDescription = stringResource(R.string.notif_delete_one_desc),
                        tint = semantic.danger,
                        iconSize = 18.dp,
                        onClick = onDeleteClick
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationDetailDialog(
    notification: AppNotification,
    onDismiss: () -> Unit,
    onToggleRead: () -> Unit,
    onDeleteRequest: () -> Unit,
    onOpenRelated: () -> Unit
) {
    val category = NotificationCenterEngine.resolveCategory(notification)
    val semantic = MedTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(MedIcons.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.notif_detail_title), fontWeight = FontWeight.Bold)
                Text(
                    text = "${stringResource(notificationCategoryLabelRes(category))} · ${if (notification.leido) stringResource(R.string.notif_status_read_label) else stringResource(R.string.notif_status_unread_label)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.8.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = notification.mensaje,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    text = stringResource(R.string.notif_detail_datetime, notification.fecha, notification.hora),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MedOutlinedButton(
                        text = if (notification.leido) stringResource(R.string.notif_mark_unread) else stringResource(R.string.notif_status_read_label),
                        icon = if (notification.leido) MedIcons.MarkUnread else MedIcons.MarkRead,
                        onClick = onToggleRead,
                        modifier = Modifier.weight(1f)
                    )
                    MedOutlinedButton(
                        text = stringResource(R.string.action_delete),
                        icon = MedIcons.Delete,
                        contentColor = semantic.danger,
                        borderColor = semantic.danger.copy(alpha = 0.45f),
                        onClick = onDeleteRequest,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(R.string.notif_open_related),
                icon = MedIcons.OpenExternal,
                onClick = onOpenRelated
            )
        },
        dismissButton = {
            MedTextButton(
                text = stringResource(R.string.action_close),
                icon = MedIcons.Close,
                onClick = onDismiss
            )
        }
    )
}

private fun notificationCategoryLabelRes(cat: NotificationCategory): Int = when (cat) {
    NotificationCategory.ALL -> R.string.notif_cat_all
    NotificationCategory.MEDICATIONS -> R.string.notif_cat_meds
    NotificationCategory.TREATMENTS -> R.string.notif_cat_treatments
    NotificationCategory.APPOINTMENTS -> R.string.notif_cat_appointments
    NotificationCategory.THERAPIES -> R.string.notif_cat_therapies
    NotificationCategory.FAMILY -> R.string.notif_cat_family
    NotificationCategory.CHAT -> R.string.notif_cat_chat
    NotificationCategory.STOCK_SHOPPING -> R.string.notif_cat_stock
    NotificationCategory.SYSTEM -> R.string.notif_cat_system
}

private fun notificationStatusFilterLabelRes(sf: NotificationStatusFilter): Int = when (sf) {
    NotificationStatusFilter.ALL -> R.string.notif_filter_all
    NotificationStatusFilter.UNREAD -> R.string.notif_filter_unread
    NotificationStatusFilter.READ -> R.string.notif_filter_read
    NotificationStatusFilter.PENDING_ACTION -> R.string.notif_filter_pending
}
