package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportFrequency
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportScheduleConfig
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.ReportScheduleEvaluator
import java.time.Month
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScheduleDialog(
    initial: ReportScheduleConfig?,
    treatments: List<Treatment>,
    familyMembers: List<FamilyMember>,
    currentUserName: String,
    onDismiss: () -> Unit,
    onSave: (ReportScheduleConfig) -> Unit
) {
    val context = LocalContext.current
    val defaultScheduleName = stringResource(R.string.rsd_default_name)
    val myAccountLabel = stringResource(R.string.rsd_my_account)
    val dialogKey = initial?.scheduleId ?: "__NEW__"
    var name by remember(dialogKey) { mutableStateOf(initial?.name ?: defaultScheduleName) }
    var frequency by remember(dialogKey) {
        mutableStateOf(
            ReportFrequency.entries.firstOrNull { it.name == initial?.frequency } ?: ReportFrequency.WEEKLY
        )
    }
    var executionTime by remember(dialogKey) { mutableStateOf(initial?.executionTime ?: "08:00") }
    var reportType by remember(dialogKey) {
        mutableStateOf(
            ReportPeriodModality.entries.firstOrNull {
                it.name == initial?.reportType &&
                    it !in setOf(ReportPeriodModality.CUSTOM, ReportPeriodModality.NOW, ReportPeriodModality.FULL_HISTORY)
            } ?: ReportPeriodModality.WEEKLY
        )
    }
    var module by remember(dialogKey) {
        mutableStateOf(
            ReportDataModule.entries.firstOrNull { it.name == initial?.module } ?: ReportDataModule.TREATMENTS
        )
    }
    var selectedTreatmentId by remember(dialogKey) { mutableStateOf(initial?.treatmentId ?: "") }
    var selectedFormat by remember(dialogKey) {
        mutableStateOf(
            ExportFormat.entries.firstOrNull { it.name == initial?.exportFormat } ?: ExportFormat.PDF
        )
    }
    var selectedRecipients by remember(dialogKey) {
        mutableStateOf(
            initial?.recipients?.takeIf { it.isNotEmpty() }?.toSet()
                ?: setOf(currentUserName.ifBlank { myAccountLabel })
        )
    }
    var enabled by remember(dialogKey) { mutableStateOf(initial?.enabled ?: true) }
    val todayDate = remember { java.time.LocalDate.now() }
    var monthlyDayOfMonth by remember(dialogKey) { mutableIntStateOf((initial?.monthlyDayOfMonth ?: 1).coerceIn(1, 31)) }
    // "PREVIOUS" = mes anterior completado, "CURRENT" = mes en curso, "SPECIFIC" = mes/año elegido
    var monthlyMode by remember(dialogKey) {
        mutableStateOf(
            when {
                (initial?.selectedYear ?: 0) >= 2000 && (initial?.selectedMonth ?: 0) in 1..12 -> "SPECIFIC"
                initial?.reportPreviousMonth == false -> "CURRENT"
                else -> "PREVIOUS"
            }
        )
    }
    var selectedYear by remember(dialogKey) {
        mutableIntStateOf(if ((initial?.selectedYear ?: 0) >= 2000) initial!!.selectedYear else todayDate.year)
    }
    var selectedMonth by remember(dialogKey) {
        mutableIntStateOf(if ((initial?.selectedMonth ?: 0) in 1..12) initial!!.selectedMonth else todayDate.monthValue)
    }
    var validationError by remember(dialogKey) { mutableStateOf<String?>(null) }

    val availableRecipients = remember(familyMembers, currentUserName, myAccountLabel) {
        (listOf(currentUserName.ifBlank { myAccountLabel }) + familyMembers.map {
            com.feliz.medfamilia.util.UserDisplayNameResolver.resolveMemberName(it)
        }).distinct()
    }
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .imePadding()
                .heightIn(max = maxDialogHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header fijo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(if (initial == null) R.string.rsd_title_new else R.string.rsd_title_edit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Contenido adaptable (fill = false evita grandes espacios vacíos cuando cabe en pantalla)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 60) name = it },
                        label = { Text(stringResource(R.string.rsd_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    ScheduleSelectionSection(
                        title = stringResource(R.string.rsd_freq_title),
                        items = ReportFrequency.entries,
                        itemLabel = { it.label },
                        isSelected = { frequency == it },
                        onItemClick = { freq ->
                            frequency = freq
                            reportType = when (freq) {
                                ReportFrequency.DAILY -> ReportPeriodModality.DAILY
                                ReportFrequency.WEEKLY -> ReportPeriodModality.WEEKLY
                                ReportFrequency.MONTHLY -> ReportPeriodModality.MONTHLY
                                ReportFrequency.YEARLY -> ReportPeriodModality.YEARLY
                            }
                        }
                    )

                    if (frequency == ReportFrequency.MONTHLY) {
                        val activeLocale = AppLocaleManager.activeLocale()
                        val monthNames = remember(activeLocale) {
                            Month.entries.map { m ->
                                m.getDisplayName(TextStyle.FULL_STANDALONE, activeLocale)
                                    .replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(activeLocale) else c.toString() }
                            }
                        }
                        val yearOptions = remember(todayDate.year) {
                            ((todayDate.year - 5)..(todayDate.year + 1)).toList().reversed()
                        }
                        val monthlyPrevLabel = stringResource(R.string.rsd_monthly_prev)
                        val monthlyCurrLabel = stringResource(R.string.rsd_monthly_curr)
                        val monthlySpecLabel = stringResource(R.string.rsd_monthly_spec)
                        ScheduleSelectionSection(
                            title = stringResource(R.string.rsd_monthly_period),
                            items = listOf("PREVIOUS", "CURRENT", "SPECIFIC"),
                            itemLabel = {
                                when (it) {
                                    "PREVIOUS" -> monthlyPrevLabel
                                    "CURRENT" -> monthlyCurrLabel
                                    else -> monthlySpecLabel
                                }
                            },
                            isSelected = { monthlyMode == it },
                            onItemClick = { monthlyMode = it }
                        )

                        if (monthlyMode == "SPECIFIC") {
                            var monthMenu by remember { mutableStateOf(false) }
                            var yearMenu by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = { monthMenu = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(monthNames[(selectedMonth - 1).coerceIn(0, 11)], maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                                        monthNames.forEachIndexed { idx, label ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    selectedMonth = idx + 1
                                                    monthMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                                Box(modifier = Modifier.weight(0.75f)) {
                                    OutlinedButton(
                                        onClick = { yearMenu = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(selectedYear.toString(), maxLines = 1)
                                    }
                                    DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                                        yearOptions.forEach { yr ->
                                            DropdownMenuItem(
                                                text = { Text(yr.toString()) },
                                                onClick = {
                                                    selectedYear = yr
                                                    yearMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            var dayMenu by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { dayMenu = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(stringResource(R.string.rsd_monthly_day_btn_fmt, monthlyDayOfMonth), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                DropdownMenu(expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                                    (1..28).forEach { day ->
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.rsd_day_item_fmt, day)) },
                                            onClick = {
                                                monthlyDayOfMonth = day
                                                dayMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MedTimeSelectorField(
                        label = stringResource(R.string.rsd_exec_time_label),
                        timeHhMm = executionTime,
                        onTimeSelected = {
                            executionTime = it
                            validationError = null
                        },
                        dialogTitle = stringResource(R.string.rsd_exec_time_title),
                        showCurrentTimeShortcut = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ScheduleSelectionSection(
                        title = stringResource(R.string.rsd_module_title),
                        items = ReportDataModule.entries,
                        itemLabel = { it.label },
                        isSelected = { module == it },
                        onItemClick = { module = it }
                    )

                    if (module !in setOf(ReportDataModule.APPOINTMENTS, ReportDataModule.THERAPIES) && treatments.isNotEmpty()) {
                        var trMenu by remember { mutableStateOf(false) }
                        val allTreatmentsLabel = stringResource(R.string.rsd_all_treatments)
                        val trLabel = treatments.firstOrNull { it.treatmentId == selectedTreatmentId }?.nombre
                            ?: allTreatmentsLabel
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { trMenu = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.MedicalServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.rsd_treatment_btn_fmt, trLabel),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            DropdownMenu(expanded = trMenu, onDismissRequest = { trMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(allTreatmentsLabel) },
                                    onClick = { selectedTreatmentId = ""; trMenu = false }
                                )
                                treatments.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text("${t.nombre} (${t.patientName})") },
                                        onClick = { selectedTreatmentId = t.treatmentId; trMenu = false }
                                    )
                                }
                            }
                        }
                    }

                    ScheduleSelectionSection(
                        title = stringResource(R.string.rsd_export_fmt_title),
                        items = ExportFormat.entries,
                        itemLabel = { it.name },
                        isSelected = { selectedFormat == it },
                        onItemClick = { selectedFormat = it }
                    )

                    ScheduleSelectionSection(
                        title = stringResource(R.string.rsd_recipients_title),
                        items = availableRecipients,
                        itemLabel = { it },
                        isSelected = { it in selectedRecipients },
                        onItemClick = { rec ->
                            selectedRecipients = if (rec in selectedRecipients && selectedRecipients.size > 1) {
                                selectedRecipients - rec
                            } else {
                                selectedRecipients + rec
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.rsd_active_switch), fontWeight = FontWeight.Medium)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }

                    validationError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Botones fijos siempre accesibles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmedName = name.trim()
                            if (trimmedName.length < 2) {
                                validationError = context.getString(R.string.rsd_err_name)
                                return@Button
                            }
                            if (ReportScheduleEvaluator.parseExecutionTime(executionTime) == null) {
                                validationError = context.getString(R.string.rsd_err_time)
                                return@Button
                            }
                            val trName = treatments.firstOrNull { it.treatmentId == selectedTreatmentId }?.nombre.orEmpty()
                            onSave(
                                (initial ?: ReportScheduleConfig()).copy(
                                    name = trimmedName,
                                    frequency = frequency.name,
                                    executionTime = executionTime.trim(),
                                    reportType = reportType.name,
                                    module = module.name,
                                    treatmentId = selectedTreatmentId,
                                    treatmentName = trName,
                                    exportFormat = selectedFormat.name,
                                    recipients = selectedRecipients.toList(),
                                    enabled = enabled,
                                    monthlyDayOfMonth = if (frequency == ReportFrequency.MONTHLY) monthlyDayOfMonth else 1,
                                    reportPreviousMonth = frequency == ReportFrequency.MONTHLY && monthlyMode == "PREVIOUS",
                                    selectedYear = if (frequency == ReportFrequency.MONTHLY && monthlyMode == "SPECIFIC") selectedYear else 0,
                                    selectedMonth = if (frequency == ReportFrequency.MONTHLY && monthlyMode == "SPECIFIC") selectedMonth else 0,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        ActionButtonLabel(stringResource(R.string.action_save), Icons.Default.Check)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ScheduleSelectionSection(
    title: String,
    items: List<T>,
    itemLabel: (T) -> String,
    isSelected: (T) -> Boolean,
    onItemClick: (T) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEach { item ->
                FilterChip(
                    selected = isSelected(item),
                    onClick = { onItemClick(item) },
                    label = {
                        Text(
                            text = itemLabel(item),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}
