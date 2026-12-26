package com.feliz.medfamilia.ui.components.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.feliz.medfamilia.data.model.ChatClosedWritePolicy
import com.feliz.medfamilia.data.model.ChatDayScheduleConfig
import com.feliz.medfamilia.data.model.ChatManualOverrideMode
import com.feliz.medfamilia.data.model.ChatScheduleEvaluation
import com.feliz.medfamilia.data.model.FamilyChatConfig
import com.feliz.medfamilia.data.repository.ManualChatControlAction
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.MedTimePickerDialog
import com.feliz.medfamilia.ui.components.rememberChatUnsavedChangesGuard
import com.feliz.medfamilia.ui.components.rememberUnsavedChangesGuard
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpSize
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ChatScheduleDraft
import com.feliz.medfamilia.util.ChatScheduleEvaluator

@Composable
fun ChatStatusBadge(
    isOpen: Boolean,
    compact: Boolean = false
) {
    val sem = MedTheme.colors
    val bgColor = if (isOpen) sem.successContainer else sem.dangerContainer
    val contentColor = if (isOpen) sem.onSuccessContainer else sem.onDangerContainer
    val label = stringResource(if (isOpen) R.string.chat_sched_badge_open else R.string.chat_sched_badge_closed)

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isOpen) Icons.Default.LockOpen else Icons.Default.Lock,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(if (compact) 11.dp else 13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScheduleTwoButtonRow(
    first: @Composable (Modifier) -> Unit,
    second: (@Composable (Modifier) -> Unit)? = null
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (second == null) {
            first(Modifier.fillMaxWidth().heightIn(min = 48.dp))
        } else {
            val stack = maxWidth < 300.dp || fontScale >= 1.15f
            if (stack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    first(Modifier.fillMaxWidth().heightIn(min = 48.dp))
                    second(Modifier.fillMaxWidth().heightIn(min = 48.dp))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    first(Modifier.weight(1f).heightIn(min = 48.dp))
                    second(Modifier.weight(1f).heightIn(min = 48.dp))
                }
            }
        }
    }
}

