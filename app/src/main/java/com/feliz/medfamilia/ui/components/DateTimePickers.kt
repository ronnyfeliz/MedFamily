package com.feliz.medfamilia.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.SettingsManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * Selector visual de reloj (Material 3 TimePicker) reutilizable en toda la aplicación.
 * Respeta el formato horario configurado en SettingsManager (12h AM/PM, 24h o del sistema)
 * y devuelve siempre la hora normalizada en formato "HH:mm".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedTimePickerDialog(
    initialTime: String,
    title: String = "",
    showCurrentTimeShortcut: Boolean = false,
    onConfirm: (normalizedHhMm: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedTitle = title.ifBlank { stringResource(R.string.dtp_select_time) }
    val use24Hour = remember { SettingsManager.is24HourClock(context) }
    val initialParsed = remember(initialTime) {
        DateTimeUtils.parseHourMinuteOrNull(initialTime) ?: LocalTime.of(8, 0)
    }
    val timePickerState = rememberTimePickerState(
        initialHour = initialParsed.hour,
        initialMinute = initialParsed.minute,
        is24Hour = use24Hour
    )
    var useKeyboardFallback by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = resolvedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { useKeyboardFallback = !useKeyboardFallback }) {
                    Icon(
                        imageVector = if (useKeyboardFallback) Icons.Default.Schedule else Icons.Default.Keyboard,
                        contentDescription = stringResource(
                            if (useKeyboardFallback) R.string.dtp_cd_show_clock else R.string.dtp_cd_show_input
                        ),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (useKeyboardFallback) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }
                if (showCurrentTimeShortcut) {
                    TextButton(
                        onClick = {
                            val now = LocalTime.now()
                            onConfirm(String.format(Locale.US, "%02d:%02d", now.hour, now.minute))
                        }
                    ) {
                        Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(
                                R.string.dtp_use_now_fmt,
                                DateTimeUtils.formatTimeForDisplay(DateTimeUtils.getCurrentTimeString(), use24Hour)
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = String.format(Locale.US, "%02d:%02d", timePickerState.hour, timePickerState.minute)
                    onConfirm(normalized)
                },
                shape = RoundedCornerShape(10.dp)
            ) {
                ActionButtonLabel(stringResource(R.string.action_confirm_upper), Icons.Default.Check)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
            }
        }
    )
}

/**
 * Campo visual no editable que muestra la hora formateada según la preferencia de la app
 * y abre el reloj visual Material 3 al pulsarse.
 */
@Composable
fun MedTimeSelectorField(
    label: String,
    timeHhMm: String,
    onTimeSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    dialogTitle: String = label,
    allowClear: Boolean = false,
    showCurrentTimeShortcut: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null
) {
    val context = LocalContext.current
    val resolvedPlaceholder = placeholder.ifBlank { stringResource(R.string.dtp_select_time) }
    val use24Hour = remember { SettingsManager.is24HourClock(context) }
    var showPicker by remember { mutableStateOf(false) }

    if (showPicker) {
        MedTimePickerDialog(
            initialTime = timeHhMm,
            title = dialogTitle,
            showCurrentTimeShortcut = showCurrentTimeShortcut,
            onConfirm = { picked ->
                onTimeSelected(picked)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }

    val normalized = DateTimeUtils.normalizeHourMinute(timeHhMm)
    val displayText = if (normalized != null) {
        DateTimeUtils.formatTimeForDisplay(normalized, use24Hour)
    } else {
        resolvedPlaceholder
    }

    Column(modifier = modifier) {
        OutlinedCard(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
            ),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPicker = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (normalized != null) FontWeight.Medium else FontWeight.Normal,
                        color = if (normalized != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (allowClear && timeHhMm.isNotBlank()) {
                    IconButton(
                        onClick = { onTimeSelected("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.dtp_cd_clear_time),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/**
 * Selector visual de calendario (Material 3 DatePickerDialog) reutilizable en toda la app.
 * Soporta límites de fecha mínima/máxima opcionales en formato "yyyy-MM-dd".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedDatePickerDialog(
    initialIsoDate: String?,
    onConfirmIso: (String) -> Unit,
    onDismiss: () -> Unit,
    minIsoDate: String? = null,
    maxIsoDate: String? = null
) {
    val minLocalDate = remember(minIsoDate) {
        DateTimeUtils.parseFlexibleIsoDate(minIsoDate.orEmpty())?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val maxLocalDate = remember(maxIsoDate) {
        DateTimeUtils.parseFlexibleIsoDate(maxIsoDate.orEmpty())?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    val initMillis = remember(initialIsoDate) {
        DateTimeUtils.parseFlexibleIsoDate(initialIsoDate.orEmpty())?.let { iso ->
            runCatching { LocalDate.parse(iso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        }
    }
    val selectableDates = remember(minLocalDate, maxLocalDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                if (minLocalDate != null && d.isBefore(minLocalDate)) return false
                if (maxLocalDate != null && d.isAfter(maxLocalDate)) return false
                return true
            }

            override fun isSelectableYear(year: Int): Boolean {
                if (minLocalDate != null && year < minLocalDate.year) return false
                if (maxLocalDate != null && year > maxLocalDate.year) return false
                return true
            }
        }
    }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initMillis,
        selectableDates = selectableDates
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val iso = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        onConfirmIso(iso)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close)
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}

/**
 * Campo visual no editable que muestra la fecha formateada y abre el calendario Material 3 al pulsarse.
 * Guarda y devuelve la fecha en formato ISO "yyyy-MM-dd".
 */
@Composable
fun MedDateSelectorField(
    label: String,
    isoDate: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    minIsoDate: String? = null,
    maxIsoDate: String? = null,
    allowClear: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null
) {
    var showPicker by remember { mutableStateOf(false) }
    val resolvedPlaceholder = placeholder.ifBlank { stringResource(R.string.action_select_date) }

    if (showPicker) {
        MedDatePickerDialog(
            initialIsoDate = isoDate,
            minIsoDate = minIsoDate,
            maxIsoDate = maxIsoDate,
            onConfirmIso = { picked ->
                onDateSelected(picked)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }

    val normalizedIso = DateTimeUtils.parseFlexibleIsoDate(isoDate)
    val displayText = if (normalizedIso != null) {
        DateTimeUtils.formatDateDisplay(normalizedIso)
    } else {
        resolvedPlaceholder
    }

    Column(modifier = modifier) {
        OutlinedCard(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
            ),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showPicker = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (normalizedIso != null) FontWeight.Medium else FontWeight.Normal,
                        color = if (normalizedIso != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (allowClear && isoDate.isNotBlank()) {
                    IconButton(
                        onClick = { onDateSelected("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.dtp_cd_clear_date),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        if (!supportingText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}
