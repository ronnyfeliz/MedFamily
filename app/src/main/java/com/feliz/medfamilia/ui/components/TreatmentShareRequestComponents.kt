package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.TreatmentShareRequest
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.TreatmentSharePolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatRequestTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Sin fecha"
    return SimpleDateFormat("dd/MM/yyyy h:mm a", AppLocaleManager.activeLocale()).format(Date(millis))
}

fun shareRequestStatusLabel(status: String): String = when (status.uppercase(Locale.ROOT)) {
    "PENDING" -> "PENDIENTE"
    "APPROVED" -> "APROBADA"
    "REJECTED" -> "RECHAZADA"
    "CANCELLED" -> "CANCELADA"
    else -> status
}

@Composable
fun TreatmentShareRequestStatusChip(status: String) {
    val (label, tone, icon) = when (status.uppercase(Locale.ROOT)) {
        "PENDING" -> Triple(stringResource(R.string.tsr_status_pending), MedBadgeTone.WARNING, MedIcons.Schedule)
        "APPROVED" -> Triple(stringResource(R.string.tsr_status_approved), MedBadgeTone.SUCCESS, MedIcons.CheckCircle)
        "REJECTED" -> Triple(stringResource(R.string.tsr_status_rejected), MedBadgeTone.DANGER, MedIcons.Cancel)
        "CANCELLED" -> Triple(stringResource(R.string.tsr_status_cancelled), MedBadgeTone.NEUTRAL, MedIcons.Close)
        else -> Triple(status, MedBadgeTone.FAMILY, MedIcons.Info)
    }
    MedStatusBadge(
        label = label,
        icon = icon,
        tone = tone
    )
}

@Composable
fun TreatmentShareRejectReasonDialog(
    treatmentName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirmReject: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = { Text(stringResource(R.string.tsr_reject_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.tsr_reject_body_fmt, treatmentName),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 250) reason = it },
                    label = { Text(stringResource(R.string.tsr_reject_reason_label)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReject(reason.trim()) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
            ) { ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Block) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
        }
    )
}

