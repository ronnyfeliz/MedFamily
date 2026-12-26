package com.feliz.medfamilia.ui.components.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatMessage
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.User
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ChatPolicies
import com.feliz.medfamilia.util.ChatScheduleEvaluator

@Composable
fun ChatComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    canSend: Boolean,
    isAdmin: Boolean,
    canCreatePoll: Boolean,
    canUseAllMention: Boolean,
    chatConfig: FamilyChatConfig,
    scheduleEvaluation: ChatScheduleEvaluation = ChatScheduleEvaluator.evaluate(chatConfig),
    replyTarget: ChatMessage?,
    onCancelReply: () -> Unit,
    editTarget: ChatMessage?,
    onCancelEdit: () -> Unit,
    individualTtlSeconds: Long,
    onClearTtl: () -> Unit,
    members: List<FamilyMember>,
    memberProfiles: Map<String, User>,
    currentUid: String,
    onOpenEmojiPicker: () -> Unit,
    onOpenMediaPicker: () -> Unit,
    onOpenTtlPicker: () -> Unit,
    onOpenPollCreator: () -> Unit,
    onOpenScheduler: () -> Unit,
    onSend: () -> Unit
) {
    Surface(
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (!canSend) {
                val isClosedBySchedule = !scheduleEvaluation.isOpen
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isClosedBySchedule) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isClosedBySchedule) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = when {
                                    isClosedBySchedule -> ChatScheduleEvaluator.closedNoticeText(LocalContext.current)
                                    chatConfig.chatPausedByAdmin -> stringResource(R.string.chat_comp_paused_notice)
                                    else -> stringResource(R.string.chat_comp_admins_only_notice)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = if (isClosedBySchedule) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            val nextOpenLabel = if (isClosedBySchedule) {
                                ChatScheduleEvaluator.localizedNextOpenDisplay(LocalContext.current, scheduleEvaluation)
                            } else ""
                            if (isClosedBySchedule && nextOpenLabel.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.chat_sched_next_open_fmt, nextOpenLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else if (isClosedBySchedule && isAdmin && scheduleEvaluation.closedWritePolicy != ChatClosedWritePolicy.ADMINS_ONLY) {
                                Text(
                                    text = stringResource(R.string.chat_comp_admin_extra_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            // Mention @ autocomplete suggestions
            val activeMentionQuery = ChatPolicies.extractActiveMentionQuery(text)
            if (activeMentionQuery != null && editTarget == null) {
                val q = activeMentionQuery.lowercase()
                val matchingMembers = members.filter { m ->
                    val prof = memberProfiles[m.uid]
                    val uname = prof?.username.orEmpty()
                    val name = prof?.nombre?.ifBlank { m.name }.orEmpty()
                    m.uid != currentUid && (q.isBlank() || uname.lowercase().contains(q) || name.lowercase().contains(q))
                }.take(5)

                val showAll = canUseAllMention && (q.isBlank() || "all".contains(q))
                if (matchingMembers.isNotEmpty() || showAll) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                        ) {
                            if (showAll) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val idx = text.lastIndexOf('@')
                                            onTextChange(text.substring(0, idx) + "@all ")
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "@all",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = stringResource(R.string.chat_comp_mention_all_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            matchingMembers.forEachIndexed { index, m ->
                                if (showAll || index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        color = MedTheme.colors.subtleDivider
                                    )
                                }
                                val prof = memberProfiles[m.uid]
                                val displayName = com.feliz.medfamilia.util.UserDisplayNameResolver.resolveDisplayName(
                                    candidateName = prof?.nombre?.ifBlank { m.name },
                                    knownUid = m.uid
                                )
                                val uname = com.feliz.medfamilia.util.UserDisplayNameResolver.mentionHandle(
                                    username = prof?.username,
                                    displayName = displayName,
                                    knownUid = m.uid
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val idx = text.lastIndexOf('@')
                                            onTextChange(text.substring(0, idx) + "@$uname ")
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "@$uname",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reply or Edit Banner
            if (replyTarget != null || editTarget != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (editTarget != null) stringResource(R.string.chat_comp_editing_banner)
                                else stringResource(R.string.chat_comp_replying_fmt, replyTarget?.senderName.orEmpty()),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when {
                                    editTarget != null -> editTarget.text
                                    replyTarget != null -> replyTarget.text.ifBlank {
                                        ChatPolicies.formatTypePreview(LocalContext.current, replyTarget.type, replyTarget.mediaTitle)
                                            .ifBlank { replyTarget.type }
                                    }
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { if (editTarget != null) onCancelEdit() else onCancelReply() },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_cancel), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Individual Temp TTL Chip
            if (individualTtlSeconds > 0L && editTarget == null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(
                            stringResource(R.string.chat_comp_temp_msg_fmt, ChatPolicies.formatDurationLabel(LocalContext.current, individualTtlSeconds)),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_remove),
                            modifier = Modifier.size(14.dp).clickable { onClearTtl() }
                        )
                    }
                }
            }

            // Action toolbar icons row (when composing new message)
            if (editTarget == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenEmojiPicker, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.EmojiEmotions, contentDescription = stringResource(R.string.chat_comp_emojis_cd), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onOpenMediaPicker, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = stringResource(R.string.chat_comp_media_cd), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onOpenTtlPicker, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Timer, contentDescription = stringResource(R.string.chat_comp_temp_msg_cd), tint = if (individualTtlSeconds > 0L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    if (canCreatePoll) {
                        IconButton(onClick = onOpenPollCreator, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Poll, contentDescription = stringResource(R.string.chat_comp_create_poll_cd), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (isAdmin) {
                        IconButton(onClick = onOpenScheduler, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = stringResource(R.string.chat_comp_schedule_cd), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Live Character Counter + Compact Text Input (1 line → max 4 lines) + Send button
            val charCount = remember(text) { ChatPolicies.messageCharCount(text) }
            val maxChars = ChatPolicies.MAX_MESSAGE_LENGTH
            val isApproachingLimit = charCount >= ChatPolicies.MESSAGE_WARNING_THRESHOLD
            val isOverLimit = charCount > maxChars

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(
                        width = if (isOverLimit) 1.5.dp else 1.dp,
                        color = if (isOverLimit) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.chat_comp_input_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            minLines = 1,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                FilledIconButton(
                    onClick = onSend,
                    enabled = text.isNotBlank() && !isOverLimit,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.action_send), modifier = Modifier.size(20.dp))
                }
            }

            if (charCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isOverLimit -> stringResource(R.string.chat_comp_char_limit_exceeded, maxChars)
                            isApproachingLimit -> stringResource(R.string.chat_comp_char_limit_near)
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isOverLimit -> MaterialTheme.colorScheme.error
                            isApproachingLimit -> MedTheme.colors.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$charCount / $maxChars",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isApproachingLimit || isOverLimit) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                            isOverLimit -> MaterialTheme.colorScheme.error
                            isApproachingLimit -> MedTheme.colors.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
