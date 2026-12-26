package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.OfflineDoseActionType
import com.feliz.medfamilia.util.OfflineDoseStatus
import com.feliz.medfamilia.util.PendingDoseAction

@Composable
fun OfflineDoseQueueBanner(
    actions: List<PendingDoseAction>,
    onRetry: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return
    val semantic = MedTheme.colors
    val hasFailures = actions.any { it.status != OfflineDoseStatus.PENDING }
    val bg = if (hasFailures) semantic.dangerContainer.copy(alpha = if (MedTheme.isDark) 0.4f else 0.55f)
        else semantic.warningContainer.copy(alpha = if (MedTheme.isDark) 0.4f else 0.55f)
    val accent = if (hasFailures) semantic.danger else semantic.warning

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (hasFailures) MedIcons.Warning else MedIcons.Schedule,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.offline_queue_title) + " (${actions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            actions.forEach { item ->
                val statusLabel = stringResource(
                    when (item.status) {
                        OfflineDoseStatus.PENDING -> R.string.offline_status_pending
                        OfflineDoseStatus.FAILED_EXPIRED -> R.string.offline_status_expired
                        OfflineDoseStatus.CONFLICT -> R.string.offline_status_conflict
                        OfflineDoseStatus.FAILED -> R.string.offline_status_failed
                    }
                )
                val typeLabel = when (item.actionType) {
                    OfflineDoseActionType.MARK_TAKEN -> stringResource(R.string.dose_status_taken)
                    OfflineDoseActionType.MARK_NOT_TAKEN -> stringResource(R.string.dose_status_missed_manual)
                    OfflineDoseActionType.UNDO -> stringResource(R.string.crev_btn_revert)
                }
                val timePart = item.horaProgramada.takeIf { it.isNotBlank() }
                    ?.let { DateTimeUtils.formatTimeForDisplay(it) }
                    .orEmpty()
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = listOf(item.medicationName.ifBlank { item.logId }, typeLabel, timePart)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = statusLabel + if (item.errorMessage.isNotBlank()) " — ${item.errorMessage}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.status == OfflineDoseStatus.PENDING) semantic.warning else semantic.danger
                        )
                        if (item.status != OfflineDoseStatus.PENDING) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (item.status == OfflineDoseStatus.FAILED) {
                                    TextButton(
                                        onClick = { onRetry(item.actionId) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(stringResource(R.string.action_retry))
                                    }
                                }
                                TextButton(
                                    onClick = { onDismiss(item.actionId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(stringResource(R.string.offline_action_dismiss))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