@Composable
private fun ScheduleButtonContent(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconSize: androidx.compose.ui.unit.Dp = 16.dp,
    style: androidx.compose.ui.text.TextStyle = LocalTextStyle.current
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(iconSize))
        Text(
            text = text,
            style = style,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScheduleSettingsDialog(
    isAdmin: Boolean,
    config: FamilyChatConfig,
    evaluation: ChatScheduleEvaluation,
    onSaveSchedule: (
        autoEnabled: Boolean,
        autoPaused: Boolean,
        timeZone: String,
        closedPolicy: ChatClosedWritePolicy,
        daySchedules: Map<String, ChatDayScheduleConfig>
    ) -> Unit,
    onSaveScheduleWithResult: ((
        autoEnabled: Boolean,
        autoPaused: Boolean,
        timeZone: String,
        closedPolicy: ChatClosedWritePolicy,
        daySchedules: Map<String, ChatDayScheduleConfig>,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit)? = null,
    onApplyManualAction: (ManualChatControlAction, Long?, String) -> Unit,
    onDismiss: () -> Unit
) {
    // Instantánea inicial estable mientras la ventana permanece abierta para la familia actual
    val context = LocalContext.current
    val initialDraft = remember(config.familyId) { ChatScheduleDraft.fromConfig(config) }

    var autoEnabled by remember(config.familyId) { mutableStateOf(initialDraft.autoScheduleEnabled) }
    var timeZone by remember(config.familyId) { mutableStateOf(initialDraft.scheduleTimeZone) }
    var closedPolicy by remember(config.familyId) { mutableStateOf(initialDraft.closedWritePolicy) }
    var daySchedules by remember(config.familyId) { mutableStateOf(initialDraft.daySchedules) }
    var isSaving by remember(config.familyId) { mutableStateOf(false) }
    var saveError by remember(config.familyId) { mutableStateOf<String?>(null) }

    val currentDraft = ChatScheduleDraft(
        autoScheduleEnabled = autoEnabled,
        scheduleTimeZone = timeZone,
        closedWritePolicy = closedPolicy,
        daySchedules = daySchedules
    )
    val isValid = currentDraft.isValid()
    val isDirty = isAdmin && currentDraft.hasChangesComparedTo(initialDraft)
    val unsavedGuard = rememberUnsavedChangesGuard(
        hasUnsavedChanges = isDirty && !isSaving,
        onConfirmExit = onDismiss,
        title = stringResource(R.string.ucg_title),
        message = stringResource(R.string.chat_sched_discard_msg),
        continueLabel = stringResource(R.string.ucg_continue),
        discardLabel = stringResource(R.string.fam_edit_discard_btn)
    )

    fun requestClose() {
        if (isSaving) return
        unsavedGuard.requestAction {
            autoEnabled = initialDraft.autoScheduleEnabled
            timeZone = initialDraft.scheduleTimeZone
            closedPolicy = initialDraft.closedWritePolicy
            daySchedules = initialDraft.daySchedules
            saveError = null
            onDismiss()
        }
    }

    var templateOpenMinute by remember(config.familyId) { mutableIntStateOf(7 * 60) }
    var templateCloseMinute by remember(config.familyId) { mutableIntStateOf(22 * 60) }
    var copySourceDayKey by remember { mutableStateOf<String?>(null) }
    var extraordinaryAction by remember { mutableStateOf<ManualChatControlAction?>(null) }

    val tzOptions = remember(context) { ChatScheduleEvaluator.commonTimeZones(context) }
    var clockPickerTarget by remember { mutableStateOf<Pair<Int, (Int) -> Unit>?>(null) }

    fun openClockPicker(initialMinute: Int, onPicked: (Int) -> Unit) {
        clockPickerTarget = initialMinute to onPicked
    }

    clockPickerTarget?.let { (initialMinute, onPicked) ->
        val h = (initialMinute / 60).coerceIn(0, 23)
        val m = (initialMinute % 60).coerceIn(0, 59)
        val initStr = String.format(java.util.Locale.US, "%02d:%02d", h, m)
        MedTimePickerDialog(
            initialTime = initStr,
            title = stringResource(R.string.action_select_time),
            onConfirm = { normalized ->
                val parts = normalized.split(":")
                val ph = parts.getOrNull(0)?.toIntOrNull() ?: h
                val pm = parts.getOrNull(1)?.toIntOrNull() ?: m
                onPicked((ph * 60 + pm).coerceIn(0, 1439))
                clockPickerTarget = null
            },
            onDismiss = { clockPickerTarget = null }
        )
    }

    copySourceDayKey?.let { srcKey ->
        CopyDayScheduleDialog(
            sourceDayKey = srcKey,
            onConfirm = { targets ->
                daySchedules = ChatScheduleEvaluator.copyDayScheduleToDays(daySchedules, srcKey, targets)
                copySourceDayKey = null
            },
            onDismiss = { copySourceDayKey = null }
        )
    }

    extraordinaryAction?.let { action ->
        ExtraordinaryControlDialog(
            action = action,
            config = config,
            onConfirm = { untilMillis, reason ->
                onApplyManualAction(action, untilMillis, reason)
                extraordinaryAction = null
            },
            onDismiss = { extraordinaryAction = null }
        )
    }

    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.90f).dp
    Dialog(
        onDismissRequest = { if (!isSaving) requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxDialogHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Dialog Top Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.chat_sched_dialog_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatStatusBadge(isOpen = evaluation.isOpen, compact = false)
                                if (isDirty) {
                                    Text(
                                        text = stringResource(R.string.chat_sched_unsaved_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MedTheme.colors.warning,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ContextualHelpIcon(
                                topic = HelpTopic.CHAT_TEMP_AND_SCHEDULE,
                                size = ContextualHelpSize.INLINE
                            )
                            IconButton(enabled = !isSaving, onClick = { requestClose() }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                            }
                        }
                    }
                    HorizontalDivider()

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    // Live schedule overview card
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.chat_sched_today_fmt, ChatScheduleEvaluator.localizedTodayWindowLabel(context, config)),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val nextOpenLocalized = ChatScheduleEvaluator.localizedNextOpenDisplay(context, evaluation)
                            val nextCloseLocalized = ChatScheduleEvaluator.localizedNextCloseDisplay(context, evaluation)
                            if (nextOpenLocalized.isNotBlank()) {
                                Text(stringResource(R.string.chat_sched_next_open_fmt, nextOpenLocalized), style = MaterialTheme.typography.labelSmall)
                            }
                            if (nextCloseLocalized.isNotBlank()) {
                                Text(stringResource(R.string.chat_sched_next_close_fmt, nextCloseLocalized), style = MaterialTheme.typography.labelSmall)
                            }
                            if (evaluation.manualOverride != ChatManualOverrideMode.NONE) {
                                val bySuffix = if (evaluation.manualOverrideByName.isNotBlank()) {
                                    stringResource(R.string.chat_sched_override_by_fmt, evaluation.manualOverrideByName)
                                } else ""
                                Text(
                                    text = stringResource(R.string.chat_sched_override_fmt, ChatScheduleEvaluator.localizedManualOverrideLabel(context, evaluation.manualOverride), bySuffix),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = stringResource(R.string.chat_sched_timezone_fmt, evaluation.timeZoneId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!isAdmin) {
                        Text(
                            text = stringResource(R.string.chat_sched_closed_policy_fmt, ChatScheduleEvaluator.localizedClosedWritePolicyLabel(context, evaluation.closedWritePolicy)),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(stringResource(R.string.chat_sched_weekly_configured), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        ChatScheduleEvaluator.orderedDays.forEach { (key, _) ->
                            val dayName = ChatScheduleEvaluator.localizedDayName(context, key)
                            val rule = daySchedules[key] ?: ChatDayScheduleConfig()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(dayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (rule.enabled) {
                                        "${ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, rule.openMinute)} – ${ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, rule.closeMinute)}"
                                    } else stringResource(R.string.chat_sched_closed_all_day),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        return@Column
                    }

                    // Manual & Extraordinary Controls (independientes del borrador de configuración)
                    Text(stringResource(R.string.chat_sched_manual_section), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ScheduleTwoButtonRow(
                        first = { mod ->
                            OutlinedButton(
                                onClick = { onApplyManualAction(ManualChatControlAction.OPEN_MANUAL, null, "Apertura manual") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(Icons.Default.LockOpen, stringResource(R.string.chat_sched_open_manual))
                            }
                        },
                        second = { mod ->
                            OutlinedButton(
                                onClick = { onApplyManualAction(ManualChatControlAction.CLOSE_MANUAL, null, "Cierre manual") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(Icons.Default.Lock, stringResource(R.string.chat_sched_close_manual))
                            }
                        }
                    )

                    ScheduleTwoButtonRow(
                        first = { mod ->
                            FilledTonalButton(
                                onClick = { extraordinaryAction = ManualChatControlAction.EXTRAORDINARY_OPEN },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(Icons.Default.LockOpen, stringResource(R.string.chat_sched_extra_open))
                            }
                        },
                        second = { mod ->
                            FilledTonalButton(
                                onClick = { extraordinaryAction = ManualChatControlAction.EXTRAORDINARY_CLOSE },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(Icons.Default.Lock, stringResource(R.string.chat_sched_extra_close))
                            }
                        }
                    )

                    ScheduleTwoButtonRow(
                        first = { mod ->
                            OutlinedButton(
                                onClick = {
                                    val act = if (config.autoSchedulePaused) {
                                        ManualChatControlAction.RESUME_SCHEDULE
                                    } else {
                                        ManualChatControlAction.PAUSE_SCHEDULE
                                    }
                                    onApplyManualAction(act, null, "")
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(
                                    if (config.autoSchedulePaused) Icons.Default.PlayCircle else Icons.Default.PauseCircle,
                                    stringResource(if (config.autoSchedulePaused) R.string.chat_sched_resume_btn else R.string.chat_sched_pause_btn)
                                )
                            }
                        },
                        second = if (evaluation.manualOverride != ChatManualOverrideMode.NONE) {
                            { mod ->
                                OutlinedButton(
                                    onClick = { onApplyManualAction(ManualChatControlAction.RETURN_TO_AUTO, null, "") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = mod
                                ) {
                                    ScheduleButtonContent(Icons.Default.Autorenew, stringResource(R.string.chat_sched_return_auto))
                                }
                            }
                        } else null
                    )

                    HorizontalDivider()

                    // Enable / Pause Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.chat_sched_auto_enable_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = stringResource(R.string.chat_sched_auto_enable_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoEnabled, onCheckedChange = { autoEnabled = it })
                    }

                    // Timezone selector
                    Text(stringResource(R.string.chat_sched_tz_ref_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tzOptions.forEach { opt ->
                            FilterChip(
                                selected = timeZone == opt.zoneId,
                                onClick = { timeZone = opt.zoneId },
                                label = { Text(opt.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Closure write permissions
                    Text(stringResource(R.string.chat_sched_closed_perms_title), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    ChatClosedWritePolicy.entries.forEach { policy ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (closedPolicy == policy) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { closedPolicy = policy }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = closedPolicy == policy, onClick = { closedPolicy = policy })
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ChatScheduleEvaluator.localizedClosedWritePolicyLabel(context, policy), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(ChatScheduleEvaluator.localizedClosedWritePolicyDescription(context, policy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Quick Weekly Template
                    Text(stringResource(R.string.chat_sched_template_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ScheduleTwoButtonRow(
                        first = { mod ->
                            OutlinedButton(
                                onClick = { openClockPicker(templateOpenMinute) { templateOpenMinute = it } },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(
                                    icon = Icons.Default.AccessTime,
                                    text = stringResource(R.string.chat_sched_opens_fmt, ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, templateOpenMinute)),
                                    iconSize = 15.dp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        },
                        second = { mod ->
                            OutlinedButton(
                                onClick = { openClockPicker(templateCloseMinute) { templateCloseMinute = it } },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = mod
                            ) {
                                ScheduleButtonContent(
                                    icon = Icons.Default.Schedule,
                                    text = stringResource(R.string.chat_sched_closes_fmt, ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, templateCloseMinute)),
                                    iconSize = 15.dp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                daySchedules = ChatScheduleEvaluator.applyScheduleToAllDays(
                                    templateOpenMinute,
                                    templateCloseMinute,
                                    enabled = true
                                )
                            },
                            label = { Text(stringResource(R.string.chat_sched_apply_week)) }
                        )
                        AssistChip(
                            onClick = {
                                daySchedules = ChatScheduleEvaluator.applyScheduleToWeekdays(
                                    daySchedules,
                                    templateOpenMinute,
                                    templateCloseMinute,
                                    enabled = true
                                )
                            },
                            label = { Text(stringResource(R.string.chat_sched_apply_weekdays)) }
                        )
                        AssistChip(
                            onClick = {
                                daySchedules = ChatScheduleEvaluator.applyScheduleToWeekend(
                                    daySchedules,
                                    templateOpenMinute,
                                    templateCloseMinute,
                                    enabled = true
                                )
                            },
                            label = { Text(stringResource(R.string.chat_sched_apply_weekend)) }
                        )
                    }

                    // Per-Day Customized Schedule (Lunes .. Domingo)
                    Text(stringResource(R.string.chat_sched_custom_per_day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ChatScheduleEvaluator.orderedDays.forEach { (key, _) ->
                        val dayName = ChatScheduleEvaluator.localizedDayName(context, key)
                        val rule = daySchedules[key] ?: ChatDayScheduleConfig()
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(dayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { copySourceDayKey = key },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.chat_sched_copy_day_cd, dayName), modifier = Modifier.size(16.dp))
                                        }
                                        Switch(
                                            checked = rule.enabled,
                                            onCheckedChange = { enabled ->
                                                val mutable = daySchedules.toMutableMap()
                                                mutable[key] = rule.copy(enabled = enabled)
                                                daySchedules = mutable
                                            }
                                        )
                                    }
                                }
                                if (rule.enabled) {
                                    ScheduleTwoButtonRow(
                                        first = { mod ->
                                            OutlinedButton(
                                                onClick = {
                                                    openClockPicker(rule.openMinute) { picked ->
                                                        val mutable = daySchedules.toMutableMap()
                                                        mutable[key] = rule.copy(openMinute = picked)
                                                        daySchedules = mutable
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = mod
                                            ) {
                                                ScheduleButtonContent(
                                                    icon = Icons.Default.AccessTime,
                                                    text = stringResource(R.string.chat_sched_opening_fmt, ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, rule.openMinute)),
                                                    iconSize = 15.dp,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        },
                                        second = { mod ->
                                            OutlinedButton(
                                                onClick = {
                                                    openClockPicker(rule.closeMinute) { picked ->
                                                        val mutable = daySchedules.toMutableMap()
                                                        mutable[key] = rule.copy(closeMinute = picked)
                                                        daySchedules = mutable
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = mod
                                            ) {
                                                ScheduleButtonContent(
                                                    icon = Icons.Default.Schedule,
                                                    text = stringResource(R.string.chat_sched_closing_fmt, ChatScheduleEvaluator.localizedFormatMinuteOfDay(context, rule.closeMinute)),
                                                    iconSize = 15.dp,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.chat_sched_closed_all_day),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                if (isAdmin) {
                    saveError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    HorizontalDivider()
                    val onSaveClick = {
                        saveError = null
                        if (isDirty && isValid && !isSaving) {
                            if (onSaveScheduleWithResult != null) {
                                isSaving = true
                                onSaveScheduleWithResult(
                                    autoEnabled,
                                    config.autoSchedulePaused,
                                    timeZone,
                                    closedPolicy,
                                    daySchedules
                                ) { res ->
                                    isSaving = false
                                    if (res.isSuccess) {
                                        unsavedGuard.markSaved()
                                        onDismiss()
                                    } else {
                                        saveError = res.exceptionOrNull()?.message
                                            ?: context.getString(R.string.chat_sched_save_error)
                                    }
                                }
                            } else {
                                onSaveSchedule(
                                    autoEnabled,
                                    config.autoSchedulePaused,
                                    timeZone,
                                    closedPolicy,
                                    daySchedules
                                )
                                unsavedGuard.markSaved()
                                onDismiss()
                            }
                        }
                    }
                    val fontScaleBottom = LocalDensity.current.fontScale
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        val stackBottom = maxWidth < 290.dp || fontScaleBottom >= 1.25f
                        val cancelBtn: @Composable (Modifier) -> Unit = { mod ->
                            OutlinedButton(
                                enabled = !isSaving,
                                onClick = { requestClose() },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = mod.heightIn(min = 48.dp)
                            ) {
                                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp)
                            }
                        }
                        val saveBtn: @Composable (Modifier) -> Unit = { mod ->
                            Button(
                                enabled = isDirty && isValid && !isSaving,
                                onClick = onSaveClick,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = mod.heightIn(min = 48.dp)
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
                                    ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Check, iconSize = 16.dp)
                                }
                            }
                        }
                        if (stackBottom) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                saveBtn(Modifier.fillMaxWidth())
                                cancelBtn(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                cancelBtn(Modifier.weight(1f))
                                saveBtn(Modifier.weight(1f))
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
private fun CopyDayScheduleDialog(
    sourceDayKey: String,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val srcName = ChatScheduleEvaluator.localizedDayName(context, sourceDayKey)
    var selectedTargets by remember(sourceDayKey) {
        mutableStateOf(ChatScheduleEvaluator.orderedDays.map { it.first }.filter { it != sourceDayKey }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.chat_sched_copy_title_fmt, srcName), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = { selectedTargets = setOf("1", "2", "3", "4", "5") },
                        label = { Text(stringResource(R.string.chat_sched_mon_fri_short)) }
                    )
                    AssistChip(
                        onClick = { selectedTargets = (1..7).map { it.toString() }.toSet() },
                        label = { Text(stringResource(R.string.chat_sched_full_week)) }
                    )
                }
                ChatScheduleEvaluator.orderedDays.forEach { (key, _) ->
                    val name = ChatScheduleEvaluator.localizedDayName(context, key)
                    if (key == sourceDayKey) return@forEach
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTargets = if (key in selectedTargets) selectedTargets - key else selectedTargets + key
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = key in selectedTargets,
                            onCheckedChange = {
                                selectedTargets = if (it) selectedTargets + key else selectedTargets - key
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedTargets) },
                enabled = selectedTargets.isNotEmpty()
            ) { ActionButtonLabel(stringResource(R.string.action_copy), Icons.Default.ContentCopy, iconSize = 16.dp) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

@Composable
private fun ExtraordinaryControlDialog(
    action: ManualChatControlAction,
    config: FamilyChatConfig,
    onConfirm: (untilMillis: Long?, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isExtraOpen = action == ManualChatControlAction.EXTRAORDINARY_OPEN
    val durations = listOf(
        stringResource(R.string.chat_sched_dur_30m) to 30L * 60_000L,
        stringResource(R.string.chat_sched_dur_1h) to 60L * 60_000L,
        stringResource(R.string.chat_sched_dur_2h) to 120L * 60_000L,
        stringResource(R.string.chat_sched_dur_next) to -1L,
        stringResource(R.string.chat_sched_dur_until_changed) to 0L
    )
    var selectedDuration by remember { mutableLongStateOf(60L * 60_000L) }
    var reason by remember { mutableStateOf("") }
    val isExtraDirty = reason.isNotBlank() || selectedDuration != 60L * 60_000L
    val extraGuard = rememberChatUnsavedChangesGuard(
        hasUnsavedChanges = isExtraDirty,
        onConfirmExit = onDismiss
    )

    AlertDialog(
        onDismissRequest = { extraGuard.requestExit() },
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(
                stringResource(if (isExtraOpen) R.string.chat_sched_extra_open_title else R.string.chat_sched_extra_close_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.chat_sched_duration_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                durations.forEach { (label, durMs) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedDuration = durMs },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedDuration == durMs, onClick = { selectedDuration = durMs })
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 180) reason = it },
                    label = { Text(stringResource(R.string.chat_sched_reason_label)) },
                    placeholder = { Text(stringResource(if (isExtraOpen) R.string.chat_sched_reason_open_ph else R.string.chat_sched_reason_close_ph)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val now = System.currentTimeMillis()
                val until = when {
                    selectedDuration > 0L -> now + selectedDuration
                    selectedDuration == -1L -> ChatScheduleEvaluator.nextOppositeBoundary(
                        config = config,
                        openingNow = isExtraOpen,
                        nowMillis = now
                    )
                    else -> null
                }
                extraGuard.markSaved()
                onConfirm(until, reason)
            }) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), if (isExtraOpen) Icons.Default.LockOpen else Icons.Default.Lock) }
        },
        dismissButton = {
            TextButton(onClick = { extraGuard.requestExit() }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}