@Composable
fun TreatmentShareRequestDetailDialog(
    request: TreatmentShareRequest,
    family: Family?,
    permCtx: EffectiveFamilyPermissionContext?,
    currentUid: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onCancelRequest: () -> Unit
) {
    val approveCheck = TreatmentSharePolicy.evaluateRequestResponsePermission(
        family = family,
        request = request,
        permCtx = permCtx,
        actorUid = currentUid,
        approve = true
    )
    val rejectCheck = TreatmentSharePolicy.evaluateRequestResponsePermission(
        family = family,
        request = request,
        permCtx = permCtx,
        actorUid = currentUid,
        approve = false
    )
    val canCancel = TreatmentSharePolicy.canCancelShareRequest(request, permCtx, currentUid)
    val isSelfRequestBlocked = request.status == "PENDING" &&
        request.requestedByUid == currentUid &&
        family?.allowSelfTreatmentShareApproval != true

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = request.treatmentName.ifBlank { stringResource(R.string.tcomp_lbl_treatment) },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TreatmentShareRequestStatusChip(request.status)
                }
                Text(
                    text = stringResource(R.string.tsr_target_family_fmt, request.targetFamilyName),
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RequestInfoRow(stringResource(R.string.tsr_lbl_patient), request.patientName.ifBlank { stringResource(R.string.common_unspecified) })
                RequestInfoRow(stringResource(R.string.tsr_lbl_requested_by), request.requestedByName.ifBlank { stringResource(R.string.chat_member_fallback) })
                RequestInfoRow(stringResource(R.string.tsr_lbl_requested_at), formatRequestTimestamp(request.createdAt))
                if (request.treatmentType.isNotBlank()) {
                    RequestInfoRow(stringResource(R.string.tsr_lbl_tr_type), request.treatmentType)
                }
                if (request.treatmentDescription.isNotBlank()) {
                    RequestInfoRow(stringResource(R.string.tcomp_lbl_desc), request.treatmentDescription)
                }
                if (request.responsibleProfessional.isNotBlank()) {
                    RequestInfoRow(stringResource(R.string.tcomp_lbl_prof), request.responsibleProfessional)
                }
                if (request.treatmentStartDate.isNotBlank() || request.treatmentEndDate.isNotBlank()) {
                    RequestInfoRow(
                        stringResource(R.string.tsr_lbl_tr_period),
                        "${request.treatmentStartDate.ifBlank { stringResource(R.string.tsr_no_start) }} → ${request.treatmentEndDate.ifBlank { stringResource(R.string.tsr_ongoing) }} (${request.treatmentEstado})"
                    )
                }
                if (request.medicationSharePlan.isNotEmpty()) {
                    Text(stringResource(R.string.tsr_meds_hdr), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    request.medicationSharePlan.forEach { item ->
                        val actionLabel = when (item.action) {
                            com.feliz.medfamilia.data.model.MedicationShareAction.CREATE_FAMILY_COPY.name ->
                                stringResource(R.string.tsr_plan_create_copy)
                            com.feliz.medfamilia.data.model.MedicationShareAction.KEEP_COMPATIBLE.name ->
                                stringResource(R.string.tsr_plan_keep)
                            else ->
                                stringResource(R.string.tsr_plan_link_fmt, item.targetInventoryName.ifBlank { item.medicationName })
                        }
                        Text("• ${item.medicationName}: $actionLabel", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (request.medicationSummaries.isNotEmpty()) {
                    Text(stringResource(R.string.tsr_meds_hdr), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    request.medicationSummaries.forEach { medLine ->
                        Text("• $medLine", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        stringResource(R.string.tsr_meds_inherit_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (request.note.isNotBlank()) {
                    RequestInfoRow(stringResource(R.string.tsr_lbl_note), request.note)
                }
                if (request.status == "APPROVED" || request.status == "REJECTED") {
                    HorizontalDivider()
                    RequestInfoRow(
                        stringResource(if (request.status == "APPROVED") R.string.tsr_lbl_approved_by else R.string.tsr_lbl_rejected_by),
                        request.reviewedByName.ifBlank { stringResource(R.string.fg_prof_admin) }
                    )
                    RequestInfoRow(stringResource(R.string.tsr_lbl_decision_at), formatRequestTimestamp(request.reviewedAt))
                    if (request.rejectionReason.isNotBlank()) {
                        RequestInfoRow(stringResource(R.string.tsr_reject_reason_label), request.rejectionReason)
                    }
                } else if (request.status == "CANCELLED") {
                    HorizontalDivider()
                    RequestInfoRow(stringResource(R.string.tsr_lbl_cancelled_by), request.cancelledByName.ifBlank { request.requestedByName })
                    RequestInfoRow(stringResource(R.string.tsr_lbl_cancelled_at), formatRequestTimestamp(request.cancelledAt))
                }

                if (isSelfRequestBlocked && (TreatmentSharePolicy.canApproveShareRequest(permCtx))) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.tsr_self_block_msg),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (request.status == "PENDING" && (approveCheck.isSuccess || rejectCheck.isSuccess || canCancel)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canCancel) {
                        TextButton(onClick = onCancelRequest, enabled = !busy) {
                            ActionButtonLabel(stringResource(R.string.tsr_cancel_req_upper), Icons.Default.Close, iconSize = 15.dp, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (rejectCheck.isSuccess) {
                        OutlinedButton(
                            onClick = onReject,
                            enabled = !busy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { ActionButtonLabel(stringResource(R.string.tsr_reject_upper), Icons.Default.Block) }
                    }
                    if (approveCheck.isSuccess) {
                        Button(onClick = onApprove, enabled = !busy) { ActionButtonLabel(stringResource(R.string.tsr_approve_upper), Icons.Default.Check) }
                    }
                }
            } else {
                TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) }
            }
        },
        dismissButton = {
            if (request.status == "PENDING" && (approveCheck.isSuccess || rejectCheck.isSuccess || canCancel)) {
                TextButton(onClick = onDismiss, enabled = !busy) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close) }
            }
        }
    )
}

@Composable
private fun RequestInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun TreatmentShareRequestsCenterDialog(
    requests: List<TreatmentShareRequest>,
    familiesMap: Map<String, Family>,
    permsMap: Map<String, EffectiveFamilyPermissionContext>,
    currentUid: String,
    busy: Boolean,
    onInspect: (TreatmentShareRequest) -> Unit,
    onApprove: (TreatmentShareRequest) -> Unit,
    onReject: (TreatmentShareRequest) -> Unit,
    onCancel: (TreatmentShareRequest) -> Unit,
    onDismiss: () -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val filtered = remember(requests, statusFilter) {
        if (statusFilter == "ALL") requests
        else requests.filter { it.status.equals(statusFilter, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 22.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.tsr_center_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.tsr_center_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val pendingReqCount = requests.count { it.status == "PENDING" }
                    listOf(
                        Triple("ALL", stringResource(R.string.tsr_filter_all), requests.size),
                        Triple("PENDING", stringResource(R.string.tsr_filter_pending), pendingReqCount),
                        Triple("APPROVED", stringResource(R.string.tsr_filter_approved), null),
                        Triple("REJECTED", stringResource(R.string.tsr_filter_rejected), null),
                        Triple("CANCELLED", stringResource(R.string.tsr_filter_cancelled), null)
                    ).forEach { (key, label, badgeCount) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = {
                                if (badgeCount != null) {
                                    LabelWithCounterBadge(
                                        label = label,
                                        count = badgeCount,
                                        tone = if (key == "PENDING") CounterBadgeTone.WARNING else CounterBadgeTone.PRIMARY,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true,
                                        textStyle = MaterialTheme.typography.labelSmall
                                    )
                                } else {
                                    Text(label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.tsr_empty), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.requestId }) { req ->
                            val fam = familiesMap[req.targetFamilyId]
                            val ctx = permsMap[req.targetFamilyId]
                            val canApprove = TreatmentSharePolicy.evaluateRequestResponsePermission(fam, req, ctx, currentUid, approve = true).isSuccess
                            val canReject = TreatmentSharePolicy.evaluateRequestResponsePermission(fam, req, ctx, currentUid, approve = false).isSuccess
                            val canCancel = TreatmentSharePolicy.canCancelShareRequest(req, ctx, currentUid)

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onInspect(req) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${req.treatmentName.ifBlank { stringResource(R.string.tcomp_lbl_treatment) }} → ${req.targetFamilyName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TreatmentShareRequestStatusChip(req.status)
                                    }
                                    Text(
                                        text = stringResource(
                                            R.string.tsr_row_patient_req_fmt,
                                            req.patientName.ifBlank { stringResource(R.string.tsr_not_indicated) },
                                            req.requestedByName.ifBlank { stringResource(R.string.chat_member_fallback) }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.tsr_row_requested_fmt, formatRequestTimestamp(req.createdAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (req.treatmentDescription.isNotBlank()) {
                                        Text(
                                            text = req.treatmentDescription,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (req.status == "APPROVED" || req.status == "REJECTED") {
                                        Text(
                                            text = stringResource(
                                                R.string.tsr_row_reviewed_fmt,
                                                stringResource(if (req.status == "APPROVED") R.string.tsr_word_approved_fem else R.string.tsr_word_rejected_fem),
                                                req.reviewedByName.ifBlank { stringResource(R.string.chat_role_admin) },
                                                formatRequestTimestamp(req.reviewedAt)
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TextButton(
                                            onClick = { onInspect(req) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.tsr_view_details_upper), style = MaterialTheme.typography.labelSmall)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        if (canCancel) {
                                            TextButton(
                                                onClick = { onCancel(req) },
                                                enabled = !busy,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (canReject) {
                                            OutlinedButton(
                                                onClick = { onReject(req) },
                                                enabled = !busy,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                ActionButtonLabel(stringResource(R.string.tsr_reject_upper), Icons.Default.Block, iconSize = 14.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (canApprove) {
                                            Button(
                                                onClick = { onApprove(req) },
                                                enabled = !busy,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.tsr_approve_upper), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
