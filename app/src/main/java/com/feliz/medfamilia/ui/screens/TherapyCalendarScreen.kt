package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedMessageBanner
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedBrandBlue
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModel
import com.feliz.medfamilia.ui.viewmodel.TherapyViewModelFactory
import com.feliz.medfamilia.util.AgendaTimeBucket
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.IntegratedCalendarEvent
import com.feliz.medfamilia.util.ListOrganizationEngine
import com.feliz.medfamilia.util.PatientTherapyAgendaFilter
import com.feliz.medfamilia.util.PatientTherapyAgendaRow
import com.feliz.medfamilia.util.PatientTherapyConsolidationEngine
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TherapyEngine
import com.feliz.medfamilia.util.TherapyTimeConflict
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

private val AppointmentAccentBlue = MedBrandBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TherapyCalendarScreen(
    initialPatientId: String = "",
    initialTab: Int = 0,
    onBack: () -> Unit,
    onOpenTherapyDetail: (String) -> Unit,
    onOpenAppointments: () -> Unit,
    viewModel: TherapyViewModel = viewModel(factory = TherapyViewModelFactory(LocalContext.current))
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadOverview()
    }

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 5)) } // 0=Agenda General, 1=Diario, 2=Semanal, 3=Mensual, 4=Próximas, 5=Historial
    var typeFilter by remember { mutableStateOf("ALL") } // ALL | THERAPY | APPT
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var activeMonth by remember { mutableStateOf(YearMonth.now()) }
    var editingSession by remember { mutableStateOf<TherapySession?>(null) }

    // Consolidated Patient Agenda filter state
    var agendaFilter by remember(initialPatientId) {
        mutableStateOf(PatientTherapyAgendaFilter(patientId = initialPatientId))
    }
    var showAgendaFilters by remember { mutableStateOf(initialPatientId.isNotBlank()) }

    LaunchedEffect(uiState.patients, agendaFilter.patientId) {
        if (agendaFilter.patientId.isNotBlank() && agendaFilter.patientNameFallback.isBlank()) {
            val pat = uiState.patients.firstOrNull { it.patientId == agendaFilter.patientId }
            if (pat != null) {
                agendaFilter = agendaFilter.copy(patientNameFallback = pat.nombre)
            }
        }
    }

    val todayIso = remember { LocalDate.now().toString() }

    val filteredAllEvents = remember(uiState.integratedCalendarEvents, typeFilter) {
        when (typeFilter) {
            "THERAPY" -> uiState.integratedCalendarEvents.filter { it.isTherapy }
            "APPT" -> uiState.integratedCalendarEvents.filter { !it.isTherapy }
            else -> uiState.integratedCalendarEvents
        }
    }

    val sessionsById = remember(uiState.allSessions) { uiState.allSessions.associateBy { it.sessionId } }
    val therapiesById = remember(uiState.therapies) { uiState.therapies.associateBy { it.therapyId } }

    editingSession?.let { target ->
        val th = therapiesById[target.therapyId]
        val canEditThis = th == null || uiState.canSchedule(th)
        if (canEditThis) {
            TherapySessionScheduleDialog(
                session = target,
                existingSessions = uiState.allSessions,
                therapiesById = therapiesById,
                onDismiss = { editingSession = null },
                onSave = { updated ->
                    viewModel.saveIndividualSession(updated, notifyChange = true)
                    editingSession = null
                }
            )
        }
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
                        Column {
                            Text(stringResource(R.string.th_cal_title), fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.th_cal_subtitle), style = MaterialTheme.typography.labelSmall, color = TherapyAccentTeal)
                        }
                    },
                    actions = {
                        TextButton(onClick = { SoundManager.playClick(context); onOpenAppointments() }) {
                            ActionButtonLabel(stringResource(R.string.th_cal_appts_btn), Icons.Default.Event, iconSize = 16.dp)
                        }
                        IconButton(onClick = { SoundManager.playClick(context); viewModel.loadOverview() }) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.tr_list_refresh_desc))
                        }
                        ContextualHelpIcon(topic = HelpTopic.CALENDAR_CONSOLIDATED)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
                    listOf(
                        R.string.th_cal_tab_general,
                        R.string.th_cal_tab_daily,
                        R.string.th_cal_tab_weekly,
                        R.string.th_cal_tab_monthly,
                        R.string.th_cal_tab_upcoming,
                        R.string.th_cal_tab_history
                    ).forEachIndexed { idx, lblRes ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            text = { Text(stringResource(lblRes)) }
                        )
                    }
                }

                if (activeTab != 0) {
                    // Integrated filter bar for Diario..Historial
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "ALL" to stringResource(R.string.th_cal_filter_all),
                            "THERAPY" to stringResource(R.string.nav_therapies),
                            "APPT" to stringResource(R.string.nav_appointments)
                        ).forEach { (k, lbl) ->
                            FilterChip(
                                selected = typeFilter == k,
                                onClick = { typeFilter = k },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                uiState.statusMessage?.let { msg ->
                    MedMessageBanner(
                        message = msg,
                        tone = MedBadgeTone.SUCCESS,
                        onDismiss = { viewModel.clearMessages() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (uiState.isLoading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TherapyAccentTeal)
                    }
                } else {
                    when (activeTab) {
                        0 -> {
                            ConsolidatedTherapyAgendaTab(
                                therapies = uiState.therapies,
                                sessions = uiState.allSessions,
                                patients = uiState.patients,
                                filter = agendaFilter,
                                onFilterChange = { agendaFilter = it },
                                filtersExpanded = showAgendaFilters,
                                onToggleFilters = { showAgendaFilters = !showAgendaFilters },
                                onOpenTherapy = onOpenTherapyDetail,
                                onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } }
                            )
                        }
                        1 -> {
                            // DIARIO
                            val dayIso = selectedDate.toString()
                            val dayEvents = filteredAllEvents.filter { it.isoDate == dayIso }
                            Column(Modifier.fillMaxSize()) {
                                DateNavigatorHeader(
                                    label = DateTimeUtils.formatDateDisplay(dayIso),
                                    onPrev = { selectedDate = selectedDate.minusDays(1) },
                                    onToday = { selectedDate = LocalDate.now() },
                                    onNext = { selectedDate = selectedDate.plusDays(1) }
                                )
                                EventListView(
                                    events = dayEvents,
                                    emptyMsg = stringResource(R.string.th_cal_empty_day),
                                    onOpenTherapy = onOpenTherapyDetail,
                                    onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } }
                                )
                            }
                        }
                        2 -> {
                            // SEMANAL (Lun - Dom de selectedDate)
                            val weekStart = selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
                            val weekEnd = weekStart.plusDays(6)
                            val weekEvents = filteredAllEvents.filter { it.isoDate >= weekStart.toString() && it.isoDate <= weekEnd.toString() }
                            Column(Modifier.fillMaxSize()) {
                                DateNavigatorHeader(
                                    label = "${DateTimeUtils.formatDateDisplay(weekStart.toString())} - ${DateTimeUtils.formatDateDisplay(weekEnd.toString())}",
                                    onPrev = { selectedDate = selectedDate.minusWeeks(1) },
                                    onToday = { selectedDate = LocalDate.now() },
                                    onNext = { selectedDate = selectedDate.plusWeeks(1) }
                                )
                                EventListView(
                                    events = weekEvents,
                                    emptyMsg = stringResource(R.string.th_cal_empty_week),
                                    onOpenTherapy = onOpenTherapyDetail,
                                    onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } },
                                    showDateHeader = true
                                )
                            }
                        }
                        3 -> {
                            // MENSUAL con cuadrícula interactiva
                            val gridCells = remember(activeMonth) { TherapyEngine.buildMonthGrid(activeMonth) }
                            val eventsByDay = remember(filteredAllEvents, activeMonth) {
                                val prefix = activeMonth.toString() // yyyy-MM
                                filteredAllEvents.filter { it.isoDate.startsWith(prefix) }.groupBy { it.isoDate }
                            }
                            val selectedDayEvents = filteredAllEvents.filter { it.isoDate == selectedDate.toString() }
                            val monthName = activeMonth.month.getDisplayName(TextStyle.FULL, com.feliz.medfamilia.util.AppLocaleManager.activeLocale())
                                .replaceFirstChar { it.uppercaseChar() } + " ${activeMonth.year}"

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    DateNavigatorHeader(
                                        label = monthName,
                                        onPrev = { activeMonth = activeMonth.minusMonths(1) },
                                        onToday = {
                                            activeMonth = YearMonth.now()
                                            selectedDate = LocalDate.now()
                                        },
                                        onNext = { activeMonth = activeMonth.plusMonths(1) }
                                    )
                                }
                                item {
                                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth()) {
                                                listOf(
                                                    R.string.dosing_day_mon,
                                                    R.string.dosing_day_tue,
                                                    R.string.dosing_day_wed,
                                                    R.string.dosing_day_thu,
                                                    R.string.dosing_day_fri,
                                                    R.string.dosing_day_sat,
                                                    R.string.dosing_day_sun
                                                ).forEach { dRes ->
                                                    Text(
                                                        stringResource(dRes),
                                                        modifier = Modifier.weight(1f),
                                                        textAlign = TextAlign.Center,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            gridCells.chunked(7).forEach { week ->
                                                Row(Modifier.fillMaxWidth()) {
                                                    week.forEach { dayDate ->
                                                        if (dayDate == null) {
                                                            Box(Modifier.weight(1f).height(42.dp))
                                                        } else {
                                                            val iso = dayDate.toString()
                                                            val dayEvs = eventsByDay[iso].orEmpty()
                                                            val isSel = dayDate == selectedDate
                                                            val isToday = iso == todayIso
                                                            Surface(
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = when {
                                                                    isSel -> TherapyAccentTeal.copy(alpha = 0.22f)
                                                                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                                                    else -> Color.Transparent
                                                                },
                                                                border = if (isSel) BorderStroke(1.5.dp, TherapyAccentTeal) else null,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .height(42.dp)
                                                                    .padding(1.dp)
                                                                    .clickable { selectedDate = dayDate }
                                                            ) {
                                                                Column(
                                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                                    verticalArrangement = Arrangement.Center,
                                                                    modifier = Modifier.fillMaxSize()
                                                                ) {
                                                                    Text(
                                                                        dayDate.dayOfMonth.toString(),
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        fontWeight = if (isSel || isToday) FontWeight.Bold else FontWeight.Normal
                                                                    )
                                                                    if (dayEvs.isNotEmpty()) {
                                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                            if (dayEvs.any { it.isTherapy }) {
                                                                                Box(Modifier.size(5.dp).clip(CircleShape).background(TherapyAccentTeal))
                                                                            }
                                                                            if (dayEvs.any { !it.isTherapy }) {
                                                                                Box(Modifier.size(5.dp).clip(CircleShape).background(AppointmentAccentBlue))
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
                                item {
                                    com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                        label = stringResource(R.string.th_cal_events_of_date, DateTimeUtils.formatDateDisplay(selectedDate.toString())),
                                        count = selectedDayEvents.size,
                                        tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.TEAL,
                                        size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                        showZero = true,
                                        textStyle = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (selectedDayEvents.isEmpty()) {
                                    item {
                                        Text(
                                            stringResource(R.string.th_cal_empty_selected_day),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    items(selectedDayEvents, key = { it.id }) { ev ->
                                        CalendarEventCard(
                                            event = ev,
                                            showDate = false,
                                            onOpenTherapy = onOpenTherapyDetail,
                                            onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } }
                                        )
                                    }
                                }
                            }
                        }
                        4 -> {
                            // PRÓXIMAS SESIONES Y CITAS
                            val upcoming = filteredAllEvents.filter { it.isoDate >= todayIso }
                            EventListView(
                                events = upcoming,
                                emptyMsg = stringResource(R.string.th_cal_empty_upcoming),
                                onOpenTherapy = onOpenTherapyDetail,
                                onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } },
                                showDateHeader = true
                            )
                        }
                        else -> {
                            // HISTORIAL DE SESIONES Y CITAS
                            val history = filteredAllEvents
                                .filter { it.isoDate <= todayIso }
                                .sortedWith(compareByDescending<IntegratedCalendarEvent> { it.isoDate }.thenByDescending { it.startTime })
                            EventListView(
                                events = history,
                                emptyMsg = stringResource(R.string.th_cal_empty_history),
                                onOpenTherapy = onOpenTherapyDetail,
                                onEditSession = { sid -> sessionsById[sid]?.let { editingSession = it } },
                                showDateHeader = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsolidatedTherapyAgendaTab(
    therapies: List<Therapy>,
    sessions: List<TherapySession>,
    patients: List<com.feliz.medfamilia.data.model.Patient>,
    filter: PatientTherapyAgendaFilter,
    onFilterChange: (PatientTherapyAgendaFilter) -> Unit,
    filtersExpanded: Boolean,
    onToggleFilters: () -> Unit,
    onOpenTherapy: (String) -> Unit,
    onEditSession: (String) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val initMillis = runCatching {
            if (filter.dateIso.isNotBlank()) LocalDate.parse(filter.dateIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else null
        }.getOrNull()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { m ->
                        val iso = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        onFilterChange(filter.copy(dateIso = iso))
                    }
                    showDatePicker = false
                }) { ActionButtonLabel(stringResource(R.string.action_accept), Icons.Default.Check) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        ) { DatePicker(state = dpState) }
    }

    val (rows, conflicts) = remember(sessions, therapies, filter) {
        PatientTherapyConsolidationEngine.buildPatientAgendaRows(sessions, therapies, filter)
    }

    // Distinct patients from both registered profiles and therapies without profile ID
    val patientChoices = remember(patients, therapies) {
        val list = mutableListOf<Pair<String, String>>() // patientId to displayName
        patients.filter { !it.archivado }.forEach { list += it.patientId to it.nombre }
        therapies.forEach { th ->
            if (th.patientId.isBlank() && th.patientName.isNotBlank() &&
                list.none { ListOrganizationEngine.normalizeText(it.second) == ListOrganizationEngine.normalizeText(th.patientName) }
            ) {
                list += "" to th.patientName.trim()
            }
        }
        list.sortedBy { ListOrganizationEngine.normalizeText(it.second) }
    }

    val scopedTherapiesForPatient = remember(therapies, filter.patientId, filter.patientNameFallback) {
        therapies.filter { th ->
            PatientTherapyConsolidationEngine.matchesPatient(th.patientId, th.patientName, filter.patientId, filter.patientNameFallback)
        }.sortedBy { ListOrganizationEngine.normalizeText(it.nombre) }
    }

    val availableTherapists = remember(scopedTherapiesForPatient, sessions) {
        (scopedTherapiesForPatient.flatMap { PatientTherapyConsolidationEngine.allTherapistNames(it) } +
            sessions.filter { it.therapyId in scopedTherapiesForPatient.map { t -> t.therapyId }.toSet() }.map { it.therapistName })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sortedBy { ListOrganizationEngine.normalizeText(it) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = TherapyAccentTeal.copy(alpha = 0.08f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(1.dp, TherapyAccentTeal.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.th_cal_general_header),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TherapyAccentTeal
                            )
                            Text(
                                pluralStringResource(R.plurals.th_cal_consolidated_sessions_n, rows.size, rows.size) +
                                    " · " +
                                    pluralStringResource(R.plurals.th_cal_therapies_n, scopedTherapiesForPatient.size, scopedTherapiesForPatient.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onToggleFilters,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(if (filtersExpanded) R.string.th_cal_hide_filters else R.string.th_cal_filter_agenda), style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    // Patient Selector
                    if (patientChoices.isNotEmpty()) {
                        var patExp by remember { mutableStateOf(false) }
                        val selLabel = when {
                            filter.patientId.isNotBlank() -> patientChoices.firstOrNull { it.first == filter.patientId }?.second ?: filter.patientNameFallback.ifBlank { stringResource(R.string.th_cal_patient_label) }
                            filter.patientNameFallback.isNotBlank() -> filter.patientNameFallback
                            else -> stringResource(R.string.th_cal_all_patients)
                        }
                        ExposedDropdownMenuBox(expanded = patExp, onExpandedChange = { patExp = it }) {
                            OutlinedTextField(
                                value = selLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.th_cal_patient_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = patExp) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(expanded = patExp, onDismissRequest = { patExp = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.th_cal_all_patients)) },
                                    onClick = {
                                        onFilterChange(filter.copy(patientId = "", patientNameFallback = "", therapyId = "", therapistName = ""))
                                        patExp = false
                                    }
                                )
                                patientChoices.forEach { (pid, pname) ->
                                    DropdownMenuItem(
                                        text = { Text(pname) },
                                        onClick = {
                                            onFilterChange(filter.copy(patientId = pid, patientNameFallback = pname, therapyId = "", therapistName = ""))
                                            patExp = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (filtersExpanded) {
                        // Terapia dropdown
                        if (scopedTherapiesForPatient.isNotEmpty()) {
                            var thExp by remember { mutableStateOf(false) }
                            val thLbl = scopedTherapiesForPatient.firstOrNull { it.therapyId == filter.therapyId }?.nombre
                                ?: stringResource(R.string.th_cal_all_therapies)
                            ExposedDropdownMenuBox(expanded = thExp, onExpandedChange = { thExp = it }) {
                                OutlinedTextField(
                                    value = thLbl,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.th_cal_therapy_label)) },
                                    trailingIcon = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (filter.therapyId.isBlank()) {
                                                CircularCounterBadge(
                                                    count = scopedTherapiesForPatient.size,
                                                    tone = CounterBadgeTone.NEUTRAL,
                                                    size = CounterBadgeSize.COMPACT,
                                                    showZero = true
                                                )
                                            }
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = thExp)
                                        }
                                    },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(expanded = thExp, onDismissRequest = { thExp = false }) {
                                    DropdownMenuItem(
                                        text = {
                                            LabelWithCounterBadge(
                                                label = stringResource(R.string.th_cal_all_therapies),
                                                count = scopedTherapiesForPatient.size,
                                                tone = CounterBadgeTone.NEUTRAL,
                                                size = CounterBadgeSize.COMPACT,
                                                showZero = true
                                            )
                                        },
                                        onClick = { onFilterChange(filter.copy(therapyId = "")); thExp = false }
                                    )
                                    scopedTherapiesForPatient.forEach { th ->
                                        DropdownMenuItem(
                                            text = { Text("${th.nombre} (${stringResource(therapyStatusLabelRes(TherapyEngine.parseTherapyStatus(th.status)))})") },
                                            onClick = { onFilterChange(filter.copy(therapyId = th.therapyId)); thExp = false }
                                        )
                                    }
                                }
                            }
                        }

                        // Profesional dropdown
                        if (availableTherapists.isNotEmpty()) {
                            var profExp by remember { mutableStateOf(false) }
                            val profLbl = filter.therapistName.ifBlank { stringResource(R.string.th_cal_all_profs) }
                            ExposedDropdownMenuBox(expanded = profExp, onExpandedChange = { profExp = it }) {
                                OutlinedTextField(
                                    value = profLbl,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.th_cal_prof_label)) },
                                    trailingIcon = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (filter.therapistName.isBlank()) {
                                                CircularCounterBadge(
                                                    count = availableTherapists.size,
                                                    tone = CounterBadgeTone.NEUTRAL,
                                                    size = CounterBadgeSize.COMPACT,
                                                    showZero = true
                                                )
                                            }
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = profExp)
                                        }
                                    },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                ExposedDropdownMenu(expanded = profExp, onDismissRequest = { profExp = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.th_cal_all_profs)) }, onClick = { onFilterChange(filter.copy(therapistName = "")); profExp = false })
                                    availableTherapists.forEach { prof ->
                                        DropdownMenuItem(
                                            text = { Text(prof) },
                                            onClick = { onFilterChange(filter.copy(therapistName = prof)); profExp = false }
                                        )
                                    }
                                }
                            }
                        }

                        // Día de la semana y fecha
                        Text(stringResource(R.string.th_cal_day_of_week), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = filter.dayOfWeek == null,
                                onClick = { onFilterChange(filter.copy(dayOfWeek = null)) },
                                label = { Text(stringResource(R.string.tr_list_filter_all), style = MaterialTheme.typography.labelSmall) }
                            )
                            (1..7).forEach { d ->
                                FilterChip(
                                    selected = filter.dayOfWeek == d,
                                    onClick = { onFilterChange(filter.copy(dayOfWeek = if (filter.dayOfWeek == d) null else d)) },
                                    label = { Text(TherapyEngine.dayNumberLabel(d), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (filter.dateIso.isBlank()) stringResource(R.string.th_cal_filter_specific_date) else DateTimeUtils.formatDateDisplay(filter.dateIso),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (filter.dateIso.isNotBlank()) {
                                IconButton(onClick = { onFilterChange(filter.copy(dateIso = "")) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.th_cal_remove_date_desc), modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        // Horario (franja + filtro hora)
                        Text(stringResource(R.string.th_cal_time_label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AgendaTimeBucket.entries.forEach { bucket ->
                                FilterChip(
                                    selected = filter.timeBucket == bucket,
                                    onClick = { onFilterChange(filter.copy(timeBucket = bucket)) },
                                    label = { Text(stringResource(agendaTimeBucketLabelRes(bucket)), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        com.feliz.medfamilia.ui.components.MedTimeSelectorField(
                            label = stringResource(R.string.th_cal_filter_by_time),
                            timeHhMm = filter.hourQuery,
                            onTimeSelected = { onFilterChange(filter.copy(hourQuery = it)) },
                            allowClear = true,
                            placeholder = stringResource(R.string.th_cal_any_time),
                            dialogTitle = stringResource(R.string.th_cal_filter_time_dialog),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Estado de la sesión
                        Text(stringResource(R.string.th_cal_session_status), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val allLbl = stringResource(R.string.tr_list_filter_all)
                            FilterChip(
                                selected = filter.sessionStatus == "",
                                onClick = { onFilterChange(filter.copy(sessionStatus = "")) },
                                label = { Text(allLbl, style = MaterialTheme.typography.labelSmall) }
                            )
                            TherapySessionStatus.entries.forEach { st ->
                                FilterChip(
                                    selected = filter.sessionStatus == st.name,
                                    onClick = { onFilterChange(filter.copy(sessionStatus = st.name)) },
                                    label = { Text(stringResource(therapySessionStatusLabelRes(st)), style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        if (filter.hasActiveFilters) {
                            TextButton(
                                onClick = {
                                    onFilterChange(PatientTherapyAgendaFilter(patientId = filter.patientId, patientNameFallback = filter.patientNameFallback))
                                }
                            ) {
                                Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.th_cal_clear_agenda_filters))
                            }
                        }
                    }
                }
            }
        }

        // Schedule Overlap Conflict Warning Banner
        if (conflicts.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TherapyAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, TherapyAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = TherapyAmber)
                            LabelWithCounterBadge(
                                label = stringResource(R.string.th_cal_conflicts_header),
                                count = conflicts.size,
                                tone = CounterBadgeTone.WARNING,
                                size = CounterBadgeSize.STANDARD,
                                textStyle = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                textColor = TherapyAmber,
                                maxLines = 2,
                                fillTextWeight = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            stringResource(R.string.th_cal_conflicts_desc),
                            style = MaterialTheme.typography.bodySmall
                        )
                        conflicts.take(5).forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "• ${c.dayOfWeekLabel} ${DateTimeUtils.formatDateDisplay(c.dateIso)} (${c.overlapStartTime}-${c.overlapEndTime}): ${c.therapyAName} [${c.timeRangeA}] ↔ ${c.therapyBName} [${c.timeRangeB}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { onEditSession(c.sessionBId) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    ActionButtonLabel(stringResource(R.string.th_cal_reschedule_btn), Icons.Default.EditCalendar, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = TherapyAccentTeal, modifier = Modifier.size(38.dp))
                        Text(stringResource(R.string.th_cal_empty_agenda_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.th_cal_empty_agenda_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Table header banner
            item {
                val headerFg = if (com.feliz.medfamilia.ui.theme.MedTheme.isDark) MaterialTheme.colorScheme.onSecondary else Color.White
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TherapyAccentTeal,
                    contentColor = headerFg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.th_cal_col_day_time), color = headerFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                        Text(stringResource(R.string.th_cal_therapy_label), color = headerFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
                        Text(stringResource(R.string.th_cal_prof_label), color = headerFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    }
                }
            }

            items(rows, key = { it.session.sessionId }) { row ->
                ConsolidatedAgendaRowCard(
                    row = row,
                    onOpenTherapy = onOpenTherapy,
                    onEditSession = onEditSession
                )
            }
        }
    }
}

@Composable
private fun ConsolidatedAgendaRowCard(
    row: PatientTherapyAgendaRow,
    onOpenTherapy: (String) -> Unit,
    onEditSession: (String) -> Unit
) {
    val statusColor = when (row.status) {
        TherapySessionStatus.COMPLETED -> TherapySuccessGreen
        TherapySessionStatus.NOT_COMPLETED -> TherapyDangerRed
        TherapySessionStatus.CANCELLED -> MaterialTheme.colorScheme.outline
        TherapySessionStatus.RESCHEDULED -> TherapyAmber
        TherapySessionStatus.PENDING -> TherapyAccentTeal
    }
    val borderColor = if (row.hasConflict) TherapyAmber else TherapyAccentTeal.copy(alpha = 0.25f)

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (row.hasConflict) 1.5.dp else 1.dp, borderColor),
        colors = if (row.hasConflict) {
            CardDefaults.cardColors(
                containerColor = TherapyAmber.copy(alpha = 0.06f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        } else {
            CardDefaults.cardColors()
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenTherapy(row.session.therapyId) }
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1.1f)) {
                    Text(
                        row.dayOfWeekLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = TherapyAccentTeal
                    )
                    Text(
                        row.timeRangeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (row.dateDisplay.isNotBlank()) {
                        Text(
                            row.dateDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(modifier = Modifier.weight(1.4f).padding(horizontal = 6.dp)) {
                    Text(
                        row.therapyName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.patientName.isNotBlank()) {
                        Text(
                            row.patientName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val thState = row.therapy?.let { TherapyEngine.parseTherapyStatus(it.status) }
                    if (thState != null && thState != TherapyStatus.ACTIVE) {
                        Text(
                            stringResource(R.string.th_cal_program_prefix, stringResource(therapyStatusLabelRes(thState))),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (thState == TherapyStatus.PAUSED) TherapyAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        row.therapistName.ifBlank { stringResource(R.string.th_cal_unassigned) },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                        Text(
                            stringResource(therapySessionStatusLabelRes(row.status)),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (row.hasConflict) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TherapyAmber.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = TherapyAmber, modifier = Modifier.size(14.dp))
                        Text(
                            stringResource(R.string.th_cal_overlap_with, row.conflictingWithNames.joinToString(", ")),
                            style = MaterialTheme.typography.labelSmall,
                            color = TherapyAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onEditSession(row.session.sessionId) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.th_cal_reschedule_session), style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = { onOpenTherapy(row.session.therapyId) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    ActionButtonLabel(stringResource(R.string.th_cal_open_therapy), Icons.AutoMirrored.Filled.OpenInNew, iconSize = 15.dp, spacing = 4.dp, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DateNavigatorHeader(
    label: String,
    onPrev: () -> Unit,
    onToday: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPrev) { Icon(Icons.Default.ChevronLeft, contentDescription = stringResource(R.string.th_cal_nav_prev)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onToday) {
            ActionButtonLabel(stringResource(R.string.th_cal_nav_today), Icons.Default.Today, iconSize = 15.dp, spacing = 3.dp, style = MaterialTheme.typography.labelSmall)
        }
        IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, contentDescription = stringResource(R.string.th_cal_nav_next)) }
    }
}

@Composable
private fun EventListView(
    events: List<IntegratedCalendarEvent>,
    emptyMsg: String,
    onOpenTherapy: (String) -> Unit,
    onEditSession: (String) -> Unit,
    showDateHeader: Boolean = false
) {
    if (events.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(emptyMsg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(events, key = { it.id }) { ev ->
            CalendarEventCard(
                event = ev,
                showDate = showDateHeader,
                onOpenTherapy = onOpenTherapy,
                onEditSession = onEditSession
            )
        }
    }
}

@Composable
private fun CalendarEventCard(
    event: IntegratedCalendarEvent,
    showDate: Boolean,
    onOpenTherapy: (String) -> Unit,
    onEditSession: (String) -> Unit
) {
    val accent = if (event.isTherapy) TherapyAccentTeal else AppointmentAccentBlue
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (event.isTherapy && event.therapyId.isNotBlank()) onOpenTherapy(event.therapyId) }
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
            Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.14f)) {
                        Text(
                            stringResource(if (event.isTherapy) R.string.th_cal_badge_therapy else R.string.th_cal_badge_appt),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        event.statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
                Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val timeStr = if (showDate) {
                    "${DateTimeUtils.formatDateDisplay(event.isoDate)} · ${event.startTime} - ${event.endTime}"
                } else {
                    "${event.startTime} - ${event.endTime}"
                }
                Text(timeStr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                if (event.subtitle.isNotBlank()) {
                    Text(event.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val extra = listOf(event.therapistOrDoctor, event.location).filter { it.isNotBlank() }.joinToString(" · ")
                if (extra.isNotBlank()) {
                    Text(extra, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (event.isTherapy && event.sessionId.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        TextButton(
                            onClick = { onEditSession(event.sessionId) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.th_cal_edit_reschedule), style = MaterialTheme.typography.labelSmall)
                        }
                        if (event.therapyId.isNotBlank()) {
                            TextButton(
                                onClick = { onOpenTherapy(event.therapyId) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.th_cal_open_therapy),
                                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                                    iconSize = 15.dp,
                                    spacing = 4.dp,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TherapySessionScheduleDialog(
    session: TherapySession,
    existingSessions: List<TherapySession> = emptyList(),
    therapiesById: Map<String, Therapy> = emptyMap(),
    onDismiss: () -> Unit,
    onSave: (TherapySession) -> Unit
) {
    val context = LocalContext.current
    var dateIso by remember(session.sessionId) { mutableStateOf(session.scheduledDate) }
    var startTime by remember(session.sessionId) { mutableStateOf(session.startTime) }
    var durStr by remember(session.sessionId) { mutableStateOf(session.plannedDurationMinutes.toString()) }
    var location by remember(session.sessionId) { mutableStateOf(session.locationSummary) }
    var showDatePicker by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    val projectedConflicts = remember(dateIso, startTime, durStr, existingSessions, therapiesById) {
        val parsed = DateTimeUtils.parseHourMinuteOrNull(startTime)
        if (parsed == null || existingSessions.isEmpty()) emptyList() else {
            val normStart = String.format(Locale.US, "%02d:%02d", parsed.hour, parsed.minute)
            val dur = durStr.toIntOrNull()?.coerceIn(5, 600) ?: session.plannedDurationMinutes
            val normEnd = TherapyEngine.calculateEndTime(normStart, dur)
            val candidate = session.copy(scheduledDate = dateIso, startTime = normStart, endTime = normEnd, plannedDurationMinutes = dur)
            val simulated = existingSessions.filterNot { it.sessionId == session.sessionId } + candidate
            PatientTherapyConsolidationEngine.detectSessionConflicts(simulated, therapiesById)
                .filter { it.sessionAId == session.sessionId || it.sessionBId == session.sessionId }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        title = { Text(stringResource(R.string.th_cal_edit_session_title, session.sessionNumber), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.th_cal_edit_session_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                com.feliz.medfamilia.ui.components.MedDateSelectorField(
                    label = stringResource(R.string.th_cal_session_date_req),
                    isoDate = dateIso,
                    onDateSelected = { dateIso = it },
                    modifier = Modifier.fillMaxWidth()
                )
                com.feliz.medfamilia.ui.components.MedTimeSelectorField(
                    label = stringResource(R.string.th_cal_start_time_req),
                    timeHhMm = startTime,
                    onTimeSelected = { startTime = it; err = null },
                    dialogTitle = stringResource(R.string.th_cal_start_time_dialog),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = durStr,
                    onValueChange = { if (it.all { c -> c.isDigit() }) durStr = it },
                    label = { Text(stringResource(R.string.th_cal_duration_min)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(stringResource(R.string.th_cal_location_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (projectedConflicts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TherapyAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, TherapyAmber.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                stringResource(R.string.th_cal_overlap_warning),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TherapyAmber
                            )
                            projectedConflicts.take(3).forEach { c ->
                                val other = if (c.sessionAId == session.sessionId) "${c.therapyBName} (${c.timeRangeB})" else "${c.therapyAName} (${c.timeRangeA})"
                                Text(stringResource(R.string.th_cal_overlap_item, other), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = DateTimeUtils.parseHourMinuteOrNull(startTime)
                    if (parsed == null) {
                        err = context.getString(R.string.th_cal_invalid_time)
                    } else {
                        val normStart = String.format(Locale.US, "%02d:%02d", parsed.hour, parsed.minute)
                        val dur = durStr.toIntOrNull()?.coerceIn(5, 600) ?: session.plannedDurationMinutes
                        val normEnd = TherapyEngine.calculateEndTime(normStart, dur)
                        onSave(
                            session.copy(
                                scheduledDate = dateIso,
                                startTime = normStart,
                                endTime = normEnd,
                                plannedDurationMinutes = dur,
                                locationSummary = location.trim()
                            )
                        )
                    }
                },
                colors = therapyAccentButtonColors()
            ) { ActionButtonLabel(stringResource(R.string.th_cal_save_session), Icons.Default.Check) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) } }
    )
}

internal fun therapySessionStatusLabelRes(status: TherapySessionStatus): Int = when (status) {
    TherapySessionStatus.PENDING -> R.string.th_sess_pending
    TherapySessionStatus.COMPLETED -> R.string.th_sess_completed
    TherapySessionStatus.NOT_COMPLETED -> R.string.th_sess_not_completed
    TherapySessionStatus.CANCELLED -> R.string.th_sess_cancelled
    TherapySessionStatus.RESCHEDULED -> R.string.th_sess_rescheduled
}

internal fun agendaTimeBucketLabelRes(bucket: AgendaTimeBucket): Int = when (bucket) {
    AgendaTimeBucket.ALL -> R.string.th_bucket_all
    AgendaTimeBucket.MORNING -> R.string.th_bucket_morning
    AgendaTimeBucket.AFTERNOON -> R.string.th_bucket_afternoon
    AgendaTimeBucket.EVENING -> R.string.th_bucket_evening
}
