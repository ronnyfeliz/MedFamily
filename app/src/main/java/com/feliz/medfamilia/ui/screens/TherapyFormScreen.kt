package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModel
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.PatientTherapyConsolidationEngine
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TherapyFormScreen(
    therapyId: String? = null,
    initialPatientId: String = "",
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: TherapyViewModel = viewModel(factory = TherapyViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()
    val isEditing = !therapyId.isNullOrBlank()

    LaunchedEffect(therapyId) {
        viewModel.loadFormDependencies(therapyId)
    }

    var initializedForId by remember { mutableStateOf<String?>(null) }

    // A. Información general
    var nombre by remember { mutableStateOf("") }
    var therapyType by remember { mutableStateOf("Terapia física") }
    var customTypeText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var objectives by remember { mutableStateOf("") }
    var selectedFamilyId by remember { mutableStateOf("") }
    var selectedPatientId by remember { mutableStateOf("") }
    var manualPatientName by remember { mutableStateOf("") }
    var startDate by remember { mutableStateOf(DateTimeUtils.getTodayString()) }
    var estimatedEndDate by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(TherapyStatus.ACTIVE) }

    // B. Profesional / Centro
    var selectedDoctorId by remember { mutableStateOf("") }
    var selectedFacilityId by remember { mutableStateOf("") }
    var therapistName by remember { mutableStateOf("") }
    var additionalTherapists by remember { mutableStateOf<List<String>>(emptyList()) }
    var newCoTherapistText by remember { mutableStateOf("") }
    var specialty by remember { mutableStateOf("") }
    var centerName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var professionalAddress by remember { mutableStateOf("") }
    var additionalProInfo by remember { mutableStateOf("") }

    // C. Ubicación
    var locationType by remember { mutableStateOf(TherapyLocationType.SPECIALIZED_CENTER) }
    var locationTypeCustom by remember { mutableStateOf("") }
    var exactAddress by remember { mutableStateOf("") }
    var locationReferences by remember { mutableStateOf("") }
    var locationInstructions by remember { mutableStateOf("") }

    // D. Sesiones y horarios
    var unlimitedSessions by remember { mutableStateOf(false) }
    var totalSessionsStr by remember { mutableStateOf("12") }
    var activitiesCountStr by remember { mutableStateOf("1") }
    var sessionDurationStr by remember { mutableStateOf("60") }
    var individualDurationStr by remember { mutableStateOf("60") }
    var weeklySlots by remember {
        mutableStateOf(
            listOf(
                TherapyWeeklySlot(1, "09:00", "10:00", 60),
                TherapyWeeklySlot(3, "09:00", "10:00", 60),
                TherapyWeeklySlot(5, "09:00", "10:00", 60)
            )
        )
    }
    var regeneratePendingOnEdit by remember { mutableStateOf(true) }

    // E. Económico
    var costMode by remember { mutableStateOf(TherapyCostMode.PER_SESSION_FIXED) }
    var freeProvider by remember { mutableStateOf("") }
    var coveredByInstitution by remember { mutableStateOf("") }
    var costPerSessionStr by remember { mutableStateOf("0") }
    var currency by remember { mutableStateOf("RD$") }
    var chargeByIndividualActivity by remember { mutableStateOf(false) }
    var activitiesCostList by remember { mutableStateOf<List<TherapyActivityItem>>(emptyList()) }

    // F. Recordatorios
    var oneDayBefore by remember { mutableStateOf(true) }
    var twoHoursBefore by remember { mutableStateOf(false) }
    var oneHourBefore by remember { mutableStateOf(true) }
    var thirtyMinBefore by remember { mutableStateOf(true) }
    var customMinStr by remember { mutableStateOf("") }

    // Dialog controls
    var datePickerTarget by remember { mutableStateOf<String?>(null) } // "start" | "end" | null
    var showCreateDoctorDialog by remember { mutableStateOf(false) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var showAddActivityCostDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.currentTherapy, therapyId, uiState.isLoading) {
        val existing = uiState.currentTherapy
        if (isEditing && existing != null && existing.therapyId == therapyId && initializedForId != therapyId) {
            initializedForId = therapyId
            nombre = existing.nombre
            if (existing.therapyType in DefaultTherapyCatalogs.types) {
                therapyType = existing.therapyType
                customTypeText = ""
            } else {
                therapyType = "__CUSTOM__"
                customTypeText = existing.therapyType
            }
            description = existing.description
            objectives = existing.objectives
            selectedFamilyId = existing.familyId
            selectedPatientId = existing.patientId
            manualPatientName = if (existing.patientId.isBlank()) existing.patientName else ""
            startDate = existing.startDate.ifBlank { DateTimeUtils.getTodayString() }
            estimatedEndDate = existing.estimatedEndDate
            status = TherapyEngine.parseTherapyStatus(existing.status)

            selectedDoctorId = existing.doctorId
            selectedFacilityId = existing.facilityId
            therapistName = existing.therapistName
            additionalTherapists = existing.additionalTherapists
            specialty = existing.specialty
            centerName = existing.centerName
            phone = existing.phone
            email = existing.email
            professionalAddress = existing.professionalAddress
            additionalProInfo = existing.additionalProInfo

            locationType = TherapyEngine.parseLocationType(existing.locationType)
            locationTypeCustom = existing.locationTypeCustom
            exactAddress = existing.exactAddress
            locationReferences = existing.locationReferences
            locationInstructions = existing.locationInstructions

            unlimitedSessions = existing.unlimitedSessions
            totalSessionsStr = existing.totalSessionsPlanned.coerceAtLeast(1).toString()
            activitiesCountStr = existing.activitiesPerSessionCount.coerceAtLeast(1).toString()
            sessionDurationStr = existing.sessionDurationMinutes.coerceAtLeast(5).toString()
            individualDurationStr = existing.individualActivityDurationMinutes.coerceAtLeast(5).toString()
            weeklySlots = existing.weeklySlots.ifEmpty {
                existing.daysOfWeek.map { d -> TherapyWeeklySlot(d, "09:00", TherapyEngine.calculateEndTime("09:00", existing.sessionDurationMinutes), existing.sessionDurationMinutes) }
            }

            costMode = TherapyEngine.parseCostMode(existing.costMode)
            freeProvider = existing.freeProvider
            coveredByInstitution = existing.coveredByInstitution
            costPerSessionStr = if (existing.costPerSession > 0.0) existing.costPerSession.toString() else "0"
            currency = existing.currency.ifBlank { "RD$" }
            chargeByIndividualActivity = existing.chargeByIndividualActivity
            activitiesCostList = existing.activitiesCostList

            oneDayBefore = existing.reminderConfig.oneDayBefore
            twoHoursBefore = existing.reminderConfig.twoHoursBefore
            oneHourBefore = existing.reminderConfig.oneHourBefore
            thirtyMinBefore = existing.reminderConfig.thirtyMinutesBefore
            customMinStr = existing.reminderConfig.customMinutesBefore?.toString().orEmpty()
        } else if (!isEditing && initializedForId == null && !uiState.isLoading) {
            initializedForId = "__NEW__"
            val prePatient = initialPatientId.takeIf { it.isNotBlank() }?.let { pid ->
                uiState.patients.firstOrNull { it.patientId == pid }
            }
            if (prePatient != null) {
                selectedPatientId = prePatient.patientId
                if (prePatient.familyId.isNotBlank() && uiState.canCreateInFamily(prePatient.familyId)) {
                    selectedFamilyId = prePatient.familyId
                } else if (uiState.defaultFamilyId.isNotBlank() && uiState.canCreateInFamily(uiState.defaultFamilyId)) {
                    selectedFamilyId = uiState.defaultFamilyId
                }
            } else if (uiState.defaultFamilyId.isNotBlank() && uiState.canCreateInFamily(uiState.defaultFamilyId)) {
                selectedFamilyId = uiState.defaultFamilyId
            }
        }
    }

    val resolvedPatientNameForConflict = remember(selectedPatientId, manualPatientName, uiState.patients) {
        uiState.patients.firstOrNull { it.patientId == selectedPatientId }?.nombre?.ifBlank { manualPatientName }
            ?: manualPatientName
    }
    val scheduleConflicts = remember(
        selectedPatientId,
        resolvedPatientNameForConflict,
        therapyId,
        nombre,
        weeklySlots,
        uiState.therapies,
        uiState.allSessions
    ) {
        PatientTherapyConsolidationEngine.detectProposedScheduleConflicts(
            patientId = selectedPatientId,
            patientName = resolvedPatientNameForConflict,
            candidateTherapyId = therapyId.orEmpty(),
            candidateTherapyName = nombre,
            proposedSlots = weeklySlots,
            existingTherapies = uiState.therapies,
            existingSessions = uiState.allSessions
        )
    }

    // Live computed values
    val totalSessionsInt = totalSessionsStr.toIntOrNull()?.coerceAtLeast(1) ?: 12
    val freqInt = weeklySlots.map { it.dayOfWeek }.distinct().size.coerceAtLeast(1)
    val estWeeks = if (unlimitedSessions) 0 else TherapyEngine.calculateProgramDurationWeeks(totalSessionsInt, freqInt)
    val sessionDurInt = sessionDurationStr.toIntOrNull()?.coerceIn(5, 600) ?: 60
    val activityCostSum = activitiesCostList.sumOf { it.cost.coerceAtLeast(0.0) }
    val perSessionCostComputed = when (costMode) {
        TherapyCostMode.FREE -> 0.0
        TherapyCostMode.PER_SESSION_FIXED -> costPerSessionStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        TherapyCostMode.PER_ACTIVITY -> if (chargeByIndividualActivity && activitiesCostList.isNotEmpty()) activityCostSum else (costPerSessionStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: activityCostSum)
    }
    val estTotalCost = if (unlimitedSessions) 0.0 else perSessionCostComputed * totalSessionsInt

    if (datePickerTarget != null) {
        val initIso = if (datePickerTarget == "start") startDate else estimatedEndDate.ifBlank { startDate }
        val initMillis = runCatching {
            LocalDate.parse(initIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { m ->
                        val iso = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        if (datePickerTarget == "start") startDate = iso else estimatedEndDate = iso
                    }
                    datePickerTarget = null
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCreateDoctorDialog) {
        CreateDoctorInlineDialog(
            initialCenter = centerName,
            onDismiss = { showCreateDoctorDialog = false },
            onConfirm = { docName, docSpec, docPhone, docEmail, docAddr, docFacility ->
                viewModel.createDoctorInline(docName, docSpec, docPhone, docEmail, docAddr, docFacility) { created ->
                    selectedDoctorId = created.doctorId
                    therapistName = created.fullName
                    specialty = created.specialty
                    phone = created.primaryPhone
                    email = created.email
                    professionalAddress = created.professionalAddress
                    if (docFacility.isNotBlank()) centerName = docFacility
                    showCreateDoctorDialog = false
                }
            }
        )
    }

    if (showAddSlotDialog) {
        AddWeeklySlotDialog(
            defaultDurationMinutes = sessionDurInt,
            onDismiss = { showAddSlotDialog = false },
            onAdd = { slot ->
                weeklySlots = (weeklySlots + slot).sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
                showAddSlotDialog = false
            }
        )
    }

    if (showAddActivityCostDialog) {
        AddActivityCostDialog(
            defaultDuration = individualDurationStr.toIntOrNull() ?: 30,
            onDismiss = { showAddActivityCostDialog = false },
            onAdd = { item ->
                activitiesCostList = activitiesCostList + item
                showAddActivityCostDialog = false
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    title = {
                        Text(
                            stringResource(if (isEditing) R.string.th_form_edit_title else R.string.th_form_create_title),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.THERAPY_FORM)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TherapyAccentTeal)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    (localError ?: uiState.errorMessage)?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // A. INFORMACIÓN GENERAL
                    FormSectionCard(title = stringResource(R.string.th_form_sec_a), icon = Icons.Default.AccessibilityNew) {
                        OutlinedTextField(
                            value = nombre,
                            onValueChange = { if (it.length <= 120) nombre = it; localError = null },
                            label = { Text(stringResource(R.string.th_form_name_req)) },
                            placeholder = { Text(stringResource(R.string.th_form_name_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Text(stringResource(R.string.th_form_type_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            (DefaultTherapyCatalogs.types + listOf("__CUSTOM__")).chunked(2).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { t ->
                                        val isCustom = t == "__CUSTOM__"
                                        FilterChip(
                                            selected = therapyType == t,
                                            onClick = { therapyType = t },
                                            label = { Text(if (isCustom) stringResource(R.string.th_form_type_custom_chip) else t, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                        if (therapyType == "__CUSTOM__") {
                            OutlinedTextField(
                                value = customTypeText,
                                onValueChange = { if (it.length <= 80) customTypeText = it },
                                label = { Text(stringResource(R.string.th_form_type_custom_req)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = description,
                            onValueChange = { if (it.length <= 400) description = it },
                            label = { Text(stringResource(R.string.th_form_desc_label)) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = objectives,
                            onValueChange = { if (it.length <= 400) objectives = it },
                            label = { Text(stringResource(R.string.th_form_objectives_label)) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        // Scope familiar selector
                        if (uiState.families.isNotEmpty()) {
                            var famExp by remember { mutableStateOf(false) }
                            val famLabel = if (selectedFamilyId.isBlank()) {
                                stringResource(R.string.th_form_personal_private)
                            } else {
                                uiState.families.firstOrNull { it.familyId == selectedFamilyId }?.name ?: stringResource(R.string.th_form_selected_family)
                            }
                            ExposedDropdownMenuBox(expanded = famExp, onExpandedChange = { famExp = it }) {
                                OutlinedTextField(
                                    value = famLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.th_form_space_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = famExp) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(expanded = famExp, onDismissRequest = { famExp = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.th_form_personal_private)) },
                                        onClick = { selectedFamilyId = ""; famExp = false }
                                    )
                                    uiState.families.filter { uiState.canCreateInFamily(it.familyId) || selectedFamilyId == it.familyId }
                                        .forEach { f ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.th_form_family_prefix, f.name)) },
                                                onClick = { selectedFamilyId = f.familyId; famExp = false }
                                            )
                                        }
                                }
                            }
                        }

                        // Patient selector (registered or manual)
                        val scopedPatients = uiState.patients.filter { selectedFamilyId.isBlank() || it.familyId == selectedFamilyId }
                        if (scopedPatients.isNotEmpty()) {
                            var patExp by remember { mutableStateOf(false) }
                            val patLbl = scopedPatients.firstOrNull { it.patientId == selectedPatientId }?.nombre
                                ?: stringResource(R.string.th_form_manual_patient)
                            ExposedDropdownMenuBox(expanded = patExp, onExpandedChange = { patExp = it }) {
                                OutlinedTextField(
                                    value = patLbl,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.th_form_patient_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = patExp) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(expanded = patExp, onDismissRequest = { patExp = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.th_form_enter_name_manual)) },
                                        onClick = { selectedPatientId = ""; patExp = false }
                                    )
                                    scopedPatients.forEach { p ->
                                        DropdownMenuItem(
                                            text = { Text("${p.nombre} (${patientRelationshipLabel(p.parentesco)})") },
                                            onClick = {
                                                selectedPatientId = p.patientId
                                                manualPatientName = ""
                                                patExp = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (selectedPatientId.isBlank()) {
                            OutlinedTextField(
                                value = manualPatientName,
                                onValueChange = { if (it.length <= 80) manualPatientName = it },
                                label = { Text(stringResource(R.string.th_form_patient_name_req)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { datePickerTarget = "start" },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.mhist_start_prefix, DateTimeUtils.formatDateDisplay(startDate)), style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { datePickerTarget = "end" },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                ActionButtonLabel(
                                    text = if (estimatedEndDate.isBlank()) stringResource(R.string.th_form_end_est_opt) else stringResource(R.string.th_list_meta_end, DateTimeUtils.formatDateDisplay(estimatedEndDate)),
                                    icon = Icons.Default.CalendarMonth,
                                    iconSize = 16.dp,
                                    spacing = 4.dp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        Text(stringResource(R.string.th_form_status_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TherapyStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = status == st,
                                    onClick = { status = st },
                                    label = {
                                        Text(
                                            text = stringResource(therapyStatusLabelRes(st)),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // B. PROFESIONAL O CENTRO
                    FormSectionCard(title = stringResource(R.string.th_form_sec_b), icon = Icons.Default.LocalHospital) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.th_form_directory_label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { showCreateDoctorDialog = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.th_form_create_inline_btn))
                            }
                        }
                        if (uiState.directoryDoctors.isNotEmpty()) {
                            var docExp by remember { mutableStateOf(false) }
                            val docLabel = uiState.directoryDoctors.firstOrNull { it.doctorId == selectedDoctorId }?.let {
                                "${it.fullName} (${it.specialty})"
                            } ?: stringResource(R.string.th_form_select_prof_hint)
                            ExposedDropdownMenuBox(expanded = docExp, onExpandedChange = { docExp = it }) {
                                OutlinedTextField(
                                    value = docLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.th_form_prof_registered)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = docExp) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(expanded = docExp, onDismissRequest = { docExp = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.th_form_enter_manual_data)) },
                                        onClick = { selectedDoctorId = ""; docExp = false }
                                    )
                                    uiState.directoryDoctors.forEach { doc ->
                                        DropdownMenuItem(
                                            text = { Text("${doc.fullName} · ${doc.specialty}") },
                                            onClick = {
                                                selectedDoctorId = doc.doctorId
                                                therapistName = doc.fullName
                                                specialty = doc.specialty
                                                phone = doc.primaryPhone
                                                email = doc.email
                                                professionalAddress = doc.professionalAddress
                                                val wpName = doc.workplaces.firstOrNull()?.facilityName.orEmpty()
                                                if (wpName.isNotBlank() && centerName.isBlank()) centerName = wpName
                                                docExp = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = therapistName,
                            onValueChange = { therapistName = it },
                            label = { Text(stringResource(R.string.th_form_therapist_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        // Profesionales adicionales asociados (opcional)
                        if (additionalTherapists.isNotEmpty()) {
                            Text(stringResource(R.string.th_form_other_profs), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            additionalTherapists.forEach { extraName ->
                                InputChip(
                                    selected = true,
                                    onClick = { additionalTherapists = additionalTherapists.filterNot { it == extraName } },
                                    label = { Text(extraName, style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.th_form_remove_desc), modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newCoTherapistText,
                                onValueChange = { if (it.length <= 80) newCoTherapistText = it },
                                label = { Text(stringResource(R.string.th_form_add_other_prof)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedButton(
                                onClick = {
                                    val trimmed = newCoTherapistText.trim()
                                    if (trimmed.isNotBlank() &&
                                        !trimmed.equals(therapistName.trim(), ignoreCase = true) &&
                                        additionalTherapists.none { it.equals(trimmed, ignoreCase = true) }
                                    ) {
                                        additionalTherapists = additionalTherapists + trimmed
                                        newCoTherapistText = ""
                                    }
                                },
                                enabled = newCoTherapistText.isNotBlank()
                            ) {
                                ActionButtonLabel(stringResource(R.string.th_form_add_short), Icons.Default.Add, iconSize = 16.dp)
                            }
                        }
                        if (uiState.directoryDoctors.isNotEmpty()) {
                            var extraDocExp by remember { mutableStateOf(false) }
                            val eligibleDocs = uiState.directoryDoctors.filter { doc ->
                                !doc.fullName.equals(therapistName.trim(), ignoreCase = true) &&
                                    additionalTherapists.none { it.equals(doc.fullName.trim(), ignoreCase = true) }
                            }
                            if (eligibleDocs.isNotEmpty()) {
                                ExposedDropdownMenuBox(expanded = extraDocExp, onExpandedChange = { extraDocExp = it }) {
                                    OutlinedTextField(
                                        value = stringResource(R.string.th_form_add_from_dir_hint),
                                        onValueChange = {},
                                        readOnly = true,
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = extraDocExp) },
                                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    ExposedDropdownMenu(expanded = extraDocExp, onDismissRequest = { extraDocExp = false }) {
                                        eligibleDocs.forEach { doc ->
                                            DropdownMenuItem(
                                                text = { Text("${doc.fullName} · ${doc.specialty}") },
                                                onClick = {
                                                    additionalTherapists = additionalTherapists + doc.fullName.trim()
                                                    extraDocExp = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = specialty,
                            onValueChange = { specialty = it },
                            label = { Text(stringResource(R.string.th_form_specialty)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = centerName,
                            onValueChange = { centerName = it },
                            label = { Text(stringResource(R.string.th_form_center)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text(stringResource(R.string.mhist_row_phone)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text(stringResource(R.string.mhist_row_email)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        OutlinedTextField(
                            value = professionalAddress,
                            onValueChange = { professionalAddress = it },
                            label = { Text(stringResource(R.string.th_form_prof_address)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = additionalProInfo,
                            onValueChange = { additionalProInfo = it },
                            label = { Text(stringResource(R.string.th_form_prof_extra)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    // C. UBICACIÓN
                    FormSectionCard(title = stringResource(R.string.th_form_sec_c), icon = Icons.Default.LocationOn) {
                        TherapyLocationType.entries.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { lt ->
                                    FilterChip(
                                        selected = locationType == lt,
                                        onClick = { locationType = lt },
                                        label = { Text(stringResource(therapyLocationTypeLabelRes(lt)), style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                        if (locationType == TherapyLocationType.OTHER) {
                            OutlinedTextField(
                                value = locationTypeCustom,
                                onValueChange = { locationTypeCustom = it },
                                label = { Text(stringResource(R.string.th_form_loc_custom)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                        OutlinedTextField(
                            value = exactAddress,
                            onValueChange = { exactAddress = it },
                            label = { Text(stringResource(R.string.th_form_exact_address)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = locationReferences,
                            onValueChange = { locationReferences = it },
                            label = { Text(stringResource(R.string.th_form_references)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = locationInstructions,
                            onValueChange = { locationInstructions = it },
                            label = { Text(stringResource(R.string.th_form_instructions)) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    // D. CONFIGURACIÓN DE SESIONES Y HORARIOS
                    FormSectionCard(title = stringResource(R.string.th_form_sec_d), icon = Icons.Default.Schedule) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.th_form_unlimited_title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.th_form_unlimited_sub), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = unlimitedSessions, onCheckedChange = { unlimitedSessions = it })
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!unlimitedSessions) {
                                OutlinedTextField(
                                    value = totalSessionsStr,
                                    onValueChange = { if (it.all { c -> c.isDigit() }) totalSessionsStr = it },
                                    label = { Text(stringResource(R.string.th_form_total_sessions_req)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                            OutlinedTextField(
                                value = activitiesCountStr,
                                onValueChange = { if (it.all { c -> c.isDigit() }) activitiesCountStr = it },
                                label = { Text(stringResource(R.string.th_form_activities_per_sess)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = sessionDurationStr,
                                onValueChange = { if (it.all { c -> c.isDigit() }) sessionDurationStr = it },
                                label = { Text(stringResource(R.string.th_form_sess_dur_min)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = individualDurationStr,
                                onValueChange = { if (it.all { c -> c.isDigit() }) individualDurationStr = it },
                                label = { Text(stringResource(R.string.th_form_act_dur_min)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        if (!unlimitedSessions) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TherapyAccentTeal.copy(alpha = 0.10f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    stringResource(R.string.th_form_weekly_summary, freqInt, estWeeks, totalSessionsInt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TherapyAccentTeal,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.th_form_weekly_slots),
                                count = weeklySlots.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.STANDARD,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                fillTextWeight = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            TextButton(onClick = { showAddSlotDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.th_form_add_slot_btn))
                            }
                        }

                        weeklySlots.forEachIndexed { idx, slot ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${TherapyEngine.dayNumberLabel(slot.dayOfWeek)} · ${slot.startTime} - ${slot.endTime} (${slot.durationMinutes} min)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (slot.activityNames.isNotEmpty()) {
                                            Text(slot.activityNames.joinToString(", "), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (weeklySlots.size > 1) {
                                                weeklySlots = weeklySlots.filterIndexed { i, _ -> i != idx }
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.th_form_remove_slot_desc), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        if (scheduleConflicts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TherapyAmber.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, TherapyAmber.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = TherapyAmber, modifier = Modifier.size(18.dp))
                                        Text(
                                            stringResource(R.string.th_form_conflict_warn, scheduleConflicts.size),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = TherapyAmber
                                        )
                                    }
                                    scheduleConflicts.take(4).forEach { c ->
                                        val datePart = if (c.dateIso.isNotBlank()) "${DateTimeUtils.formatDateDisplay(c.dateIso)} · " else ""
                                        Text(
                                            stringResource(R.string.th_form_conflict_item, c.dayOfWeekLabel, datePart, c.timeRangeA, c.therapyBName, c.timeRangeB),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (isEditing) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.th_form_regen_pending_title), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(stringResource(R.string.th_form_regen_pending_sub), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = regeneratePendingOnEdit, onCheckedChange = { regeneratePendingOnEdit = it })
                            }
                        }
                    }

                    // E. CONFIGURACIÓN ECONÓMICA Y PAGOS
                    FormSectionCard(title = stringResource(R.string.th_form_sec_e), icon = Icons.Default.Payments) {
                        TherapyCostMode.entries.forEach { mode ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                RadioButton(selected = costMode == mode, onClick = { costMode = mode })
                                Text(stringResource(therapyCostModeLabelRes(mode)), style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        when (costMode) {
                            TherapyCostMode.FREE -> {
                                OutlinedTextField(
                                    value = freeProvider,
                                    onValueChange = { freeProvider = it },
                                    label = { Text(stringResource(R.string.th_form_free_provider)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = coveredByInstitution,
                                    onValueChange = { coveredByInstitution = it },
                                    label = { Text(stringResource(R.string.th_form_covered_by)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                            TherapyCostMode.PER_SESSION_FIXED -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = currency,
                                        onValueChange = { if (it.length <= 6) currency = it },
                                        label = { Text(stringResource(R.string.th_form_currency)) },
                                        singleLine = true,
                                        modifier = Modifier.width(100.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    OutlinedTextField(
                                        value = costPerSessionStr,
                                        onValueChange = { costPerSessionStr = it.filter { c -> c.isDigit() || c == '.' } },
                                        label = { Text(stringResource(R.string.th_form_cost_per_session)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }
                            TherapyCostMode.PER_ACTIVITY -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stringResource(R.string.th_form_charge_individual), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Switch(checked = chargeByIndividualActivity, onCheckedChange = { chargeByIndividualActivity = it })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = currency,
                                        onValueChange = { if (it.length <= 6) currency = it },
                                        label = { Text(stringResource(R.string.th_form_currency)) },
                                        singleLine = true,
                                        modifier = Modifier.width(100.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    if (!chargeByIndividualActivity) {
                                        OutlinedTextField(
                                            value = costPerSessionStr,
                                            onValueChange = { costPerSessionStr = it.filter { c -> c.isDigit() || c == '.' } },
                                            label = { Text(stringResource(R.string.th_form_fixed_combined_rate)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.th_form_included_activities),
                                        count = activitiesCostList.size,
                                        tone = CounterBadgeTone.TEAL,
                                        size = CounterBadgeSize.STANDARD,
                                        showZero = true,
                                        textStyle = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        fillTextWeight = true,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    TextButton(onClick = { showAddActivityCostDialog = true }) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.th_form_add_activity))
                                    }
                                }
                                activitiesCostList.forEachIndexed { idx, act ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "${act.name} · ${act.durationMinutes} min · ${TherapyEngine.formatMoney(currency, act.cost)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { activitiesCostList = activitiesCostList.filterIndexed { i, _ -> i != idx } },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (costMode != TherapyCostMode.FREE) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TherapySuccessGreen.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (unlimitedSessions) {
                                        stringResource(R.string.th_form_cost_unlimited, TherapyEngine.formatMoney(currency, perSessionCostComputed))
                                    } else {
                                        stringResource(
                                            R.string.th_form_cost_total,
                                            TherapyEngine.formatMoney(currency, perSessionCostComputed),
                                            TherapyEngine.formatMoney(currency, estTotalCost)
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TherapySuccessGreen,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // F. RECORDATORIOS
                    FormSectionCard(title = stringResource(R.string.th_form_sec_f), icon = Icons.Default.Notifications) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = oneDayBefore, onCheckedChange = { oneDayBefore = it })
                            Text(stringResource(R.string.th_form_rem_1d), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = twoHoursBefore, onCheckedChange = { twoHoursBefore = it })
                            Text(stringResource(R.string.th_form_rem_2h), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = oneHourBefore, onCheckedChange = { oneHourBefore = it })
                            Text(stringResource(R.string.th_form_rem_1h), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = thirtyMinBefore, onCheckedChange = { thirtyMinBefore = it })
                            Text(stringResource(R.string.th_form_rem_30m), style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = customMinStr,
                            onValueChange = { if (it.all { c -> c.isDigit() }) customMinStr = it },
                            label = { Text(stringResource(R.string.th_form_rem_custom)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    // SUBMIT
                    MedPrimaryButton(
                        text = stringResource(if (isEditing) R.string.th_form_submit_edit else R.string.th_form_submit_create),
                        icon = MedIcons.Save,
                        isLoading = uiState.isBusy,
                        colors = therapyAccentButtonColors(),
                        onClick = {
                            SoundManager.playClick(context)
                            val finalType = if (therapyType == "__CUSTOM__") customTypeText.trim() else therapyType
                            val selPat = uiState.patients.firstOrNull { it.patientId == selectedPatientId }
                            val resolvedPatName = selPat?.nombre?.takeIf { it.isNotBlank() } ?: manualPatientName.trim()
                            when {
                                nombre.isBlank() -> localError = context.getString(R.string.th_form_err_name)
                                finalType.isBlank() -> localError = context.getString(R.string.th_form_err_type)
                                resolvedPatName.isBlank() -> localError = context.getString(R.string.th_form_err_patient)
                                weeklySlots.isEmpty() -> localError = context.getString(R.string.th_form_err_slots)
                                else -> {
                                    localError = null
                                    val base = uiState.currentTherapy?.takeIf { isEditing } ?: Therapy()
                                    val payload = base.copy(
                                        therapyId = therapyId.orEmpty(),
                                        familyId = selectedFamilyId,
                                        patientId = selectedPatientId,
                                        patientName = resolvedPatName,
                                        nombre = nombre.trim(),
                                        therapyType = finalType,
                                        description = description.trim(),
                                        objectives = objectives.trim(),
                                        startDate = startDate,
                                        estimatedEndDate = estimatedEndDate,
                                        status = status.name,
                                        doctorId = selectedDoctorId,
                                        facilityId = selectedFacilityId,
                                        therapistName = therapistName.trim(),
                                        additionalTherapists = additionalTherapists,
                                        specialty = specialty.trim(),
                                        centerName = centerName.trim(),
                                        phone = phone.trim(),
                                        email = email.trim(),
                                        professionalAddress = professionalAddress.trim(),
                                        additionalProInfo = additionalProInfo.trim(),
                                        locationType = locationType.name,
                                        locationTypeCustom = locationTypeCustom.trim(),
                                        exactAddress = exactAddress.trim(),
                                        locationReferences = locationReferences.trim(),
                                        locationInstructions = locationInstructions.trim(),
                                        unlimitedSessions = unlimitedSessions,
                                        totalSessionsPlanned = if (unlimitedSessions) 0 else totalSessionsInt,
                                        activitiesPerSessionCount = activitiesCountStr.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                        sessionDurationMinutes = sessionDurInt,
                                        individualActivityDurationMinutes = individualDurationStr.toIntOrNull()?.coerceAtLeast(5) ?: sessionDurInt,
                                        weeklyFrequency = freqInt,
                                        daysOfWeek = weeklySlots.map { it.dayOfWeek }.distinct().sorted(),
                                        weeklySlots = weeklySlots,
                                        activitiesTemplate = activitiesCostList,
                                        costMode = costMode.name,
                                        freeProvider = freeProvider.trim(),
                                        coveredByInstitution = coveredByInstitution.trim(),
                                        costPerSession = perSessionCostComputed,
                                        currency = currency.trim().ifBlank { "RD$" },
                                        chargeByIndividualActivity = chargeByIndividualActivity,
                                        activitiesCostList = activitiesCostList,
                                        reminderConfig = TherapyReminderConfig(
                                            oneDayBefore = oneDayBefore,
                                            twoHoursBefore = twoHoursBefore,
                                            oneHourBefore = oneHourBefore,
                                            thirtyMinutesBefore = thirtyMinBefore,
                                            customMinutesBefore = customMinStr.toIntOrNull()?.takeIf { it > 0 }
                                        )
                                    )
                                    viewModel.saveTherapy(payload, regeneratePendingSessions = isEditing && regeneratePendingOnEdit, onSaved = onSaved)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun FormSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = TherapyAccentTeal)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun CreateDoctorInlineDialog(
    initialCenter: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val defaultSpec = stringResource(R.string.th_form_doc_default_spec)
    var name by remember { mutableStateOf("") }
    var spec by remember { mutableStateOf(defaultSpec) }
    var tel by remember { mutableStateOf("") }
    var mail by remember { mutableStateOf("") }
    var addr by remember { mutableStateOf("") }
    var fac by remember { mutableStateOf(initialCenter) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_form_doc_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text(stringResource(R.string.pat_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = spec, onValueChange = { spec = it }, label = { Text(stringResource(R.string.th_form_specialty)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = fac, onValueChange = { fac = it }, label = { Text(stringResource(R.string.th_form_center)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tel, onValueChange = { tel = it }, label = { Text(stringResource(R.string.mhist_row_phone)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mail, onValueChange = { mail = it }, label = { Text(stringResource(R.string.mhist_row_email)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text(stringResource(R.string.th_form_doc_address)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) err = context.getString(R.string.th_form_doc_err_name) else onConfirm(name, spec, tel, mail, addr, fac)
                },
                colors = therapyAccentButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_form_doc_save_btn), Icons.Default.Save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

@Composable
private fun AddWeeklySlotDialog(
    defaultDurationMinutes: Int,
    onDismiss: () -> Unit,
    onAdd: (TherapyWeeklySlot) -> Unit
) {
    val context = LocalContext.current
    var selectedDay by remember { mutableIntStateOf(1) }
    var startTime by remember { mutableStateOf("09:00") }
    var durStr by remember { mutableStateOf(defaultDurationMinutes.toString()) }
    var actText by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_form_slot_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.th_cal_day_of_week), style = MaterialTheme.typography.labelLarge)
                (1..7).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { d ->
                            FilterChip(
                                selected = selectedDay == d,
                                onClick = { selectedDay = d },
                                label = { Text(TherapyEngine.dayNumberShort(d), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                com.feliz.medfamilia.ui.components.MedTimeSelectorField(
                    label = stringResource(R.string.th_cal_start_time_req),
                    timeHhMm = startTime,
                    onTimeSelected = { startTime = it; err = null },
                    dialogTitle = stringResource(R.string.th_form_slot_time_dialog),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = durStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) durStr = it },
                    label = { Text(stringResource(R.string.th_form_slot_dur_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = actText,
                    onValueChange = { actText = it },
                    label = { Text(stringResource(R.string.th_form_slot_acts_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = DateTimeUtils.parseHourMinuteOrNull(startTime)
                    if (parsed == null) {
                        err = context.getString(R.string.th_form_slot_err_time)
                    } else {
                        val normStart = String.format(java.util.Locale.US, "%02d:%02d", parsed.hour, parsed.minute)
                        val dur = durStr.toIntOrNull()?.coerceIn(5, 600) ?: defaultDurationMinutes
                        val end = TherapyEngine.calculateEndTime(normStart, dur)
                        val acts = actText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        onAdd(TherapyWeeklySlot(selectedDay, normStart, end, dur, acts))
                    }
                },
                colors = therapyAccentButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_form_slot_add_btn), Icons.Default.Add) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

@Composable
private fun AddActivityCostDialog(
    defaultDuration: Int,
    onDismiss: () -> Unit,
    onAdd: (TherapyActivityItem) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var durStr by remember { mutableStateOf(defaultDuration.toString()) }
    var costStr by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_form_act_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text(stringResource(R.string.th_form_act_name_req)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = durStr, onValueChange = { if (it.all { c -> c.isDigit() }) durStr = it }, label = { Text(stringResource(R.string.th_form_act_dur)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = costStr, onValueChange = { costStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.th_form_act_cost)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) err = context.getString(R.string.th_form_act_err_name) else {
                        onAdd(
                            TherapyActivityItem(
                                activityId = UUID.randomUUID().toString(),
                                name = name.trim(),
                                durationMinutes = durStr.toIntOrNull()?.coerceAtLeast(5) ?: defaultDuration,
                                cost = costStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            )
                        )
                    }
                },
                colors = therapyAccentButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_form_add_short), Icons.Default.Add) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

internal fun therapyLocationTypeLabelRes(type: TherapyLocationType): Int = when (type) {
    TherapyLocationType.SPECIALIZED_CENTER -> R.string.th_loc_specialized
    TherapyLocationType.CONSULTING_ROOM -> R.string.th_loc_consulting
    TherapyLocationType.PATIENT_HOME -> R.string.th_loc_home
    TherapyLocationType.EDUCATIONAL_INSTITUTION -> R.string.th_loc_edu
    TherapyLocationType.VIRTUAL -> R.string.th_loc_virtual
    TherapyLocationType.OTHER -> R.string.th_loc_other
}

internal fun therapyCostModeLabelRes(mode: TherapyCostMode): Int = when (mode) {
    TherapyCostMode.FREE -> R.string.th_cost_free
    TherapyCostMode.PER_SESSION_FIXED -> R.string.th_cost_per_session
    TherapyCostMode.PER_ACTIVITY -> R.string.th_cost_per_activity
}
