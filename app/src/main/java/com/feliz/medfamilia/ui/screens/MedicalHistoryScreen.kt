package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MedicalInformation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.CompletedTreatmentRecord
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedicalExportSheetDialog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.ExportPermissionGuard
import com.feliz.medfamilia.util.MedicalExportKind
import com.feliz.medfamilia.util.MedicalHistoryExportScope
import com.feliz.medfamilia.util.PatientTherapyConsolidationEngine
import com.feliz.medfamilia.util.PatientTreatmentLinkType
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import com.feliz.medfamilia.util.TreatmentPatientAssociationHelper
import com.feliz.medfamilia.util.TreatmentPolicies

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalHistoryScreen(
    initialPatientId: String? = null,
    onBack: () -> Unit,
    onOpenTreatmentDetail: (String) -> Unit = {},
    onCreateTreatmentForPatient: (String) -> Unit = {},
    onOpenTherapyDetail: (String) -> Unit = {},
    onCreateTherapyForPatient: (String) -> Unit = {},
    onOpenPatientTherapyAgenda: (String) -> Unit = {},
    onOpenPatientTherapyReport: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val therapyRepo = remember { TherapyRepository() }

    var patients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var selectedPatient by remember { mutableStateOf<Patient?>(null) }
    var patientTreatments by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var allTherapies by remember { mutableStateOf<List<Therapy>>(emptyList()) }
    var sessionsByTherapy by remember { mutableStateOf<Map<String, List<TherapySession>>>(emptyMap()) }
    var paymentsByTherapy by remember { mutableStateOf<Map<String, List<TherapyPayment>>>(emptyMap()) }
    var permsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var currentUserId by remember { mutableStateOf("") }
    var accessibleTreatmentsAll by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        currentUserId = repository.getCurrentUserId().orEmpty()
        val allAuth = repository.getAuthorizedPatientsForUser(includeArchived = true)
        val list = allAuth.filter { p -> !p.archivado || p.patientId == initialPatientId }
        patients = list
        selectedPatient = list.firstOrNull { it.patientId == initialPatientId } ?: list.firstOrNull()
        permsMap = runCatching { repository.getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
        accessibleTreatmentsAll = runCatching { repository.getAllTreatments() }.getOrDefault(emptyList())
        val accessibleTherapies = runCatching { therapyRepo.getAccessibleTherapies(includeArchived = true) }.getOrDefault(emptyList())
        allTherapies = accessibleTherapies
        if (accessibleTherapies.isNotEmpty()) {
            val sess = runCatching { therapyRepo.getAllAccessibleSessionsPaged(accessibleTherapies) }.getOrDefault(emptyList())
            val pay = runCatching { therapyRepo.getPaymentsForTherapiesPaged(accessibleTherapies) }.getOrDefault(emptyList())
            sessionsByTherapy = sess.groupBy { it.therapyId }
            paymentsByTherapy = pay.groupBy { it.therapyId }
        }
        isLoading = false
    }

    LaunchedEffect(selectedPatient?.patientId) {
        val p = selectedPatient
        patientTreatments = if (p != null) {
            repository.getAllTreatmentsIncludingCompletedForPatient(p.patientId, p.nombre)
        } else {
            emptyList()
        }
    }

    val exportablePatients = remember(patients, permsMap, currentUserId) {
        ExportPermissionGuard.filterAuthorizedPatients(patients, permsMap, currentUserId)
    }
    val exportableTreatments = remember(patientTreatments, accessibleTreatmentsAll, permsMap, currentUserId) {
        ExportPermissionGuard.filterAuthorizedTreatments(
            treatments = (patientTreatments + accessibleTreatmentsAll).distinctBy { it.treatmentId },
            permsMap = permsMap,
            currentUid = currentUserId
        )
    }
    val canExportCurrent = selectedPatient?.let {
        ExportPermissionGuard.canExportPatientHistory(it, permsMap, currentUserId)
    } == true || exportablePatients.isNotEmpty()

    if (showExportDialog) {
        MedicalExportSheetDialog(
            kind = MedicalExportKind.MEDICAL_HISTORY,
            availablePatients = exportablePatients,
            availableTreatments = exportableTreatments,
            initialPatientId = selectedPatient?.patientId.orEmpty(),
            initialTreatmentId = patientTreatments.firstOrNull()?.treatmentId.orEmpty(),
            initialHistoryScope = MedicalHistoryExportScope.FULL_PATIENT,
            onDismiss = { showExportDialog = false }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.mhist_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        if (!isLoading && canExportCurrent && exportablePatients.isNotEmpty()) {
                            IconButton(onClick = {
                                SoundManager.playClick(context)
                                showExportDialog = true
                            }) {
                                Icon(Icons.Default.FileDownload, contentDescription = stringResource(R.string.mhist_export_desc))
                            }
                        }
                        ContextualHelpIcon(topic = HelpTopic.MEDICAL_HISTORY)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isLoading) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (patients.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.MedicalInformation, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.mhist_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.mhist_empty_sub), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Text(stringResource(R.string.mhist_select_patient), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        patients.forEach { p ->
                            FilterChip(
                                selected = selectedPatient?.patientId == p.patientId,
                                onClick = { selectedPatient = p },
                                label = {
                                    Text(if (p.archivado) stringResource(R.string.mhist_archived_suffix, p.nombre) else p.nombre)
                                }
                            )
                        }
                    }

                    selectedPatient?.let { patient ->
                        val age = calculateAgeOrNull(patient.fechaNacimiento)
                        val relLabel = if (patient.parentesco == "Otro" && patient.parentescoOtro.isNotBlank()) {
                            patient.parentescoOtro
                        } else {
                            patientRelationshipLabel(patient.parentesco)
                        }
                        val ageSuffix = if (age != null) pluralStringResource(R.plurals.pat_age_suffix, age, age) else ""
                        val bloodSuffix = if (patient.grupoSanguineo.isNotBlank()) stringResource(R.string.mhist_blood_suffix, patient.grupoSanguineo) else ""
                        Card(
                            shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(patient.nombre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "$relLabel$ageSuffix$bloodSuffix",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                if (ExportPermissionGuard.canExportPatientHistory(patient, permsMap, currentUserId)) {
                                    OutlinedButton(
                                        onClick = {
                                            SoundManager.playClick(context)
                                            showExportDialog = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.mhist_export_btn), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        HistorySectionCard(stringResource(R.string.mhist_sec_personal)) {
                            if (patient.fechaNacimiento.isNotBlank()) HistoryRow(stringResource(R.string.mhist_row_birth), patient.fechaNacimiento)
                            if (patient.grupoSanguineo.isNotBlank()) HistoryRow(stringResource(R.string.mhist_row_blood), patient.grupoSanguineo)
                            if (patient.telefono.isNotBlank()) HistoryRow(stringResource(R.string.mhist_row_phone), patient.telefono)
                            if (patient.email.isNotBlank()) HistoryRow(stringResource(R.string.mhist_row_email), patient.email)
                        }

                        if (patient.alergias.isNotBlank()) {
                            HistorySectionCard(stringResource(R.string.pat_field_allergies)) {
                                Text(patient.alergias, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        if (patient.condicionesMedicas.isNotBlank()) {
                            HistorySectionCard(stringResource(R.string.mhist_sec_conditions)) {
                                Text(patient.condicionesMedicas, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        if (patient.observaciones.isNotBlank()) {
                            HistorySectionCard(stringResource(R.string.pat_field_notes)) {
                                Text(patient.observaciones, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        // PANEL GENERAL DE TERAPIAS Y ESTADÍSTICAS CONSOLIDADAS DEL PACIENTE
                        val panelBundle = remember(patient.patientId, patient.nombre, allTherapies, sessionsByTherapy, paymentsByTherapy, permsMap) {
                            PatientTherapyConsolidationEngine.buildPatientPanelAndStats(
                                patientId = patient.patientId,
                                patientName = patient.nombre,
                                therapies = allTherapies,
                                sessionsByTherapy = sessionsByTherapy,
                                paymentsByTherapy = paymentsByTherapy,
                                canViewCostFor = { th ->
                                    if (th.familyId.isBlank() && th.sharedWithFamilyIds.isEmpty()) true
                                    else {
                                        val ctx = permsMap[th.familyId]
                                            ?: th.sharedWithFamilyIds.firstNotNullOfOrNull { permsMap[it] }
                                        ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyViewCosts))
                                    }
                                }
                            )
                        }
                        val canCreateTherapyForThisPatient = remember(patient.familyId, permsMap) {
                            if (patient.familyId.isBlank()) true
                            else {
                                val ctx = permsMap[patient.familyId]
                                ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyCreate))
                            }
                        }
                        val pStats = panelBundle.stats

                        HistorySectionCard(title = stringResource(R.string.mhist_sec_therapy_panel), count = panelBundle.cards.size, badgeTone = CounterBadgeTone.TEAL) {
                            // Consolidated stats grid
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TherapyAccentTeal.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        stringResource(R.string.mhist_stats_header),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = TherapyAccentTeal
                                    )
                                    val activeText = pluralStringResource(R.plurals.mhist_active_fem_n, pStats.activeTherapiesCount, pStats.activeTherapiesCount)
                                    val finishedText = pluralStringResource(R.plurals.mhist_finished_fem_n, pStats.finishedTherapiesCount, pStats.finishedTherapiesCount)
                                    HistoryRow(stringResource(R.string.mhist_row_active_finished), "$activeText · $finishedText")
                                    if (pStats.pausedTherapiesCount > 0 || pStats.cancelledTherapiesCount > 0) {
                                        val pausedText = pluralStringResource(R.plurals.mhist_paused_fem_n, pStats.pausedTherapiesCount, pStats.pausedTherapiesCount)
                                        val cancelledText = pluralStringResource(R.plurals.mhist_cancelled_fem_n, pStats.cancelledTherapiesCount, pStats.cancelledTherapiesCount)
                                        HistoryRow(stringResource(R.string.mhist_row_paused_cancelled), "$pausedText · $cancelledText")
                                    }
                                    HistoryRow(stringResource(R.string.mhist_row_scheduled_sessions), "${pStats.totalScheduledSessions}")
                                    HistoryRow(
                                        stringResource(R.string.mhist_row_completed_not),
                                        stringResource(R.string.mhist_row_completed_not_val, pStats.totalCompletedSessions, pStats.totalNotCompletedSessions)
                                    )
                                    HistoryRow(stringResource(R.string.mhist_row_overall_compliance), pStats.overallComplianceLabel)
                                    LinearProgressIndicator(
                                        progress = { (pStats.overallCompliancePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                        color = if (pStats.overallCompliancePercent >= 99.9) TherapySuccessGreen else TherapyAccentTeal,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    if (pStats.canViewAnyCosts) {
                                        if (pStats.currencyTotals.isEmpty()) {
                                            HistoryRow(stringResource(R.string.mhist_row_total_investment), stringResource(R.string.mhist_free_zero))
                                        } else {
                                            pStats.currencyTotals.forEach { ct ->
                                                val prefix = if (pStats.currencyTotals.size > 1) " (${ct.currency})" else ""
                                                HistoryRow(stringResource(R.string.mhist_row_total_inv_prefix, prefix), TherapyEngine.formatMoney(ct.currency, ct.totalInvestment))
                                                HistoryRow(stringResource(R.string.mhist_row_total_paid_prefix, prefix), TherapyEngine.formatMoney(ct.currency, ct.totalPaid))
                                                HistoryRow(stringResource(R.string.mhist_row_total_pending_prefix, prefix), TherapyEngine.formatMoney(ct.currency, ct.totalPending))
                                            }
                                        }
                                    }
                                    if (pStats.conflictCount > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = TherapyAmber.copy(alpha = 0.16f),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                SoundManager.playClick(context)
                                                onOpenPatientTherapyAgenda(patient.patientId)
                                            }
                                        ) {
                                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.Warning, contentDescription = null, tint = TherapyAmber, modifier = Modifier.size(16.dp))
                                                Text(
                                                    pluralStringResource(R.plurals.mhist_conflicts_banner, pStats.conflictCount, pStats.conflictCount),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TherapyAmber,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Quick patient multi-therapy actions
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (canCreateTherapyForThisPatient) {
                                    Button(
                                        onClick = { SoundManager.playClick(context); onCreateTherapyForPatient(patient.patientId) },
                                        colors = therapyAccentButtonColors(),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.mhist_new_therapy), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { SoundManager.playClick(context); onOpenPatientTherapyAgenda(patient.patientId) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.mhist_general_agenda), style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { SoundManager.playClick(context); onOpenPatientTherapyReport(patient.patientId) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.mhist_general_report), style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            if (panelBundle.cards.isEmpty()) {
                                Text(
                                    stringResource(R.string.mhist_no_therapies),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                panelBundle.cards.forEach { card ->
                                    val stColor = when (card.status) {
                                        TherapyStatus.ACTIVE -> TherapyAccentTeal
                                        TherapyStatus.PAUSED -> TherapyAmber
                                        TherapyStatus.FINISHED -> TherapySuccessGreen
                                        TherapyStatus.CANCELLED -> TherapyDangerRed
                                    }
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, stColor.copy(alpha = 0.3f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                SoundManager.playClick(context)
                                                onOpenTherapyDetail(card.therapy.therapyId)
                                            }
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = stColor, modifier = Modifier.size(18.dp))
                                                    Text(
                                                        card.therapyName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Surface(shape = RoundedCornerShape(8.dp), color = stColor.copy(alpha = 0.14f)) {
                                                    Text(
                                                        stringResource(therapyStatusLabelRes(card.status)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = stColor,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                stringResource(R.string.mhist_professional_line, card.professionalDisplay),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                stringResource(R.string.mhist_next_session_line, card.nextSessionLabel),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TherapyAccentTeal,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    stringResource(R.string.mhist_done_pending_line, card.completedCount, card.pendingCount),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    card.progressLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = stColor
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { (card.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                                color = stColor,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                            )
                                            if (card.canViewCosts) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        stringResource(R.string.mhist_total_cost_line, TherapyEngine.formatMoney(card.currency, card.totalCost)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        stringResource(R.string.mhist_pending_bal_line, TherapyEngine.formatMoney(card.currency, card.pendingBalance)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (card.pendingBalance > 0.01) TherapyAmber else TherapySuccessGreen
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val matchedTreatments = remember(patientTreatments, patient) {
                            TreatmentPatientAssociationHelper.filterAndDeduplicateTreatmentsForPatient(patientTreatments, patient)
                        }
                        val treatmentLinkMap = remember(matchedTreatments) {
                            matchedTreatments.associate { (t, linkType) -> t.treatmentId to linkType }
                        }
                        val existingTreatmentsById = remember(matchedTreatments) {
                            matchedTreatments.associate { (t, _) -> t.treatmentId to t }
                        }
                        val canCreateTreatmentForThisPatient = remember(patient.familyId, permsMap) {
                            if (patient.familyId.isBlank()) true
                            else {
                                val ctx = permsMap[patient.familyId]
                                ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.treatCreate && ctx.permissions.treatLinkToFamily))
                            }
                        }

                        val completedFromTreatments = matchedTreatments
                            .map { it.first }
                            .filter { TreatmentPolicies.isCompleted(it) }
                            .map { t ->
                                CompletedTreatmentRecord(
                                    treatmentId = t.treatmentId,
                                    treatmentName = t.nombre,
                                    treatmentType = t.tipoTratamiento,
                                    description = t.notas,
                                    startDate = t.fechaInicio,
                                    completedDate = t.completedDate.ifBlank { t.fechaFin },
                                    completedTime = t.completedTime,
                                    completedAt = t.completedAt,
                                    durationText = t.completionDurationText,
                                    totalSessions = t.completionTotalSessions,
                                    completedSessions = t.completionCompletedSessions,
                                    completionPercentage = t.completionPercentage.takeIf { it > 0 } ?: 100,
                                    responsibleProfessional = t.responsibleProfessional,
                                    completedByUid = t.completedByUid,
                                    completedByName = t.completedByName
                                )
                            }
                        val completedRecords = (patient.completedTreatments + completedFromTreatments)
                            .distinctBy { it.treatmentId }
                            .sortedByDescending { it.completedAt }

                        val activeOrOtherTreatments = matchedTreatments.filter { (t, _) -> !TreatmentPolicies.isCompleted(t) }
                        HistorySectionCard(
                            title = stringResource(R.string.mhist_sec_associated_tr),
                            count = activeOrOtherTreatments.size,
                            badgeTone = CounterBadgeTone.PRIMARY
                        ) {
                            if (canCreateTreatmentForThisPatient && !patient.archivado) {
                                Button(
                                    onClick = {
                                        SoundManager.playClick(context)
                                        onCreateTreatmentForPatient(patient.patientId)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.mhist_new_treatment), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (activeOrOtherTreatments.isEmpty()) {
                                Text(
                                    stringResource(R.string.mhist_no_active_tr),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                activeOrOtherTreatments.forEachIndexed { idx, (t, linkType) ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                SoundManager.playClick(context)
                                                onOpenTreatmentDetail(t.treatmentId)
                                            }
                                            .padding(vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                t.nombre.ifBlank { stringResource(R.string.tr_home_default_title) },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            MedStatusBadge(
                                                label = stringResource(if (linkType == PatientTreatmentLinkType.LINKED_BY_ID) R.string.mhist_badge_linked else R.string.mhist_badge_by_name),
                                                icon = if (linkType == PatientTreatmentLinkType.LINKED_BY_ID) Icons.Default.VerifiedUser else Icons.Default.Edit,
                                                tone = if (linkType == PatientTreatmentLinkType.LINKED_BY_ID) MedBadgeTone.SUCCESS else MedBadgeTone.NEUTRAL
                                            )
                                        }
                                        Text(
                                            buildList {
                                                add(AppLocaleManager.localizedStatusLabel(context, t.estado))
                                                if (t.fechaInicio.isNotBlank()) add(stringResource(R.string.mhist_start_prefix, DateTimeUtils.formatDateDisplay(t.fechaInicio)))
                                                if (t.archived) add(stringResource(R.string.status_archived))
                                            }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (idx < activeOrOtherTreatments.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    }
                                }
                            }
                        }

                        HistorySectionCard(title = stringResource(R.string.mhist_sec_completed_tr), count = completedRecords.size, badgeTone = CounterBadgeTone.CHAT) {
                            if (completedRecords.isEmpty()) {
                                Text(
                                    stringResource(R.string.mhist_no_completed_tr),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                completedRecords.forEachIndexed { idx, rec ->
                                    val canOpenCompleted = existingTreatmentsById.containsKey(rec.treatmentId)
                                    val completedLinkType = treatmentLinkMap[rec.treatmentId]
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (canOpenCompleted) {
                                                    Modifier.clickable {
                                                        SoundManager.playClick(context)
                                                        onOpenTreatmentDetail(rec.treatmentId)
                                                    }
                                                } else Modifier
                                            )
                                            .padding(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    MedIcons.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MedTheme.colors.success,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    rec.treatmentName.ifBlank { stringResource(R.string.tr_home_default_title) },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            MedStatusBadge(
                                                label = stringResource(R.string.mhist_completed_badge, rec.completionPercentage),
                                                icon = MedIcons.CheckCircle,
                                                tone = MedBadgeTone.SUCCESS
                                            )
                                        }
                                        if (completedLinkType != null) {
                                            MedStatusBadge(
                                                label = stringResource(if (completedLinkType == PatientTreatmentLinkType.LINKED_BY_ID) R.string.mhist_badge_linked else R.string.mhist_badge_by_name_manual),
                                                icon = if (completedLinkType == PatientTreatmentLinkType.LINKED_BY_ID) Icons.Default.VerifiedUser else Icons.Default.Edit,
                                                tone = if (completedLinkType == PatientTreatmentLinkType.LINKED_BY_ID) MedBadgeTone.INFO else MedBadgeTone.NEUTRAL
                                            )
                                        }
                                        if (rec.description.isNotBlank()) {
                                            Text(rec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        HistoryRow(stringResource(R.string.mhist_row_start), rec.startDate.takeIf { it.isNotBlank() }?.let { DateTimeUtils.formatDateDisplay(it) } ?: "—")
                                        HistoryRow(
                                            stringResource(R.string.mhist_row_end),
                                            buildString {
                                                append(rec.completedDate.takeIf { it.isNotBlank() }?.let { DateTimeUtils.formatDateDisplay(it) } ?: "—")
                                                if (rec.completedTime.isNotBlank()) append(" · ${rec.completedTime}")
                                            }
                                        )
                                        if (rec.durationText.isNotBlank()) {
                                            HistoryRow(stringResource(R.string.mhist_row_duration), rec.durationText)
                                        }
                                        if (rec.totalSessions > 0) {
                                            HistoryRow(stringResource(R.string.mhist_row_sessions), stringResource(R.string.mhist_sessions_val, rec.completedSessions, rec.totalSessions))
                                        }
                                        if (rec.responsibleProfessional.isNotBlank()) {
                                            HistoryRow(stringResource(R.string.mhist_row_responsible), rec.responsibleProfessional)
                                        }
                                        if (idx < completedRecords.lastIndex) {
                                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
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

@Composable
private fun HistorySectionCard(
    title: String,
    count: Int? = null,
    badgeTone: CounterBadgeTone = CounterBadgeTone.PRIMARY,
    content: @Composable ColumnScope.() -> Unit
) {
    if (count != null) {
        LabelWithCounterBadge(
            label = title,
            count = count,
            tone = badgeTone,
            size = CounterBadgeSize.STANDARD,
            showZero = true,
            textStyle = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textColor = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            fillTextWeight = true,
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun HistoryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
