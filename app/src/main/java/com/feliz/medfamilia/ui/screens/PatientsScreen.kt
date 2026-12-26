package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.MedicalExportSheetDialog
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ExportPermissionGuard
import com.feliz.medfamilia.util.MedicalExportKind
import com.feliz.medfamilia.util.PatientTherapyConsolidationEngine
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import com.feliz.medfamilia.util.TreatmentExportScope
import com.feliz.medfamilia.util.TreatmentPatientAssociationHelper
import com.feliz.medfamilia.util.TreatmentPolicies
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PatientsScreen(
    onBack: () -> Unit,
    onOpenMedicalHistory: (String) -> Unit = {},
    onOpenPatientTherapyAgenda: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val therapyRepo = remember { TherapyRepository() }
    val scope = rememberCoroutineScope()

    var patients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var accessibleTreatments by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var accessibleTherapies by remember { mutableStateOf<List<Therapy>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showArchived by remember { mutableStateOf(false) }
    var editingPatient by remember { mutableStateOf<Patient?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var patientToDelete by remember { mutableStateOf<Patient?>(null) }
    var permsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var currentUserId by remember { mutableStateOf("") }
    var exportTreatmentsTargetPatient by remember { mutableStateOf<Patient?>(null) }

    fun canViewPatient(patient: Patient): Boolean {
        if (patient.familyId.isBlank()) return true
        val ctx = permsMap[patient.familyId] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.patientsView)
    }

    fun canManagePatient(patient: Patient): Boolean {
        if (patient.familyId.isBlank()) return true
        val ctx = permsMap[patient.familyId] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.patientsManage)
    }

    fun reload() {
        scope.launch {
            isLoading = true
            currentUserId = repository.getCurrentUserId().orEmpty()
            permsMap = repository.getAllMyFamilyPermissions()
            patients = repository.getAuthorizedPatientsForUser(includeArchived = true)
            accessibleTreatments = runCatching { repository.getAllTreatments() }.getOrDefault(emptyList())
            accessibleTherapies = runCatching { therapyRepo.getAccessibleTherapies() }.getOrDefault(emptyList())
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    if (showCreateDialog || editingPatient != null) {
        PatientFormDialog(
            initial = editingPatient,
            onDismiss = {
                showCreateDialog = false
                editingPatient = null
            },
            onSave = { patient ->
                scope.launch {
                    val res = repository.savePatientProfile(patient)
                    if (res.isSuccess) {
                        Toast.makeText(context, context.getString(R.string.pat_saved_toast), Toast.LENGTH_SHORT).show()
                        showCreateDialog = false
                        editingPatient = null
                        reload()
                    } else {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.pat_save_error),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (patientToDelete != null) {
        val target = patientToDelete!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.pat_delete_title),
            itemDescription = target.nombre,
            message = stringResource(R.string.pat_delete_msg),
            consequences = stringResource(R.string.pat_delete_consequences),
            confirmLabel = stringResource(R.string.action_confirm_upper),
            onConfirm = {
                SoundManager.playClick(context)
                scope.launch {
                    val res = repository.deletePatient(target.patientId)
                    patientToDelete = null
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.pat_delete_perm_error),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    reload()
                }
            },
            onDismiss = { patientToDelete = null }
        )
    }

    exportTreatmentsTargetPatient?.let { targetPat ->
        val patAuthTreatments = remember(accessibleTreatments, targetPat, permsMap, currentUserId) {
            val matched = TreatmentPatientAssociationHelper
                .filterAndDeduplicateTreatmentsForPatient(accessibleTreatments, targetPat)
                .map { it.first }
            ExportPermissionGuard.filterAuthorizedTreatments(matched, permsMap, currentUserId)
        }
        val authPatients = remember(patients, permsMap, currentUserId) {
            ExportPermissionGuard.filterAuthorizedPatients(patients, permsMap, currentUserId)
        }
        MedicalExportSheetDialog(
            kind = MedicalExportKind.TREATMENTS,
            availablePatients = authPatients.ifEmpty { listOf(targetPat) },
            availableTreatments = patAuthTreatments,
            initialPatientId = targetPat.patientId,
            initialTreatmentId = patAuthTreatments.firstOrNull()?.treatmentId.orEmpty(),
            initialTreatmentScope = TreatmentExportScope.BY_PATIENT,
            onDismiss = { exportTreatmentsTargetPatient = null }
        )
    }

    val displayed = patients.filter { it.archivado == showArchived && canViewPatient(it) }

    MedScaffold(
        title = stringResource(R.string.nav_patients),
        subtitle = if (showArchived) {
            stringResource(R.string.pat_archived_subtitle)
        } else {
            pluralStringResource(R.plurals.pat_active_count, displayed.size, displayed.size)
        },
        helpTopic = HelpTopic.PATIENTS,
        onBack = {
            SoundManager.playClick(context)
            onBack()
        },
        actions = {
            MedTextButton(
                text = stringResource(if (showArchived) R.string.tr_list_view_active else R.string.tr_list_archived_chip),
                icon = if (showArchived) MedIcons.Visibility else MedIcons.Archive,
                onClick = { showArchived = !showArchived }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    SoundManager.playClick(context)
                    showCreateDialog = true
                },
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(MedIcons.PersonAdd, contentDescription = stringResource(R.string.pat_add_desc))
            }
        }
    ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isLoading) {
                    MedLoadingState(
                        message = stringResource(R.string.pat_loading),
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                } else if (displayed.isEmpty()) {
                    MedEmptyState(
                        icon = MedIcons.Family,
                        title = stringResource(if (showArchived) R.string.pat_empty_archived else R.string.pat_empty_active),
                        subtitle = stringResource(R.string.pat_empty_sub),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    displayed.forEach { patient ->
                        val age = calculateAgeOrNull(patient.fechaNacimiento)
                        val relLabel = if (patient.parentesco == "Otro" && patient.parentescoOtro.isNotBlank()) {
                            patient.parentescoOtro
                        } else {
                            patientRelationshipLabel(patient.parentesco)
                        }
                        val ageSuffix = if (age != null) pluralStringResource(R.plurals.pat_age_suffix, age, age) else ""
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MedTheme.colors.cardBorder),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(patient.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = buildString {
                                                append(relLabel)
                                                append(ageSuffix)
                                                if (patient.grupoSanguineo.isNotBlank()) append(" • ${patient.grupoSanguineo}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (patient.alergias.isNotBlank()) {
                                    Text(stringResource(R.string.pat_allergies_line, patient.alergias), style = MaterialTheme.typography.bodySmall)
                                }
                                val patTreatments = TreatmentPatientAssociationHelper
                                    .filterAndDeduplicateTreatmentsForPatient(accessibleTreatments, patient)
                                if (patTreatments.isNotEmpty()) {
                                    val actTreatCnt = patTreatments.count { (tr, _) ->
                                        !TreatmentPolicies.isFinalized(tr) && !TreatmentPolicies.isCompleted(tr) && tr.estado == "Activo"
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                            label = stringResource(R.string.home_stat_treatments),
                                            count = patTreatments.size,
                                            tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.PRIMARY,
                                            size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.labelSmall,
                                            textColor = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                            label = stringResource(R.string.home_stat_active),
                                            count = actTreatCnt,
                                            tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.CHAT,
                                            size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.labelSmall,
                                            textColor = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                val patTherapies = accessibleTherapies.filter { th ->
                                    PatientTherapyConsolidationEngine.matchesPatient(th.patientId, th.patientName, patient.patientId, patient.nombre)
                                }
                                if (patTherapies.isNotEmpty()) {
                                    val actCnt = patTherapies.count { TherapyEngine.parseTherapyStatus(it.status) == TherapyStatus.ACTIVE }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                            label = stringResource(R.string.pat_therapies_label),
                                            count = patTherapies.size,
                                            tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.PRIMARY,
                                            size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.labelSmall,
                                            textColor = TherapyAccentTeal,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                            label = stringResource(R.string.pat_active_fem_label),
                                            count = actCnt,
                                            tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.TEAL,
                                            size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                            showZero = true,
                                            textStyle = MaterialTheme.typography.labelSmall,
                                            textColor = TherapyAccentTeal,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (patTherapies.isNotEmpty()) {
                                        TextButton(
                                            onClick = { onOpenPatientTherapyAgenda(patient.patientId) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.pat_action_schedule), Icons.Default.CalendarMonth, iconSize = 15.dp, spacing = 4.dp)
                                        }
                                    }
                                    TextButton(
                                        onClick = { onOpenMedicalHistory(patient.patientId) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        ActionButtonLabel(stringResource(R.string.pat_action_profile_history), Icons.Default.History, iconSize = 15.dp, spacing = 4.dp)
                                    }
                                    val canExportPatTreatments = patTreatments.any { (tr, _) ->
                                        ExportPermissionGuard.canExportTreatment(tr, permsMap, currentUserId)
                                    }
                                    if (canExportPatTreatments) {
                                        TextButton(
                                            onClick = {
                                                SoundManager.playClick(context)
                                                exportTreatmentsTargetPatient = patient
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.pat_action_export_treatment), Icons.Default.FileDownload, iconSize = 15.dp, spacing = 4.dp)
                                        }
                                    }
                                    if (canManagePatient(patient)) {
                                        TextButton(
                                            onClick = { editingPatient = patient },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(stringResource(R.string.pat_action_edit), Icons.Default.Edit, iconSize = 15.dp, spacing = 4.dp)
                                        }
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = repository.setPatientArchived(patient.patientId, !patient.archivado)
                                                    if (res.isFailure) {
                                                        Toast.makeText(
                                                            context,
                                                            res.exceptionOrNull()?.message ?: context.getString(R.string.pat_archive_perm_error),
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                    reload()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(
                                                text = stringResource(if (patient.archivado) R.string.d3_action_restore else R.string.pat_action_archive),
                                                icon = if (patient.archivado) Icons.Default.Unarchive else Icons.Default.Archive,
                                                iconSize = 15.dp,
                                                spacing = 4.dp
                                            )
                                        }
                                        TextButton(
                                            onClick = { patientToDelete = patient },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            ActionButtonLabel(
                                                text = stringResource(R.string.action_delete),
                                                icon = Icons.Default.DeleteOutline,
                                                iconSize = 15.dp,
                                                spacing = 4.dp,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(72.dp))
            }
    }
}

@Composable
private fun PatientFormDialog(
    initial: Patient?,
    onDismiss: () -> Unit,
    onSave: (Patient) -> Unit
) {
    val context = LocalContext.current
    var nombre by remember { mutableStateOf(initial?.nombre ?: "") }
    var fechaNacimiento by remember { mutableStateOf(initial?.fechaNacimiento ?: "") }
    var parentesco by remember { mutableStateOf(initial?.parentesco ?: "Familiar") }
    var parentescoOtro by remember { mutableStateOf(initial?.parentescoOtro ?: "") }
    var grupoSanguineo by remember { mutableStateOf(initial?.grupoSanguineo ?: "") }
    var alergias by remember { mutableStateOf(initial?.alergias ?: "") }
    var condiciones by remember { mutableStateOf(initial?.condicionesMedicas ?: "") }
    var observaciones by remember { mutableStateOf(initial?.observaciones ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    // Canonical Spanish values persisted in Firestore; UI displays localized labels only.
    val relationships = listOf(
        "Yo mismo", "Hijo/a", "Padre", "Madre", "Esposo/a",
        "Hermano/a", "Abuelo/a", "Familiar", "Persona bajo mi cuidado", "Otro"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.pat_new_title else R.string.pat_edit_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { if (it.length <= 100) nombre = it },
                    label = { Text(stringResource(R.string.pat_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                com.feliz.medfamilia.ui.components.MedDateSelectorField(
                    label = stringResource(R.string.pat_field_birth),
                    isoDate = fechaNacimiento,
                    onDateSelected = { fechaNacimiento = it },
                    maxIsoDate = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                    allowClear = true,
                    placeholder = stringResource(R.string.action_select_date),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.pat_field_relationship_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                relationships.chunked(2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowItems.forEach { rel ->
                            FilterChip(
                                selected = parentesco == rel,
                                onClick = { parentesco = rel },
                                label = { Text(patientRelationshipLabel(rel), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                if (parentesco == "Otro") {
                    OutlinedTextField(
                        value = parentescoOtro,
                        onValueChange = { parentescoOtro = it },
                        label = { Text(stringResource(R.string.pat_field_relationship_other)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = grupoSanguineo,
                    onValueChange = { if (it.length <= 10) grupoSanguineo = it },
                    label = { Text(stringResource(R.string.pat_field_blood)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = alergias,
                    onValueChange = { if (it.length <= 300) alergias = it },
                    label = { Text(stringResource(R.string.pat_field_allergies)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = condiciones,
                    onValueChange = { if (it.length <= 300) condiciones = it },
                    label = { Text(stringResource(R.string.pat_field_conditions)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = observaciones,
                    onValueChange = { if (it.length <= 500) observaciones = it },
                    label = { Text(stringResource(R.string.pat_field_notes)) },
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            MedPrimaryButton(
                text = stringResource(R.string.d3_action_save),
                icon = MedIcons.Save,
                onClick = {
                    if (nombre.trim().length < 2) {
                        error = context.getString(R.string.pat_error_name_min)
                        return@MedPrimaryButton
                    }
                    onSave(
                        (initial ?: Patient()).copy(
                            nombre = nombre.trim(),
                            fechaNacimiento = fechaNacimiento.trim(),
                            parentesco = parentesco,
                            parentescoOtro = parentescoOtro.trim(),
                            grupoSanguineo = grupoSanguineo.trim(),
                            alergias = alergias.trim(),
                            condicionesMedicas = condiciones.trim(),
                            observaciones = observaciones.trim()
                        )
                    )
                }
            )
        },
        dismissButton = {
            MedTextButton(text = stringResource(R.string.action_cancel), icon = MedIcons.Close, onClick = onDismiss)
        }
    )
}

@Composable
internal fun patientRelationshipLabel(canonical: String): String {
    val resId = when (canonical) {
        "Yo mismo" -> R.string.pat_rel_self
        "Hijo/a" -> R.string.pat_rel_child
        "Padre" -> R.string.pat_rel_father
        "Madre" -> R.string.pat_rel_mother
        "Esposo/a" -> R.string.pat_rel_spouse
        "Hermano/a" -> R.string.pat_rel_sibling
        "Abuelo/a" -> R.string.pat_rel_grandparent
        "Familiar" -> R.string.pat_rel_family
        "Persona bajo mi cuidado" -> R.string.pat_rel_care
        "Otro" -> R.string.pat_rel_other
        else -> null
    }
    return if (resId != null) stringResource(resId) else canonical
}

internal fun calculateAgeOrNull(isoDate: String): Int? {
    val norm = com.feliz.medfamilia.util.DateTimeUtils.parseFlexibleIsoDate(isoDate) ?: return null
    return runCatching {
        val birth = LocalDate.parse(norm)
        Period.between(birth, LocalDate.now()).years.takeIf { it >= 0 }
    }.getOrNull()
}
