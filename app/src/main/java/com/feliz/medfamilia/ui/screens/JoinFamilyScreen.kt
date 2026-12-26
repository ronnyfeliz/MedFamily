package com.feliz.medfamilia.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.InvitationPreviewResult
import com.feliz.medfamilia.data.model.InviteValidationStatus
import com.feliz.medfamilia.data.model.ParsedInviteInput
import com.feliz.medfamilia.data.repository.FamilyCapacityFullException
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinFamilyScreen(
    initialInviteInput: String = "",
    onBack: () -> Unit,
    onJoined: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var inputText by remember { mutableStateOf(initialInviteInput) }
    var searching by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<InvitationPreviewResult?>(null) }
    var joinedFamilyName by remember { mutableStateOf<String?>(null) }
    var requestSentMessage by remember { mutableStateOf<String?>(null) }

    fun verifyInput(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        searching = true
        preview = null
        requestSentMessage = null
        scope.launch {
            try {
                preview = repository.previewInvitation(trimmed)
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.join_verify_error))
            } finally {
                searching = false
            }
        }
    }

    LaunchedEffect(initialInviteInput) {
        if (initialInviteInput.isNotBlank()) {
            inputText = initialInviteInput
            verifyInput(initialInviteInput)
        }
    }

    if (joinedFamilyName != null) {
        AlertDialog(
            onDismissRequest = {
                joinedFamilyName = null
                onJoined()
            },
            shape = RoundedCornerShape(22.dp),
            icon = {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MedTheme.colors.success,
                    modifier = Modifier.size(44.dp)
                )
            },
            title = { Text(stringResource(R.string.join_success_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.join_success_body, joinedFamilyName.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        joinedFamilyName = null
                        onJoined()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { ActionButtonLabel(stringResource(R.string.join_continue_upper), Icons.Default.Check) }
            }
        )
    }

    AppBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    title = { Text(stringResource(R.string.join_title), fontWeight = FontWeight.Bold) },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.JOIN_FAMILY)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = Color.Transparent
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        stringResource(R.string.join_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = {
                            inputText = it
                            if (preview != null) preview = null
                        },
                        label = { Text(stringResource(R.string.join_input_label)) },
                        placeholder = { Text(stringResource(R.string.join_input_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 1,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                        trailingIcon = {
                            if (inputText.isNotEmpty()) {
                                IconButton(onClick = { inputText = ""; preview = null }) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.d3_action_clear))
                                }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                SoundManager.playClick(context)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (clipText.isNotBlank()) {
                                    inputText = clipText
                                    verifyInput(clipText)
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.join_clipboard_empty)) }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.join_paste_btn), maxLines = 1)
                        }

                        Button(
                            onClick = {
                                SoundManager.playClick(context)
                                verifyInput(inputText)
                            },
                            enabled = inputText.isNotBlank() && !searching && !joining,
                            modifier = Modifier.weight(1.4f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (searching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(stringResource(R.string.join_verify_btn), fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    preview?.let { res ->
                        val fam = res.family
                        val cap = res.capacity
                        val inv = res.invitation
                        val isError = res.status !in setOf(InviteValidationStatus.VALID, InviteValidationStatus.ALREADY_MEMBER)

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when (res.status) {
                                    InviteValidationStatus.VALID -> MaterialTheme.colorScheme.surface
                                    InviteValidationStatus.ALREADY_MEMBER -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                },
                                contentColor = when (res.status) {
                                    InviteValidationStatus.VALID -> MaterialTheme.colorScheme.onSurface
                                    InviteValidationStatus.ALREADY_MEMBER -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when (res.status) {
                                            InviteValidationStatus.VALID -> Icons.Default.Verified
                                            InviteValidationStatus.ALREADY_MEMBER -> Icons.Default.Group
                                            InviteValidationStatus.FAMILY_FULL -> Icons.Default.GroupOff
                                            else -> Icons.Default.ErrorOutline
                                        },
                                        contentDescription = null,
                                        tint = when (res.status) {
                                            InviteValidationStatus.VALID -> MedTheme.colors.success
                                            InviteValidationStatus.ALREADY_MEMBER -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.error
                                        }
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = res.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (fam != null) {
                                            Text(
                                                text = "${fam.name}" + if (fam.publicId.isNotBlank()) " · ${fam.publicId}" else "",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }

                                if (fam != null && fam.description.isNotBlank()) {
                                    Text(
                                        text = fam.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (cap != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        LinearProgressIndicator(
                                            progress = { cap.occupancyFraction },
                                            color = if (cap.isFull) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                        Text(
                                            stringResource(
                                                R.string.join_capacity_line,
                                                cap.activeMembers,
                                                cap.maxMembers,
                                                cap.availableSpaces
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                if (inv != null && inv.expiresAt != null && inv.expiresAt > 0L) {
                                    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale())
                                    Text(
                                        stringResource(R.string.join_expires_line, fmt.format(Date(inv.expiresAt))),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Text(
                                    text = res.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (res.status == InviteValidationStatus.VALID && fam != null) {
                                    val parsedType = FamilyGovernancePolicy.parseInviteInput(inputText)
                                    val sourceType = if (parsedType is ParsedInviteInput.ByToken) "link" else "code"

                                    if (fam.requireJoinApproval) {
                                        Button(
                                            onClick = {
                                                SoundManager.playClick(context)
                                                joining = true
                                                scope.launch {
                                                    try {
                                                        repository.requestToJoinWithInvite(
                                                            familyId = fam.familyId,
                                                            inviteId = inv?.inviteId.orEmpty()
                                                        )
                                                        requestSentMessage = context.getString(R.string.join_request_sent, fam.name)
                                                    } catch (e: Exception) {
                                                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.join_request_error))
                                                    } finally {
                                                        joining = false
                                                    }
                                                }
                                            },
                                            enabled = !joining,
                                            modifier = Modifier.fillMaxWidth().height(50.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            if (joining) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(R.string.join_request_btn_upper), fontWeight = FontWeight.Bold)
                                            } else {
                                                ActionButtonLabel(stringResource(R.string.join_request_btn_upper), Icons.Default.GroupAdd, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                SoundManager.playClick(context)
                                                joining = true
                                                scope.launch {
                                                    try {
                                                        val joined = repository.acceptInvitation(
                                                            inviteId = inv?.inviteId,
                                                            legacyFamilyId = fam.familyId,
                                                            source = sourceType
                                                        )
                                                        joinedFamilyName = joined.name
                                                    } catch (e: FamilyCapacityFullException) {
                                                        verifyInput(inputText)
                                                        snackbarHostState.showSnackbar(context.getString(R.string.join_capacity_full_snack))
                                                    } catch (e: IllegalStateException) {
                                                        if (e.message == "REQUIRE_APPROVAL") {
                                                            repository.requestToJoinWithInvite(
                                                                familyId = fam.familyId,
                                                                inviteId = inv?.inviteId.orEmpty()
                                                            )
                                                            requestSentMessage = context.getString(R.string.join_request_sent, fam.name)
                                                        } else {
                                                            snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.join_complete_error))
                                                        }
                                                    } catch (e: Exception) {
                                                        verifyInput(inputText)
                                                        snackbarHostState.showSnackbar(e.message ?: context.getString(R.string.join_generic_error))
                                                    } finally {
                                                        joining = false
                                                    }
                                                }
                                            },
                                            enabled = !joining,
                                            modifier = Modifier.fillMaxWidth().height(50.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            if (joining) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(R.string.join_accept_btn_upper), fontWeight = FontWeight.Bold)
                                            } else {
                                                ActionButtonLabel(stringResource(R.string.join_accept_btn_upper), Icons.Default.GroupAdd, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                } else if (res.status == InviteValidationStatus.ALREADY_MEMBER) {
                                    Button(
                                        onClick = onJoined,
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.join_go_to_family), Icons.Default.Group, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (requestSentMessage != null) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(requestSentMessage!!, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                stringResource(R.string.join_footer_info),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
