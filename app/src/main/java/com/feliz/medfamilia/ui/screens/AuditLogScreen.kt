package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.AuditLogParser
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Consulta del registro de auditoría: quién hizo qué, sobre qué elemento,
 * cuándo, con qué resultado y el estado antes/después cuando aplica.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var logs by remember { mutableStateOf<List<AuditLog>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            isLoading = true
            error = null
            try {
                val familyId = repository.getUserFamilyId()
                val res = repository.getAuditLogsResult(familyId = familyId)
                res.onSuccess { fetched ->
                    logs = fetched
                }.onFailure { err ->
                    logs = emptyList()
                    error = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.audit_load_error)
                }
            } catch (e: Exception) {
                logs = emptyList()
                error = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.audit_load_error)
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    AppBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.audit_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        TextButton(onClick = { reload() }) {
                            ActionButtonLabel(stringResource(R.string.audit_refresh), Icons.Default.Refresh, iconSize = 16.dp)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    error != null -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = error ?: stringResource(R.string.audit_load_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { reload() }) {
                            ActionButtonLabel(stringResource(R.string.action_retry), Icons.Default.Refresh, iconSize = 16.dp)
                        }
                    }
                    logs.isEmpty() -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.audit_empty_title), fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.audit_empty_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = logs,
                            key = { index, log -> AuditLogParser.uniqueListKey(log, index) }
                        ) { _, log ->
                            AuditLogCard(log)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogCard(log: AuditLog) {
    val (icon, tint) = when (log.action) {
        "restore" -> Icons.Default.Restore to MaterialTheme.colorScheme.primary
        "delete", "soft_delete", "remove_member", "leave_family", "delete_family" ->
            Icons.Default.Delete to MaterialTheme.colorScheme.error
        "cancel" -> Icons.Default.WarningAmber to MaterialTheme.colorScheme.error
        "revert" -> Icons.Default.Restore to MaterialTheme.colorScheme.tertiary
        else -> Icons.Default.History to MaterialTheme.colorScheme.primary
    }
    val dateText = remember(log.timestamp) {
        if (log.timestamp <= 0L) "" else runCatching {
            SimpleDateFormat("dd/MM/yyyy HH:mm", AppLocaleManager.activeLocale()).format(Date(log.timestamp))
        }.getOrDefault("")
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(actionLabelRes(log.action)),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (log.entityName.isNotBlank()) {
                    Text(log.entityName, style = MaterialTheme.typography.bodyMedium)
                }
                if (log.details.isNotBlank()) {
                    Text(
                        log.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (log.beforeState.isNotBlank() || log.afterState.isNotBlank()) {
                    Text(
                        text = stringResource(
                            R.string.audit_before_after,
                            log.beforeState.ifBlank { "—" },
                            log.afterState.ifBlank { "—" }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val entityRes = entityLabelRes(log.entityType)
                val resolvedEntity = if (entityRes != null) stringResource(entityRes) else log.entityType
                val meta = buildString {
                    append(resolvedEntity)
                    if (log.userName.isNotBlank()) append(" · ${log.userName}")
                    if (dateText.isNotBlank()) append(" · $dateText")
                }
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (log.result != "ok" && log.result.isNotBlank()) {
                    Text(log.result, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun actionLabelRes(action: String): Int = when (action) {
    "soft_delete" -> R.string.audit_action_soft_delete
    "delete" -> R.string.audit_action_delete
    "delete_family" -> R.string.audit_action_delete_family
    "remove_member" -> R.string.audit_action_remove_member
    "leave_family" -> R.string.audit_action_leave_family
    "restore" -> R.string.audit_action_restore
    "cancel" -> R.string.audit_action_cancel
    "revert", "revert_medication_log" -> R.string.audit_action_revert
    "mark_taken" -> R.string.audit_action_mark_taken
    "mark_not_taken" -> R.string.audit_action_mark_not_taken
    "update_stock" -> R.string.audit_action_update_stock
    "add_shopping_item" -> R.string.audit_action_add_shopping_item
    "update_shopping_item" -> R.string.audit_action_update_shopping_item
    "confirm_shopping_purchase" -> R.string.audit_action_confirm_shopping_purchase
    "create_medication" -> R.string.audit_action_create_medication
    "update_medication" -> R.string.audit_action_update_medication
    "update_schedule" -> R.string.audit_action_update_schedule
    "create_treatment" -> R.string.audit_action_create_treatment
    "update_treatment" -> R.string.audit_action_update_treatment
    "link_treatment" -> R.string.audit_action_link_treatment
    "unlink_treatment" -> R.string.audit_action_unlink_treatment
    "finalize_treatment" -> R.string.audit_action_finalize_treatment
    "suspend_treatment" -> R.string.audit_action_suspend_treatment
    "reactivate_treatment" -> R.string.audit_action_reactivate_treatment
    "reopen_treatment" -> R.string.audit_action_reopen_treatment
    "update_member_permissions" -> R.string.audit_action_update_member_permissions
    "suspend_permissions" -> R.string.audit_action_suspend_permissions
    "restore_permissions" -> R.string.audit_action_restore_permissions
    "change_member_role" -> R.string.audit_action_change_member_role
    "create_family" -> R.string.audit_action_create_family
    "update_family_settings" -> R.string.audit_action_update_family_settings
    "create_invite", "regenerate_invite" -> R.string.audit_action_create_invite
    "revoke_invite" -> R.string.audit_action_revoke_invite
    "accept_invite" -> R.string.audit_action_accept_invite
    else -> R.string.audit_action_default
}

private fun entityLabelRes(entityType: String): Int? = when (entityType) {
    "medication" -> R.string.audit_entity_medication
    "medication_log" -> R.string.audit_entity_medication_log
    "treatment" -> R.string.audit_entity_treatment
    "treatment_medication" -> R.string.audit_entity_treatment_medication
    "medication_schedule" -> R.string.audit_entity_medication_schedule
    "stock" -> R.string.audit_entity_stock
    "patient" -> R.string.audit_entity_patient
    "family" -> R.string.audit_entity_family
    "family_member" -> R.string.audit_entity_family_member
    "family_invite" -> R.string.audit_entity_family_invite
    "family_join_request" -> R.string.audit_entity_family_join_request
    "notification" -> R.string.audit_entity_notification
    "shopping_item" -> R.string.audit_entity_shopping_item
    "appointment" -> R.string.audit_entity_appointment
    "directory_doctor" -> R.string.audit_entity_directory_doctor
    "directory_pharmacy" -> R.string.audit_entity_directory_pharmacy
    "directory_facility" -> R.string.audit_entity_directory_facility
    else -> null
}
