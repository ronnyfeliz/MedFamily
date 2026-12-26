package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedIconButton
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedScaffold
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.ReportExportData
import com.feliz.medfamilia.util.ReportExporter
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentsScreen(
    onBack: () -> Unit,
    onOpenCalendar: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var appointments by remember { mutableStateOf<List<MedicalAppointment>>(emptyList()) }
    var patients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableStateOf("UPCOMING") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var appointmentToCancel by remember { mutableStateOf<MedicalAppointment?>(null) }
    var permsMap by remember { mutableStateOf<Map<String, com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext>>(emptyMap()) }

    fun canViewAppt(appt: MedicalAppointment): Boolean {
        if (appt.familyId.isBlank()) return true
        val ctx = permsMap[appt.familyId] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.appointmentsView)
    }

    fun canManageAppt(appt: MedicalAppointment): Boolean {
        if (appt.familyId.isBlank()) return true
        val ctx = permsMap[appt.familyId] ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.appointmentsManage)
    }

    fun reload() {
        scope.launch {
            isLoading = true
            permsMap = repository.getAllMyFamilyPermissions()
            appointments = repository.getAppointments()
            patients = repository.getPatients().filter { !it.archivado }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    if (showCreateDialog) {
        AppointmentFormDialog(
            patients = patients,
            onDismiss = { showCreateDialog = false },
            onSave = { appt ->
                scope.launch {
                    val res = repository.saveAppointment(appt)
                    if (res.isSuccess) {
                        Toast.makeText(context, context.getString(R.string.appt_saved_toast), Toast.LENGTH_SHORT).show()
                        showCreateDialog = false
                        reload()
                    } else {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.appt_save_error),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (appointmentToCancel != null) {
        val target = appointmentToCancel!!
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.appt_cancel_title),
            itemDescription = "${target.title} · ${target.appointmentDate} ${target.startTime}",
            message = stringResource(R.string.appt_cancel_msg),
            consequences = stringResource(R.string.appt_cancel_consequences),
            confirmLabel = stringResource(R.string.appt_cancel_confirm),
            cancelLabel = stringResource(R.string.action_back),
            onConfirm = {
                SoundManager.playClick(context)
                scope.launch {
                    val res = repository.updateAppointmentStatus(target.appointmentId, AppointmentStatus.CANCELLED)
                    appointmentToCancel = null
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.message ?: context.getString(R.string.appt_cancel_perm_error),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    reload()
                }
            },
            onDismiss = { appointmentToCancel = null }
        )
    }

    val todayIso = LocalDate.now().toString()
    val tabs = listOf("UPCOMING", "TODAY", "PENDING", "COMPLETED", "CANCELLED")
    val selectedTabLabel = stringResource(appointmentTabLabelRes(selectedTab))
    val filtered = appointments.filter { appt ->
        if (!canViewAppt(appt)) return@filter false
        val matchesTab = when (selectedTab) {
            "TODAY" -> appt.appointmentDate == todayIso && appt.status != AppointmentStatus.CANCELLED
            "PENDING" -> appt.status == AppointmentStatus.PENDING || appt.status == AppointmentStatus.SCHEDULED
            "COMPLETED" -> appt.status == AppointmentStatus.COMPLETED
            "CANCELLED" -> appt.status == AppointmentStatus.CANCELLED
            else -> appt.status == AppointmentStatus.SCHEDULED || appt.status == AppointmentStatus.RESCHEDULED
        }
        val matchesSearch = searchQuery.isBlank() ||
            appt.title.contains(searchQuery, ignoreCase = true) ||
            appt.doctorName.contains(searchQuery, ignoreCase = true) ||
            appt.patientNameManual.contains(searchQuery, ignoreCase = true)
        matchesTab && matchesSearch
    }

    MedScaffold(
        title = stringResource(R.string.nav_appointments),
        subtitle = "$selectedTabLabel · ${filtered.size}",
        helpTopic = HelpTopic.APPOINTMENTS,
        onBack = { SoundManager.playClick(context); onBack() },
        actions = {
            if (onOpenCalendar != null) {
                MedIconButton(
                    icon = MedIcons.CalendarMonth,
                    contentDescription = stringResource(R.string.appt_calendar_desc),
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = { SoundManager.playClick(context); onOpenCalendar() }
                )
            }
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
                Icon(MedIcons.Add, contentDescription = stringResource(R.string.appt_new_title))
            }
        }
    ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.appt_search_hint)) },
                    leadingIcon = { Icon(MedIcons.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.take(3).forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(stringResource(appointmentTabLabelRes(tab))) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.drop(3).forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(stringResource(appointmentTabLabelRes(tab))) }
                        )
                    }
                }

                if (isLoading) {
                    MedLoadingState(
                        message = stringResource(R.string.appt_loading),
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                } else if (filtered.isEmpty()) {
                    MedEmptyState(
                        icon = MedIcons.Appointment,
                        title = stringResource(R.string.appt_empty_title, selectedTabLabel),
                        subtitle = stringResource(R.string.appt_empty_sub),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    filtered.forEach { appt ->
                        val patientLabel = patients.firstOrNull { it.patientId == appt.patientId }?.nombre
                            ?: appt.patientNameManual.ifBlank { stringResource(R.string.appt_patient_fallback) }
                        val countdown = if (appt.status == AppointmentStatus.SCHEDULED || appt.status == AppointmentStatus.RESCHEDULED) {
                            formatAppointmentCountdown(appt.appointmentDate, appt.startTime)
                        } else ""

                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MedTheme.colors.cardBorder),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(appt.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    val (apptTone, apptIcon) = when (appt.status) {
                                        AppointmentStatus.COMPLETED -> MedBadgeTone.SUCCESS to MedIcons.CheckCircle
                                        AppointmentStatus.CANCELLED -> MedBadgeTone.DANGER to MedIcons.Cancel
                                        AppointmentStatus.NO_SHOW -> MedBadgeTone.DANGER to MedIcons.Error
                                        AppointmentStatus.RESCHEDULED -> MedBadgeTone.WARNING to MedIcons.Schedule
                                        else -> MedBadgeTone.INFO to MedIcons.Appointment
                                    }
                                    MedStatusBadge(label = stringResource(appointmentStatusLabelRes(appt.status)), icon = apptIcon, tone = apptTone)
                                }
                                Text(stringResource(R.string.appt_patient_line, patientLabel), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.appt_date_line, appt.appointmentDate, appt.startTime), style = MaterialTheme.typography.bodySmall)
                                if (appt.doctorName.isNotBlank()) {
                                    Text(stringResource(R.string.appt_doctor_line, appt.doctorName), style = MaterialTheme.typography.bodySmall)
                                }
                                if (countdown.isNotBlank()) {
                                    Text(countdown, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    if (appt.status != AppointmentStatus.COMPLETED && appt.status != AppointmentStatus.CANCELLED && canManageAppt(appt)) {
                                        TextButton(onClick = {
                                            scope.launch {
                                                val res = repository.updateAppointmentStatus(appt.appointmentId, AppointmentStatus.COMPLETED)
                                                if (res.isFailure) {
                                                    Toast.makeText(
                                                        context,
                                                        res.exceptionOrNull()?.message ?: context.getString(R.string.appt_complete_perm_error),
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                                reload()
                                            }
                                        }) { ActionButtonLabel(stringResource(R.string.appt_action_complete), Icons.Default.Check, iconSize = 16.dp) }
                                        TextButton(onClick = { appointmentToCancel = appt }) {
                                            ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close, iconSize = 16.dp, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    TextButton(onClick = {
                                        val exportStatusText = when (appt.status) {
                                            AppointmentStatus.COMPLETED -> context.getString(R.string.status_completed)
                                            AppointmentStatus.CANCELLED -> context.getString(R.string.status_cancelled)
                                            AppointmentStatus.NO_SHOW -> context.getString(R.string.appt_export_status_no_show)
                                            else -> context.getString(R.string.common_pending)
                                        }
                                        val data = ReportExportData(
                                            title = context.getString(R.string.appt_export_title, appt.title),
                                            period = "${appt.appointmentDate} ${appt.startTime}",
                                            patientSummaryName = patientLabel,
                                            treatmentSummaryName = context.getString(R.string.appt_export_treatment_name, appt.title),
                                            treatmentStartDate = com.feliz.medfamilia.util.TreatmentReportSummaryHelper.formatStrictSlashDateOrNull(appt.appointmentDate)
                                                ?: appt.appointmentDate,
                                            treatmentEndDateOrStatus = exportStatusText,
                                            totalScheduled = 1,
                                            completed = if (appt.status == AppointmentStatus.COMPLETED) 1 else 0,
                                            pending = if (appt.status == AppointmentStatus.SCHEDULED) 1 else 0,
                                            missed = 0,
                                            compliancePercent = if (appt.status == AppointmentStatus.COMPLETED) 100 else 0,
                                            notes = context.getString(R.string.appt_export_notes, patientLabel, appt.doctorName),
                                            module = context.getString(R.string.nav_appointments)
                                        )
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                ReportExporter.export(context, data, ExportFormat.PDF)
                                            }
                                            Toast.makeText(context, res.getOrElse { context.getString(R.string.appt_export_error) }, Toast.LENGTH_SHORT).show()
                                        }
                                    }) { ActionButtonLabel(stringResource(R.string.appt_action_pdf), Icons.Default.PictureAsPdf, iconSize = 16.dp) }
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
private fun AppointmentFormDialog(
    patients: List<Patient>,
    onDismiss: () -> Unit,
    onSave: (MedicalAppointment) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var doctor by remember { mutableStateOf("") }
    var specialty by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var time by remember { mutableStateOf("09:00") }
    var notes by remember { mutableStateOf("") }
    var useRegisteredPatient by remember { mutableStateOf(patients.isNotEmpty()) }
    var selectedPatientId by remember { mutableStateOf(patients.firstOrNull()?.patientId.orEmpty()) }
    var manualPatientName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.appt_new_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 100) title = it },
                    label = { Text(stringResource(R.string.appt_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = doctor,
                    onValueChange = { doctor = it },
                    label = { Text(stringResource(R.string.appt_field_doctor)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specialty,
                    onValueChange = { specialty = it },
                    label = { Text(stringResource(R.string.appt_field_specialty)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(R.string.appt_field_location)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                com.feliz.medfamilia.ui.components.MedDateSelectorField(
                    label = stringResource(R.string.appt_field_date),
                    isoDate = date,
                    onDateSelected = { date = it; error = null },
                    modifier = Modifier.fillMaxWidth()
                )
                com.feliz.medfamilia.ui.components.MedTimeSelectorField(
                    label = stringResource(R.string.appt_field_time),
                    timeHhMm = time,
                    onTimeSelected = { time = it; error = null },
                    dialogTitle = stringResource(R.string.appt_field_time_dialog),
                    modifier = Modifier.fillMaxWidth()
                )
                if (patients.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = useRegisteredPatient, onClick = { useRegisteredPatient = true }, label = { Text(stringResource(R.string.appt_patient_registered)) })
                        FilterChip(selected = !useRegisteredPatient, onClick = { useRegisteredPatient = false }, label = { Text(stringResource(R.string.appt_patient_manual)) })
                    }
                }
                if (useRegisteredPatient && patients.isNotEmpty()) {
                    patients.forEach { p ->
                        FilterChip(
                            selected = selectedPatientId == p.patientId,
                            onClick = { selectedPatientId = p.patientId },
                            label = { Text(p.nombre) }
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = manualPatientName,
                        onValueChange = { manualPatientName = it },
                        label = { Text(stringResource(R.string.appt_field_patient_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.appt_field_notes)) },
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
                    if (title.isBlank()) {
                        error = context.getString(R.string.appt_error_name_required)
                        return@MedPrimaryButton
                    }
                    onSave(
                        MedicalAppointment(
                            title = title.trim(),
                            doctorName = doctor.trim(),
                            specialty = specialty.trim(),
                            location = location.trim(),
                            appointmentDate = date.trim(),
                            startTime = time.trim(),
                            notes = notes.trim(),
                            patientId = if (useRegisteredPatient) selectedPatientId else "",
                            patientNameManual = if (!useRegisteredPatient) manualPatientName.trim() else ""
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

private fun appointmentTabLabelRes(tabKey: String): Int = when (tabKey) {
    "TODAY" -> R.string.appt_tab_today
    "PENDING" -> R.string.appt_tab_pending
    "COMPLETED" -> R.string.appt_tab_completed
    "CANCELLED" -> R.string.appt_tab_cancelled
    else -> R.string.appt_tab_upcoming
}

private fun appointmentStatusLabelRes(status: AppointmentStatus): Int = when (status) {
    AppointmentStatus.SCHEDULED -> R.string.appt_status_scheduled
    AppointmentStatus.PENDING -> R.string.appt_status_pending
    AppointmentStatus.COMPLETED -> R.string.appt_status_completed
    AppointmentStatus.CANCELLED -> R.string.appt_status_cancelled
    AppointmentStatus.RESCHEDULED -> R.string.appt_status_rescheduled
    AppointmentStatus.NO_SHOW -> R.string.appt_status_no_show
}
