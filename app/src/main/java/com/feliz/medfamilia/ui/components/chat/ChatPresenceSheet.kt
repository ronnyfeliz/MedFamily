package com.feliz.medfamilia.ui.components.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.FamilyPresenceSummary
import com.feliz.medfamilia.data.model.PresenceStatus
import com.feliz.medfamilia.data.model.PresenceVisibilityMode
import com.feliz.medfamilia.data.model.ResolvedMemberPresence
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.UserAvatar
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.PresenceEvaluator

@Composable
fun AnimatedOnlineDot(
    isActive: Boolean,
    color: Color = Color.Unspecified,
    size: Dp = 9.dp
) {
    val dotColor = if (color == Color.Unspecified) MedTheme.colors.success else color
    val transition = rememberInfiniteTransition(label = "online_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (isActive) 1.55f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = if (isActive) 0.55f else 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier.size(size + 6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                        alpha = pulseAlpha
                    }
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (isActive) dotColor else MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
fun PresenceStatusIndicator(
    status: PresenceStatus,
    size: Dp = 10.dp
) {
    when (status) {
        PresenceStatus.ONLINE -> AnimatedOnlineDot(isActive = true, color = MedTheme.colors.success, size = size)
        PresenceStatus.AWAY -> Icon(
            imageVector = Icons.Default.NightsStay,
            contentDescription = PresenceEvaluator.localizedStatusLabel(LocalContext.current, PresenceStatus.AWAY),
            tint = MedTheme.colors.warning,
            modifier = Modifier.size(size + 4.dp)
        )
        PresenceStatus.RECENTLY_ACTIVE -> Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MedTheme.colors.warning)
        )
        PresenceStatus.OFFLINE -> Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
fun FamilyHeaderPresencePill(
    onlineCount: Int,
    totalCount: Int,
    onClick: () -> Unit
) {
    if (totalCount <= 0) return
    val hasOnline = onlineCount > 0
    val green = MedTheme.colors.success
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (hasOnline) MedTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasOnline) green.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AnimatedOnlineDot(isActive = hasOnline, color = green, size = 7.dp)
            Text(
                text = PresenceEvaluator.formatOnlineCountLabel(LocalContext.current, onlineCount),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (hasOnline) MedTheme.colors.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FamilyDirectoryPresenceBadge(
    onlineCount: Int
) {
    val hasOnline = onlineCount > 0
    val textColor = if (hasOnline) MedTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AnimatedOnlineDot(isActive = hasOnline, color = MedTheme.colors.success, size = 7.dp)
        Text(
            text = PresenceEvaluator.formatOnlineCountLabel(LocalContext.current, onlineCount),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (hasOnline) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
fun ConnectedMembersDialog(
    familyName: String,
    summary: FamilyPresenceSummary,
    onInspectMember: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = familyName.ifBlank { stringResource(R.string.chat_pres_members_fallback) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AnimatedOnlineDot(isActive = summary.onlineCount > 0, size = 8.dp)
                            Text(
                                text = PresenceEvaluator.formatOnlineOfTotalLabel(LocalContext.current, summary.onlineCount, summary.totalMembersCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SectionTitleBar(
                            title = stringResource(R.string.chat_pres_online_section),
                            count = summary.connectedMembers.size,
                            badgeTone = CounterBadgeTone.CHAT,
                            accentColor = MedTheme.colors.success
                        )
                    }
                    if (summary.connectedMembers.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.chat_pres_none_online),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    } else {
                        items(summary.connectedMembers, key = { "on_${it.uid}" }) { member ->
                            PresenceMemberRow(
                                member = member,
                                onClick = { onInspectMember(member.uid) }
                            )
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(4.dp))
                        SectionTitleBar(
                            title = stringResource(R.string.chat_pres_offline_section),
                            count = summary.disconnectedMembers.size,
                            badgeTone = CounterBadgeTone.NEUTRAL,
                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (summary.disconnectedMembers.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.chat_pres_all_online),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    } else {
                        items(summary.disconnectedMembers, key = { "off_${it.uid}" }) { member ->
                            PresenceMemberRow(
                                member = member,
                                onClick = { onInspectMember(member.uid) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitleBar(
    title: String,
    count: Int,
    badgeTone: CounterBadgeTone,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Default.Group, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
        CircularCounterBadge(
            count = count,
            tone = badgeTone,
            size = CounterBadgeSize.COMPACT,
            showZero = true
        )
    }
}

@Composable
private fun PresenceMemberRow(
    member: ResolvedMemberPresence,
    onClick: () -> Unit
) {
    val statusColor = when (member.status) {
        PresenceStatus.ONLINE -> MedTheme.colors.success
        PresenceStatus.AWAY -> MedTheme.colors.warning
        PresenceStatus.RECENTLY_ACTIVE -> MedTheme.colors.warning
        PresenceStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                UserAvatar(
                    user = member.userForAvatar ?: User(
                        userId = member.uid,
                        nombre = member.displayName,
                        username = member.username
                    ),
                    fallbackUid = member.uid,
                    fallbackName = member.displayName,
                    size = 42.dp
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(2.dp)
                ) {
                    PresenceStatusIndicator(status = member.status, size = 9.dp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (member.username.isNotBlank()) {
                        Text(
                            text = "@${member.username}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PresenceStatusIndicator(status = member.status, size = 8.dp)
                    Text(
                        text = PresenceEvaluator.localizedStatusLabel(LocalContext.current, member.status),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }
                if (!member.isHiddenByPrivacy && member.lastSeenAtMillis > 0L) {
                    val lastSeenText = PresenceEvaluator.formatLastSeen(LocalContext.current, member.lastSeenAtMillis)
                    if (lastSeenText.isNotBlank()) {
                        Text(
                            text = lastSeenText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (!member.isHiddenByPrivacy && member.lastSeenDisplay.isNotBlank()) {
                    Text(
                        text = member.lastSeenDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PresencePrivacyConfigSection(
    selectedVisibility: PresenceVisibilityMode,
    awayMinutes: Int,
    onSelectVisibility: (PresenceVisibilityMode) -> Unit,
    onSelectAwayMinutes: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Default.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.chat_pres_privacy_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = stringResource(R.string.chat_pres_privacy_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PresenceVisibilityMode.entries.forEach { mode ->
            val selected = selectedVisibility == mode
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectVisibility(mode) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { onSelectVisibility(mode) })
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        val modeLabel = stringResource(
                            when (mode) {
                                PresenceVisibilityMode.ALL_FAMILIES -> R.string.pres_vis_all_label
                                PresenceVisibilityMode.CHAT_ONLY -> R.string.pres_vis_chat_label
                                PresenceVisibilityMode.HIDDEN -> R.string.pres_vis_hidden_label
                            }
                        )
                        val modeDesc = stringResource(
                            when (mode) {
                                PresenceVisibilityMode.ALL_FAMILIES -> R.string.pres_vis_all_desc
                                PresenceVisibilityMode.CHAT_ONLY -> R.string.pres_vis_chat_desc
                                PresenceVisibilityMode.HIDDEN -> R.string.pres_vis_hidden_desc
                            }
                        )
                        Text(modeLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(modeDesc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (selectedVisibility != PresenceVisibilityMode.HIDDEN) {
            Text(
                text = stringResource(R.string.chat_pres_away_timeout_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(2, 5, 10, 15, 30).forEach { mins ->
                    FilterChip(
                        selected = awayMinutes == mins,
                        onClick = { onSelectAwayMinutes(mins) },
                        label = { Text(stringResource(R.string.chat_pres_mins_fmt, mins), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    }
}
