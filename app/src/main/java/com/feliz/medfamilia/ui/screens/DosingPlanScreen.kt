package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.MedDateSelectorField
import com.feliz.medfamilia.ui.components.MedTimePickerDialog
import com.feliz.medfamilia.ui.components.MedTimeSelectorField
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationIconCatalog
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DosingPlanScreen(
    treatmentId: String,
    medicationId: String,
    patientId: String = "",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val use24Hour = remember { SettingsManager.is24HourClock(context) }
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var modality by remember { mutableStateOf(DosingModality.FIXED) }
    var unit by remember { mutableStateOf(DoseUnit.TABLETS) }
    var quantityText by remember { mutableStateOf("1.0") }
    var scheduleTimes by remember { mutableStateOf(listOf("08:00", "20:00")) }
    var showAddFixedTimePicker by remember { mutableStateOf(false) }
    var selectedDays by remember { mutableStateOf(setOf(1, 3, 5)) }

    var phases by remember { mutableStateOf<List<DosePhase>>(emptyList()) }
    var editingPhase by remember { mutableStateOf<DosePhase?>(null) }

    var customEntries by remember { mutableStateOf<List<CustomCalendarEntry>>(emptyList()) }
    var editingCustomEntry by remember { mutableStateOf<CustomCalendarEntry?>(null) }

    var prnIndication by remember { mutableStateOf("") }
    var prnMinInterval by remember { mutableStateOf("") }
    var prnMaxDaily by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var medDisplayName by remember { mutableStateOf("") }
    var medDisplayTipo by remember { mutableStateOf("") }

    LaunchedEffect(treatmentId, medicationId) {
        val tm = runCatching {
            repository.getTreatmentMedications(treatmentId).firstOrNull { it.medicationId == medicationId }
        }.getOrNull()
        if (tm != null) {
            medDisplayName = tm.nombre
            medDisplayTipo = tm.tipo
        } else {
            val standAlone = runCatching {
                repository.getMedicationsByIds(listOf(medicationId))[medicationId]
            }.getOrNull()
            if (standAlone != null) {
                medDisplayName = standAlone.nombre
                medDisplayTipo = standAlone.tipo
            }
        }
    }

    val dayLabels = listOf(
        1 to stringResource(R.string.dosing_day_mon),
        2 to stringResource(R.string.dosing_day_tue),
        3 to stringResource(R.string.dosing_day_wed),
        4 to stringResource(R.string.dosing_day_thu),
        5 to stringResource(R.string.dosing_day_fri),
        6 to stringResource(R.string.dosing_day_sat),
        7 to stringResource(R.string.dosing_day_sun)
    )

    if (showAddFixedTimePicker) {
        MedTimePickerDialog(
            initialTime = scheduleTimes.lastOrNull() ?: "08:00",
            title = stringResource(R.string.dosing_add_time_dialog),
            onConfirm = { picked ->
                scheduleTimes = (scheduleTimes + picked).distinct().sorted()
                showAddFixedTimePicker = false
            },
            onDismiss = { showAddFixedTimePicker = false }
        )
    }

    editingPhase?.let { phaseDraft ->
        PhaseEditorDialog(
            initial = phaseDraft,
            use24Hour = use24Hour,
            onConfirm = { savedPhase ->
                val exists = phases.any { it.phaseId == savedPhase.phaseId }
                phases = if (exists) {
                    phases.map { if (it.phaseId == savedPhase.phaseId) savedPhase else it }
                } else {
                    phases + savedPhase
                }
                editingPhase = null
            },
            onDismiss = { editingPhase = null }
        )
    }

    editingCustomEntry?.let { entryDraft ->
        CustomCalendarEntryDialog(
            initial = entryDraft,
            onConfirm = { savedEntry ->
                val exists = customEntries.any { it.entryId == savedEntry.entryId }
                customEntries = if (exists) {
                    customEntries.map { if (it.entryId == savedEntry.entryId) savedEntry else it }
                } else {
                    customEntries + savedEntry
                }
                editingCustomEntry = null
            },
            onDismiss = { editingCustomEntry = null }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.dosing_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.TREATMENT_FORM)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (medDisplayName.isNotBlank() || medDisplayTipo.isNotBlank()) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MedicationTypeIcon(
                                tipo = medDisplayTipo.ifBlank { "otro" },
                                size = 30.dp,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = medDisplayName.ifBlank { stringResource(R.string.dosing_med_default) },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = MedicationIconCatalog.formDisplayName(medDisplayTipo.ifBlank { "otro" }),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Text(stringResource(R.string.dosing_modality_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val modalityLabels = mapOf(
                    DosingModality.FIXED to stringResource(R.string.dosing_mod_fixed),
                    DosingModality.PROGRESSIVE to stringResource(R.string.dosing_mod_progressive),
                    DosingModality.INTERMITTENT to stringResource(R.string.dosing_mod_intermittent),
                    DosingModality.CUSTOM_CALENDAR to stringResource(R.string.dosing_mod_custom),
                    DosingModality.PRN to stringResource(R.string.dosing_mod_prn),
                    DosingModality.PHASED to stringResource(R.string.dosing_mod_phased)
                )
                DosingModality.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { mod ->
                            FilterChip(
                                selected = modality == mod,
                                onClick = { modality = mod },
                                label = { Text(modalityLabels[mod] ?: mod.name) }
                            )
                        }
                    }
                }

                Text(stringResource(R.string.dosing_unit_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                DoseUnit.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { u ->
                            FilterChip(
                                selected = unit == u,
                                onClick = { unit = u },
                                label = { Text(stringResource(doseUnitLabelRes(u)), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                when (modality) {
                    DosingModality.FIXED, DosingModality.INTERMITTENT -> {
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it },
                            label = { Text(stringResource(R.string.dosing_qty_per_dose, stringResource(doseUnitLabelRes(unit)))) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.dosing_times_title),
                                count = scheduleTimes.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedButton(onClick = { showAddFixedTimePicker = true }) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.dosing_add_time))
                            }
                        }
                        if (scheduleTimes.isEmpty()) {
                            Text(
                                stringResource(R.string.dosing_add_time_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(scheduleTimes) { hhmm ->
                                    InputChip(
                                        selected = true,
                                        onClick = {},
                                        label = { Text(DateTimeUtils.formatTimeForDisplay(hhmm, use24Hour)) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { scheduleTimes = scheduleTimes - hhmm },
                                                modifier = Modifier.size(18.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.dosing_remove_time), modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        if (modality == DosingModality.INTERMITTENT) {
                            Text(stringResource(R.string.dosing_days_title), style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                dayLabels.forEach { (dayNum, label) ->
                                    FilterChip(
                                        selected = dayNum in selectedDays,
                                        onClick = {
                                            selectedDays = if (dayNum in selectedDays) selectedDays - dayNum else selectedDays + dayNum
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                    DosingModality.PROGRESSIVE, DosingModality.PHASED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.dosing_phases_title),
                                count = phases.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.STANDARD,
                                showZero = true,
                                textStyle = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                fillTextWeight = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            OutlinedButton(onClick = {
                                val nextIdx = phases.size + 1
                                val start = LocalDate.now().plusDays(((nextIdx - 1) * 7).toLong()).toString()
                                val end = LocalDate.now().plusDays((nextIdx * 7 - 1).toLong()).toString()
                                editingPhase = DosePhase(
                                    phaseId = UUID.randomUUID().toString(),
                                    name = context.getString(R.string.dosing_phase_default_name, nextIdx),
                                    startDate = start,
                                    endDate = end,
                                    quantity = quantityText.toDoubleOrNull() ?: 1.0,
                                    unit = unit,
                                    schedules = scheduleTimes.ifEmpty { listOf("08:00") }
                                )
                            }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.dosing_add_phase))
                            }
                        }
                        phases.forEach { phase ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingPhase = phase }
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${phase.name}: ${phase.quantity} ${stringResource(doseUnitLabelRes(phase.unit))}", fontWeight = FontWeight.SemiBold)
                                        val startLbl = DateTimeUtils.formatDateDisplay(phase.startDate)
                                        val endLbl = phase.endDate?.takeIf { it.isNotBlank() }?.let { DateTimeUtils.formatDateDisplay(it) } ?: stringResource(R.string.dosing_no_end)
                                        val hrsLbl = phase.schedules.joinToString { DateTimeUtils.formatTimeForDisplay(it, use24Hour) }
                                        Text("$startLbl → $endLbl • $hrsLbl", style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { editingPhase = phase }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.dosing_edit_phase))
                                    }
                                    IconButton(onClick = { phases = phases.filterNot { it.phaseId == phase.phaseId } }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.dosing_delete_phase))
                                    }
                                }
                            }
                        }
                    }
                    DosingModality.CUSTOM_CALENDAR -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LabelWithCounterBadge(
                                label = stringResource(R.string.dosing_custom_title),
                                count = customEntries.size,
                                tone = CounterBadgeTone.PRIMARY,
                                size = CounterBadgeSize.STANDARD,
                                showZero = true,
                                textStyle = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                fillTextWeight = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            OutlinedButton(onClick = {
                                editingCustomEntry = CustomCalendarEntry(
                                    entryId = UUID.randomUUID().toString(),
                                    date = LocalDate.now().toString(),
                                    time = "08:00",
                                    quantity = quantityText.toDoubleOrNull() ?: 1.0,
                                    unit = unit
                                )
                            }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.dosing_add_dose))
                            }
                        }
                        customEntries.forEach { entry ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingCustomEntry = entry }
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${DateTimeUtils.formatDateDisplay(entry.date)} · ${DateTimeUtils.formatTimeForDisplay(entry.time, use24Hour)} — ${entry.quantity} ${stringResource(doseUnitLabelRes(entry.unit))}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(onClick = { editingCustomEntry = entry }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.dosing_edit_entry))
                                    }
                                    IconButton(onClick = { customEntries = customEntries.filterNot { it.entryId == entry.entryId } }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.dosing_delete_entry))
                                    }
                                }
                            }
                        }
                    }
                    DosingModality.PRN -> {
                        OutlinedTextField(
                            value = prnIndication,
                            onValueChange = { prnIndication = it },
                            label = { Text(stringResource(R.string.dosing_prn_indication)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = prnMinInterval,
                            onValueChange = { prnMinInterval = it },
                            label = { Text(stringResource(R.string.dosing_prn_min_interval)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = prnMaxDaily,
                            onValueChange = { prnMaxDaily = it },
                            label = { Text(stringResource(R.string.dosing_prn_max_daily)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Button(
                    onClick = {
                        val parsedQty = quantityText.replace(",", ".").toDoubleOrNull()
                        val plan = AdministrationPlan(
                            patientId = patientId,
                            treatmentId = treatmentId,
                            medicationId = medicationId,
                            effectiveFromDate = LocalDate.now().toString(),
                            modality = modality,
                            unit = unit,
                            defaultQuantity = parsedQty,
                            schedules = scheduleTimes,
                            daysOfWeek = if (modality == DosingModality.INTERMITTENT) selectedDays.toList() else emptyList(),
                            phases = phases,
                            customEntries = customEntries,
                            prnConfig = if (modality == DosingModality.PRN) {
                                PrnConfig(
                                    minIntervalMinutes = prnMinInterval.toIntOrNull(),
                                    maxDailyQuantity = prnMaxDaily.replace(",", ".").toDoubleOrNull(),
                                    indication = prnIndication.trim()
                                )
                            } else null
                        )
                        isSaving = true
                        scope.launch {
                            val res = repository.saveAdministrationPlan(plan)
                            isSaving = false
                            if (res.isSuccess) {
                                com.feliz.medfamilia.util.ReminderRescheduleWorker.enqueueNow(context)
                                Toast.makeText(context, context.getString(R.string.dosing_saved_toast), Toast.LENGTH_SHORT).show()
                                onBack()
                            } else {
                                Toast.makeText(context, context.getString(R.string.dosing_save_error_toast), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else ActionButtonLabel(stringResource(R.string.dosing_save_plan), Icons.Default.Save)
                }
            }
        }
    }
}

@Composable
private fun PhaseEditorDialog(
    initial: DosePhase,
    use24Hour: Boolean,
    onConfirm: (DosePhase) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var startDate by remember { mutableStateOf(initial.startDate) }
    var endDate by remember { mutableStateOf(initial.endDate.orEmpty()) }
    var qtyText by remember { mutableStateOf(initial.quantity.toString()) }
    var schedules by remember { mutableStateOf(initial.schedules.ifEmpty { listOf("08:00") }) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (showTimePicker) {
        MedTimePickerDialog(
            initialTime = schedules.lastOrNull() ?: "08:00",
            title = stringResource(R.string.dosing_phase_add_time_title),
            onConfirm = { picked ->
                schedules = (schedules + picked).distinct().sorted()
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.dosing_phase_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.dosing_phase_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(stringResource(R.string.dosing_qty_with_unit, stringResource(doseUnitLabelRes(initial.unit)))) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                MedDateSelectorField(
                    label = stringResource(R.string.dosing_start_date_req),
                    isoDate = startDate,
                    onDateSelected = {
                        startDate = it
                        if (endDate.isNotBlank() && endDate < it) endDate = it
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                MedDateSelectorField(
                    label = stringResource(R.string.dosing_end_date_opt),
                    isoDate = endDate,
                    minIsoDate = startDate.takeIf { it.isNotBlank() },
                    allowClear = true,
                    onDateSelected = { endDate = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.dosing_schedules_label), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { showTimePicker = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.dosing_add_time))
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(schedules) { hhmm ->
                        InputChip(
                            selected = true,
                            onClick = {},
                            label = { Text(DateTimeUtils.formatTimeForDisplay(hhmm, use24Hour)) },
                            trailingIcon = {
                                if (schedules.size > 1) {
                                    IconButton(onClick = { schedules = schedules - hhmm }, modifier = Modifier.size(18.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.dosing_remove), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.replace(",", ".").toDoubleOrNull() ?: initial.quantity
                    onConfirm(
                        initial.copy(
                            name = name.trim().ifBlank { initial.name },
                            startDate = startDate,
                            endDate = endDate.takeIf { it.isNotBlank() },
                            quantity = qty,
                            schedules = schedules
                        )
                    )
                }
            ) { ActionButtonLabel(stringResource(R.string.dosing_save_phase), Icons.Default.Check) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

@Composable
private fun CustomCalendarEntryDialog(
    initial: CustomCalendarEntry,
    onConfirm: (CustomCalendarEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var dateIso by remember { mutableStateOf(initial.date) }
    var timeHhMm by remember { mutableStateOf(initial.time.ifBlank { "08:00" }) }
    var qtyText by remember { mutableStateOf(initial.quantity.toString()) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.dosing_entry_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MedDateSelectorField(
                    label = stringResource(R.string.dosing_entry_date_req),
                    isoDate = dateIso,
                    onDateSelected = { dateIso = it },
                    modifier = Modifier.fillMaxWidth()
                )
                MedTimeSelectorField(
                    label = stringResource(R.string.dosing_entry_time_req),
                    timeHhMm = timeHhMm,
                    onTimeSelected = { timeHhMm = it },
                    dialogTitle = stringResource(R.string.dosing_entry_time_dialog),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(stringResource(R.string.dosing_qty_with_unit, stringResource(doseUnitLabelRes(initial.unit)))) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.dosing_notes_opt)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.replace(",", ".").toDoubleOrNull() ?: initial.quantity
                    onConfirm(
                        initial.copy(
                            date = dateIso,
                            time = timeHhMm,
                            quantity = qty,
                            notes = notes.trim()
                        )
                    )
                }
            ) { ActionButtonLabel(stringResource(R.string.dosing_save_dose), Icons.Default.Check) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
        }
    )
}

private fun doseUnitLabelRes(unit: DoseUnit): Int = when (unit) {
    DoseUnit.TABLETS -> R.string.dose_unit_tablets
    DoseUnit.CAPSULES -> R.string.dose_unit_capsules
    DoseUnit.ML -> R.string.dose_unit_ml
    DoseUnit.DROPS -> R.string.dose_unit_drops
    DoseUnit.SACHETS -> R.string.dose_unit_sachets
    DoseUnit.INJECTIONS -> R.string.dose_unit_injections
    DoseUnit.APPLICATIONS -> R.string.dose_unit_applications
    DoseUnit.OTHER -> R.string.dose_unit_other
}
