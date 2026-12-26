package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.repository.FeedbackRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.FeedbackCategory
import com.feliz.medfamilia.util.FeedbackDraft
import com.feliz.medfamilia.util.FeedbackPolicy
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedbackScreen(
    initialCategoryRaw: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { FeedbackRepository() }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var category by remember(initialCategoryRaw) {
        mutableStateOf(FeedbackPolicy.parseCategory(initialCategoryRaw))
    }
    var subject by remember { mutableStateOf("") }
    var selectedModule by remember { mutableStateOf("Inicio") }
    var moduleMenuExpanded by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var rating by remember { mutableIntStateOf(0) }
    var allowContact by remember { mutableStateOf(true) }
    var includeDeviceInfo by remember { mutableStateOf(true) }
    var isSending by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var successMsg by remember { mutableStateOf<String?>(null) }

    val configured = remember { repo.isConfigured() }

    if (successMsg != null) {
        AlertDialog(
            onDismissRequest = { successMsg = null },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MedTheme.colors.success,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.feedback_sent_title),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = successMsg.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        successMsg = null
                        onBack()
                    }
                ) {
                    ActionButtonLabel(stringResource(R.string.action_back), Icons.AutoMirrored.Filled.ArrowBack, iconSize = 16.dp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        successMsg = null
                        subject = ""
                        steps = ""
                        message = ""
                        rating = 0
                        errorMsg = null
                    }
                ) {
                    Text(stringResource(R.string.feedback_send_another))
                }
            }
        )
    }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack, enabled = !isSending) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(feedbackTitleRes(category)),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!configured) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MedTheme.colors.warningContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MedTheme.colors.warning
                            )
                            Text(
                                text = stringResource(R.string.feedback_missing_key),
                                style = MaterialTheme.typography.bodySmall,
                                color = MedTheme.colors.onWarningContainer
                            )
                        }
                    }
                }

                // Selector de categoría (Error / Sugerencia / Opinión)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeedbackCategory.entries.forEach { cat ->
                        val selected = category == cat
                        val icon = when (cat) {
                            FeedbackCategory.ERROR -> Icons.Default.BugReport
                            FeedbackCategory.SUGGESTION -> Icons.Default.Lightbulb
                            FeedbackCategory.OPINION -> Icons.Default.Star
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!isSending) {
                                    category = cat
                                    errorMsg = null
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(feedbackShortLabelRes(cat)),
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            leadingIcon = {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        )
                    }
                }

                Text(
                    text = stringResource(feedbackSubtitleRes(category)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (category == FeedbackCategory.OPINION) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.feedback_rate_prompt),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    (1..5).forEach { star ->
                                        val active = star <= rating
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !isSending) {
                                                    rating = star
                                                    errorMsg = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (active) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = pluralStringResource(R.plurals.feedback_stars_desc, star, star),
                                                tint = if (active) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                                if (rating > 0) {
                                    Text(
                                        text = when (rating) {
                                            1 -> stringResource(R.string.feedback_rating_1)
                                            2 -> stringResource(R.string.feedback_rating_2)
                                            3 -> stringResource(R.string.feedback_rating_3)
                                            4 -> stringResource(R.string.feedback_rating_4)
                                            else -> stringResource(R.string.feedback_rating_5)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (category != FeedbackCategory.OPINION) {
                            ExposedDropdownMenuBox(
                                expanded = moduleMenuExpanded,
                                onExpandedChange = { if (!isSending) moduleMenuExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedModule,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.feedback_module_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = moduleMenuExpanded) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = moduleMenuExpanded,
                                    onDismissRequest = { moduleMenuExpanded = false }
                                ) {
                                    FeedbackPolicy.APP_MODULES.forEach { mod ->
                                        DropdownMenuItem(
                                            text = { Text(mod) },
                                            onClick = {
                                                selectedModule = mod
                                                moduleMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = subject,
                            onValueChange = {
                                if (it.length <= FeedbackPolicy.MAX_SUBJECT_LENGTH) subject = it
                                errorMsg = null
                            },
                            label = { Text(stringResource(R.string.feedback_subject_label)) },
                            singleLine = true,
                            enabled = !isSending,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (category == FeedbackCategory.ERROR) {
                            OutlinedTextField(
                                value = steps,
                                onValueChange = {
                                    if (it.length <= FeedbackPolicy.MAX_STEPS_LENGTH) steps = it
                                    errorMsg = null
                                },
                                label = { Text(stringResource(R.string.feedback_steps_label)) },
                                placeholder = { Text(stringResource(R.string.feedback_steps_hint)) },
                                minLines = 2,
                                maxLines = 5,
                                enabled = !isSending,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = message,
                            onValueChange = {
                                if (it.length <= FeedbackPolicy.MAX_MESSAGE_LENGTH) message = it
                                errorMsg = null
                            },
                            label = { Text(stringResource(feedbackMessageLabelRes(category))) },
                            placeholder = { Text(stringResource(feedbackMessageHintRes(category))) },
                            minLines = 4,
                            maxLines = 10,
                            enabled = !isSending,
                            supportingText = {
                                Text("${message.length}/${FeedbackPolicy.MAX_MESSAGE_LENGTH}")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(stringResource(R.string.feedback_allow_contact), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    stringResource(R.string.feedback_allow_contact_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = allowContact, onCheckedChange = { allowContact = it }, enabled = !isSending)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(stringResource(R.string.feedback_include_device), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    stringResource(R.string.feedback_include_device_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = includeDeviceInfo, onCheckedChange = { includeDeviceInfo = it }, enabled = !isSending)
                        }
                    }
                }

                errorMsg?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MedTheme.colors.dangerContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MedTheme.colors.danger)
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MedTheme.colors.onDangerContainer)
                        }
                    }
                }

                Button(
                    onClick = {
                        val draft = FeedbackDraft(
                            category = category,
                            subject = subject,
                            module = if (category == FeedbackCategory.OPINION) "" else selectedModule,
                            steps = if (category == FeedbackCategory.ERROR) steps else "",
                            message = message,
                            rating = if (category == FeedbackCategory.OPINION) rating else 0,
                            allowContact = allowContact,
                            includeDeviceInfo = includeDeviceInfo
                        )
                        FeedbackPolicy.validate(draft)?.let {
                            errorMsg = it
                            return@Button
                        }
                        isSending = true
                        errorMsg = null
                        scope.launch {
                            repo.submitFeedback(draft)
                                .onSuccess { okText -> successMsg = okText }
                                .onFailure { err -> errorMsg = err.message ?: context.getString(R.string.feedback_send_error) }
                            isSending = false
                        }
                    },
                    enabled = !isSending && configured,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.feedback_sending))
                    } else {
                        ActionButtonLabel(stringResource(R.string.action_send), Icons.AutoMirrored.Filled.Send, iconSize = 18.dp)
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun feedbackTitleRes(cat: FeedbackCategory): Int = when (cat) {
    FeedbackCategory.ERROR -> R.string.feedback_cat_error_title
    FeedbackCategory.SUGGESTION -> R.string.feedback_cat_suggestion_title
    FeedbackCategory.OPINION -> R.string.feedback_cat_opinion_title
}

private fun feedbackShortLabelRes(cat: FeedbackCategory): Int = when (cat) {
    FeedbackCategory.ERROR -> R.string.feedback_cat_error_short
    FeedbackCategory.SUGGESTION -> R.string.feedback_cat_suggestion_short
    FeedbackCategory.OPINION -> R.string.feedback_cat_opinion_short
}

private fun feedbackSubtitleRes(cat: FeedbackCategory): Int = when (cat) {
    FeedbackCategory.ERROR -> R.string.feedback_cat_error_sub
    FeedbackCategory.SUGGESTION -> R.string.feedback_cat_suggestion_sub
    FeedbackCategory.OPINION -> R.string.feedback_cat_opinion_sub
}

private fun feedbackMessageLabelRes(cat: FeedbackCategory): Int = when (cat) {
    FeedbackCategory.ERROR -> R.string.feedback_cat_error_msg_label
    FeedbackCategory.SUGGESTION -> R.string.feedback_cat_suggestion_msg_label
    FeedbackCategory.OPINION -> R.string.feedback_cat_opinion_msg_label
}

private fun feedbackMessageHintRes(cat: FeedbackCategory): Int = when (cat) {
    FeedbackCategory.ERROR -> R.string.feedback_cat_error_msg_hint
    FeedbackCategory.SUGGESTION -> R.string.feedback_cat_suggestion_msg_hint
    FeedbackCategory.OPINION -> R.string.feedback_cat_opinion_msg_hint
}
