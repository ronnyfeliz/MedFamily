package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.LabelWithCounterBadge
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedBrandBlue
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.ContactActions
import com.feliz.medfamilia.util.DirectoryExportScope
import com.feliz.medfamilia.util.DirectoryValidators
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.ExportOutputResult
import com.feliz.medfamilia.util.MedicalDirectoryExporter
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DirectoryTab(@param:StringRes val labelRes: Int) {
    DOCTORS(R.string.mdir_tab_doctors),
    PHARMACIES(R.string.mdir_tab_pharmacies),
    FACILITIES(R.string.mdir_tab_facilities)
}

@StringRes
internal fun exportFormatLabelRes(format: ExportFormat): Int = when (format) {
    ExportFormat.PNG -> R.string.exp_fmt_png
    ExportFormat.PDF -> R.string.exp_fmt_pdf
    ExportFormat.EXCEL -> R.string.exp_fmt_excel
    ExportFormat.CSV -> R.string.exp_fmt_csv
    ExportFormat.JSON -> R.string.exp_fmt_json
    ExportFormat.TXT -> R.string.exp_fmt_txt
}

@StringRes
private fun directoryExportScopeLabelRes(scope: DirectoryExportScope): Int = when (scope) {
    DirectoryExportScope.CURRENT_FILTERED -> R.string.mdir_scope_filtered_label
    DirectoryExportScope.COMPLETE_ALL -> R.string.mdir_scope_complete_label
    DirectoryExportScope.BY_SPECIALTY -> R.string.mdir_scope_specialty_label
    DirectoryExportScope.BY_FACILITY -> R.string.mdir_scope_facility_label
    DirectoryExportScope.SELECTED_RECORDS -> R.string.mdir_scope_selected_label
}

@StringRes
private fun directoryExportScopeDescRes(scope: DirectoryExportScope): Int = when (scope) {
    DirectoryExportScope.CURRENT_FILTERED -> R.string.mdir_scope_filtered_desc
    DirectoryExportScope.COMPLETE_ALL -> R.string.mdir_scope_complete_desc
    DirectoryExportScope.BY_SPECIALTY -> R.string.mdir_scope_specialty_desc
    DirectoryExportScope.BY_FACILITY -> R.string.mdir_scope_facility_desc
    DirectoryExportScope.SELECTED_RECORDS -> R.string.mdir_scope_selected_desc
}

private data class DirectoryDeleteTarget(
    val title: String,
    val name: String,
    val message: String,
    val consequences: String,
    val action: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicalDirectoryScreen(
    onBack: () -> Unit,
    initialDoctorId: String = ""
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val repo = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(DirectoryTab.DOCTORS) }
    var catalogs by remember { mutableStateOf(DirectoryCatalogs()) }
    var doctors by remember { mutableStateOf<List<DoctorContact>>(emptyList()) }
    var pharmacies by remember { mutableStateOf<List<PharmacyContact>>(emptyList()) }
    var facilities by remember { mutableStateOf<List<HealthFacilityContact>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var favOnly by remember { mutableStateOf(false) }
    var recentOnly by remember { mutableStateOf(false) }
    var sortAlpha by remember { mutableStateOf(true) }
    var specialtyFilter by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("") }
    var natureFilter by remember { mutableStateOf("") }

    var editingDoctor by remember { mutableStateOf<DoctorContact?>(null) }
    var editingPharmacy by remember { mutableStateOf<PharmacyContact?>(null) }
    var editingFacility by remember { mutableStateOf<HealthFacilityContact?>(null) }
    var showDoctorForm by remember { mutableStateOf(false) }
    var showPharmacyForm by remember { mutableStateOf(false) }
    var showFacilityForm by remember { mutableStateOf(false) }
    var detailDoctor by remember { mutableStateOf<DoctorContact?>(null) }
    var detailPharmacy by remember { mutableStateOf<PharmacyContact?>(null) }
    var detailFacility by remember { mutableStateOf<HealthFacilityContact?>(null) }
    var confirmDelete by remember { mutableStateOf<DirectoryDeleteTarget?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var lastExportSuccess by remember { mutableStateOf<Pair<ExportOutputResult, ExportFormat>?>(null) }

    fun reload() {
        scope.launch {
            loading = true
            catalogs = repo.getDirectoryCatalogs()
            doctors = repo.getDoctors()
            pharmacies = repo.getPharmacies()
            facilities = repo.getFacilities()
            loading = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    var handledInitialDoctor by remember(initialDoctorId) { mutableStateOf(false) }

    fun showErr(msg: String) { Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    fun showOk(msg: String) { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(initialDoctorId, doctors, loading) {
        if (!loading && initialDoctorId.isNotBlank() && !handledInitialDoctor) {
            handledInitialDoctor = true
            val match = doctors.firstOrNull { it.doctorId == initialDoctorId }
            if (match != null) {
                tab = DirectoryTab.DOCTORS
                detailDoctor = match
            } else {
                showErr(context.getString(R.string.mdir_prof_unavailable))
            }
        }
    }

    val q = query.trim().lowercase()
    val recentCutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000

    val filteredDoctors = remember(doctors, q, favOnly, recentOnly, sortAlpha, specialtyFilter) {
        com.feliz.medfamilia.util.DirectoryFilters.filterDoctors(doctors, query, favOnly, recentOnly, sortAlpha, specialtyFilter)
    }
    val filteredPharmacies = remember(pharmacies, q, favOnly, recentOnly, sortAlpha) {
        com.feliz.medfamilia.util.DirectoryFilters.filterPharmacies(pharmacies, query, favOnly, recentOnly, sortAlpha)
    }
    val filteredFacilities = remember(facilities, q, favOnly, recentOnly, sortAlpha, typeFilter, natureFilter) {
        com.feliz.medfamilia.util.DirectoryFilters.filterFacilities(facilities, query, favOnly, recentOnly, sortAlpha, typeFilter, natureFilter)
    }

    if (confirmDelete != null) {
        val target = confirmDelete!!
        ConfirmDestructiveDialog(
            visible = true,
            title = target.title,
            itemDescription = target.name,
            message = target.message,
            consequences = target.consequences,
            confirmLabel = stringResource(R.string.action_delete),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                SoundManager.playClick(context)
                target.action()
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null }
        )
    }

    if (showDoctorForm) {
        DoctorFormDialog(initial = editingDoctor, catalogs = catalogs, facilities = facilities,
            onDismiss = { showDoctorForm = false; editingDoctor = null },
            onSaveCatalogs = { c -> scope.launch { repo.saveDirectoryCatalogs(c); catalogs = repo.getDirectoryCatalogs() } },
            onSave = { item -> scope.launch {
                val res = repo.saveDoctor(item)
                if (res.isSuccess) { showOk(context.getString(R.string.mdir_doctor_saved)); showDoctorForm = false; editingDoctor = null; reload() }
                else showErr(res.exceptionOrNull()?.message ?: context.getString(R.string.mdir_save_failed))
            } })
    }
    if (showPharmacyForm) {
        PharmacyFormDialog(initial = editingPharmacy, existingPharmacies = pharmacies, catalogs = catalogs,
            onDismiss = { showPharmacyForm = false; editingPharmacy = null },
            onSave = { item -> scope.launch {
                val res = repo.savePharmacy(item)
                if (res.isSuccess) { showOk(context.getString(R.string.mdir_pharmacy_saved)); showPharmacyForm = false; editingPharmacy = null; reload() }
                else showErr(res.exceptionOrNull()?.message ?: context.getString(R.string.mdir_save_failed))
            } })
    }
    if (showFacilityForm) {
        FacilityFormDialog(initial = editingFacility, catalogs = catalogs,
            onDismiss = { showFacilityForm = false; editingFacility = null },
            onSaveCatalogs = { c -> scope.launch { repo.saveDirectoryCatalogs(c); catalogs = repo.getDirectoryCatalogs() } },
            onSave = { item -> scope.launch {
                val res = repo.saveFacility(item)
                if (res.isSuccess) { showOk(context.getString(R.string.mdir_facility_saved)); showFacilityForm = false; editingFacility = null; reload() }
                else showErr(res.exceptionOrNull()?.message ?: context.getString(R.string.mdir_save_failed))
            } })
    }

    if (detailDoctor != null) {
        val d = detailDoctor!!
        DoctorDetailDialog(d = d, facilities = facilities, onDismiss = { detailDoctor = null },
            onEdit = { detailDoctor = null; editingDoctor = d; showDoctorForm = true },
            onDelete = {
                val item = d
                confirmDelete = DirectoryDeleteTarget(
                    title = context.getString(R.string.mdir_del_doctor_title),
                    name = item.fullName,
                    message = context.getString(R.string.mdir_del_doctor_msg),
                    consequences = context.getString(R.string.mdir_del_doctor_cons)
                ) {
                    scope.launch { repo.deleteDoctor(item.doctorId); showOk(context.getString(R.string.mdir_doctor_deleted)); detailDoctor = null; reload() }
                }
            })
    }

    if (detailPharmacy != null) {
        val p = detailPharmacy!!
        PharmacyDetailDialog(p = p, pharmacies = pharmacies, onDismiss = { detailPharmacy = null },
            onEdit = { detailPharmacy = null; editingPharmacy = p; showPharmacyForm = true },
            onDelete = {
                val item = p
                confirmDelete = DirectoryDeleteTarget(
                    title = context.getString(R.string.mdir_del_pharmacy_title),
                    name = item.commercialName,
                    message = context.getString(R.string.mdir_del_pharmacy_msg),
                    consequences = context.getString(R.string.mdir_del_pharmacy_cons)
                ) {
                    scope.launch { repo.deletePharmacy(item.pharmacyId); showOk(context.getString(R.string.mdir_pharmacy_deleted)); detailPharmacy = null; reload() }
                }
            })
    }

    if (detailFacility != null) {
        val f = detailFacility!!
        FacilityDetailDialog(f = f, doctors = doctors, onDismiss = { detailFacility = null },
            onEdit = { detailFacility = null; editingFacility = f; showFacilityForm = true },
            onDelete = {
                val item = f
                confirmDelete = DirectoryDeleteTarget(
                    title = context.getString(R.string.mdir_del_facility_title),
                    name = item.name,
                    message = context.getString(R.string.mdir_del_facility_msg),
                    consequences = context.getString(R.string.mdir_del_facility_cons)
                ) {
                    scope.launch { repo.deleteFacility(item.facilityId); showOk(context.getString(R.string.mdir_facility_deleted)); detailFacility = null; reload() }
                }
            })
    }

    if (showExportDialog) {
        DirectoryExportDialog(
            allDoctors = doctors,
            allFacilities = facilities,
            allPharmacies = pharmacies,
            filteredDoctors = filteredDoctors,
            filteredFacilities = filteredFacilities,
            filteredPharmacies = filteredPharmacies,
            activeTab = tab,
            activeFilterDescription = buildList {
                if (query.isNotBlank()) add(context.getString(R.string.mdir_flt_search, query.trim()))
                if (favOnly) add(context.getString(R.string.mdir_flt_fav_only))
                if (recentOnly) add(context.getString(R.string.mdir_flt_recent))
                if (tab == DirectoryTab.DOCTORS && specialtyFilter.isNotBlank()) add(context.getString(R.string.mdir_flt_specialty, specialtyFilter))
                if (tab == DirectoryTab.FACILITIES && typeFilter.isNotBlank()) add(context.getString(R.string.mdir_flt_type, typeFilter))
                if (tab == DirectoryTab.FACILITIES && natureFilter.isNotBlank()) add(context.getString(R.string.mdir_flt_nature, natureFilter))
            }.joinToString(" · ").ifBlank { context.getString(R.string.mdir_flt_tab_default, context.getString(tab.labelRes)) },
            initialSelectedIds = selectedIds,
            availableSpecialties = (doctors.mapNotNull { it.specialty.trim().takeIf(String::isNotBlank) } + catalogs.specialties).distinct().sorted(),
            repo = repo,
            onDismiss = { showExportDialog = false },
            onExportSuccess = { output, format ->
                showExportDialog = false
                lastExportSuccess = output to format
            }
        )
    }

    lastExportSuccess?.let { (result, fmt) ->
        AlertDialog(
            onDismissRequest = { lastExportSuccess = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(stringResource(R.string.mdir_exp_done_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(result.message, style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.mdir_exp_done_file, result.fileName), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = {
                Button(onClick = { MedicalDirectoryExporter.shareExportedDirectory(context, result, fmt) }) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.mdir_share_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { lastExportSuccess = null }) { ActionButtonLabel(stringResource(R.string.action_done), Icons.Default.Check) }
            }
        )
    }


    AppBackground {
        Scaffold(containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.mdir_title), fontWeight = FontWeight.SemiBold) },
                    navigationIcon = { IconButton(onClick = { SoundManager.playClick(context); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) } },
                    actions = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        }) {
                            Icon(
                                Icons.Default.Checklist,
                                contentDescription = stringResource(R.string.mdir_select_cd),
                                tint = if (selectionMode) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(
                            onClick = {
                                SoundManager.playClick(context)
                                showExportDialog = true
                            },
                            enabled = !loading && (doctors.isNotEmpty() || facilities.isNotEmpty() || pharmacies.isNotEmpty())
                        ) {
                            Icon(Icons.Default.Download, contentDescription = stringResource(R.string.mdir_export_cd))
                        }
                        ContextualHelpIcon(topic = HelpTopic.MEDICAL_DIRECTORY)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = {
                    SoundManager.playClick(context)
                    when (tab) { DirectoryTab.DOCTORS -> { editingDoctor = null; showDoctorForm = true }
                        DirectoryTab.PHARMACIES -> { editingPharmacy = null; showPharmacyForm = true }
                        DirectoryTab.FACILITIES -> { editingFacility = null; showFacilityForm = true } }
                }) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.mdir_add_cd)) }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScrollableTabRow(selectedTabIndex = tab.ordinal, containerColor = Color.Transparent, edgePadding = 0.dp, divider = {}) {
                    DirectoryTab.entries.forEachIndexed { i, t ->
                        Tab(selected = tab.ordinal == i, onClick = { tab = t }, text = { Text(stringResource(t.labelRes), maxLines = 1) })
                    }
                }

                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = {
                        Text(
                            stringResource(
                                when (tab) {
                                    DirectoryTab.DOCTORS -> R.string.mdir_search_doctors
                                    DirectoryTab.PHARMACIES -> R.string.mdir_search_pharmacies
                                    DirectoryTab.FACILITIES -> R.string.mdir_search_facilities
                                }
                            )
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(12.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = favOnly, onClick = { favOnly = !favOnly }, label = { Text(stringResource(R.string.mdir_favorites_chip)) }, leadingIcon = { Icon(Icons.Default.Star, null, modifier = Modifier.size(16.dp)) })
                    FilterChip(selected = recentOnly, onClick = { recentOnly = !recentOnly }, label = { Text(stringResource(R.string.mdir_recent_chip)) })
                    FilterChip(selected = sortAlpha, onClick = { sortAlpha = !sortAlpha }, label = { Text(stringResource(if (sortAlpha) R.string.mdir_sort_az else R.string.mdir_recent_chip)) }, leadingIcon = { Icon(Icons.Default.SortByAlpha, null, modifier = Modifier.size(16.dp)) })
                }

                when (tab) {
                    DirectoryTab.DOCTORS -> {
                        if (catalogs.specialties.isNotEmpty()) {
                            var expanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                                OutlinedTextField(value = specialtyFilter.ifBlank { stringResource(R.string.mdir_all_specialties) }, onValueChange = {}, readOnly = true,
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), label = { Text(stringResource(R.string.mdir_specialty_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
                                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.mdir_all_specialties)) }, onClick = { specialtyFilter = ""; expanded = false })
                                    catalogs.specialties.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { specialtyFilter = s; expanded = false }) }
                                }
                            }
                        }
                    }
                    DirectoryTab.FACILITIES -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            var tExp by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = tExp, onExpandedChange = { tExp = !tExp }, modifier = Modifier.weight(1f)) {
                                OutlinedTextField(value = typeFilter.ifBlank { stringResource(R.string.mdir_type_label) }, onValueChange = {}, readOnly = true, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true),
                                    label = { Text(stringResource(R.string.mdir_type_label)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(tExp) })
                                ExposedDropdownMenu(expanded = tExp, onDismissRequest = { tExp = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.mdir_all_masc)) }, onClick = { typeFilter = ""; tExp = false })
                                    catalogs.facilityTypes.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { typeFilter = s; tExp = false }) }
                                }
                            }
                            var nExp by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(expanded = nExp, onExpandedChange = { nExp = !nExp }, modifier = Modifier.weight(1f)) {
                                OutlinedTextField(value = natureFilter.ifBlank { stringResource(R.string.mdir_nature_label) }, onValueChange = {}, readOnly = true, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true),
                                    label = { Text(stringResource(R.string.mdir_nature_label)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(nExp) })
                                ExposedDropdownMenu(expanded = nExp, onDismissRequest = { nExp = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.mdir_all_fem)) }, onClick = { natureFilter = ""; nExp = false })
                                    catalogs.facilityNatures.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { natureFilter = s; nExp = false }) }
                                }
                            }
                        }
                    }
                    else -> {}
                }

                if (selectionMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                stringResource(R.string.mdir_selected_count, selectedIds.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { selectedIds = emptySet() }) {
                                    ActionButtonLabel(stringResource(R.string.mdir_clear_btn), Icons.Default.FilterAltOff, iconSize = 15.dp, spacing = 4.dp)
                                }
                                Button(
                                    onClick = { showExportDialog = true },
                                    enabled = selectedIds.isNotEmpty()
                                ) {
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.mdir_export_btn),
                                        count = selectedIds.size,
                                        leadingIcon = MedIcons.Download,
                                        tone = CounterBadgeTone.TEAL,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true
                                    )
                                }
                            }
                        }
                    }
                }

                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val empty = when (tab) {
                        DirectoryTab.DOCTORS -> filteredDoctors.isEmpty()
                        DirectoryTab.PHARMACIES -> filteredPharmacies.isEmpty()
                        DirectoryTab.FACILITIES -> filteredFacilities.isEmpty()
                    }
                    if (empty) {
                        val hasAnyRecordsInTab = when (tab) {
                            DirectoryTab.DOCTORS -> doctors.isNotEmpty()
                            DirectoryTab.PHARMACIES -> pharmacies.isNotEmpty()
                            DirectoryTab.FACILITIES -> facilities.isNotEmpty()
                        }
                        val hasActiveFilters = query.isNotBlank() || favOnly || recentOnly ||
                            (tab == DirectoryTab.DOCTORS && specialtyFilter.isNotBlank()) ||
                            (tab == DirectoryTab.FACILITIES && (typeFilter.isNotBlank() || natureFilter.isNotBlank()))
                        val categoryIcon = when (tab) {
                            DirectoryTab.DOCTORS -> Icons.Default.Person
                            DirectoryTab.PHARMACIES -> Icons.Default.LocalPharmacy
                            DirectoryTab.FACILITIES -> Icons.Default.LocalHospital
                        }
                        val noRecordsSubtitle = stringResource(
                            when (tab) {
                                DirectoryTab.DOCTORS -> R.string.mdir_empty_doctors_sub
                                DirectoryTab.PHARMACIES -> R.string.mdir_empty_pharmacies_sub
                                DirectoryTab.FACILITIES -> R.string.mdir_empty_facilities_sub
                            }
                        )
                        val isOnlyFavFilter = favOnly && query.isBlank() && !recentOnly &&
                            (tab != DirectoryTab.DOCTORS || specialtyFilter.isBlank()) &&
                            (tab != DirectoryTab.FACILITIES || (typeFilter.isBlank() && natureFilter.isBlank()))

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(bottom = 72.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth()
                            ) {
                                if (!hasAnyRecordsInTab) {
                                    MedEmptyState(
                                        icon = categoryIcon,
                                        title = stringResource(R.string.mdir_empty_records_title),
                                        subtitle = noRecordsSubtitle,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    MedEmptyState(
                                        icon = if (isOnlyFavFilter) Icons.Default.StarBorder else Icons.Default.SearchOff,
                                        title = stringResource(R.string.mdir_empty_results_title),
                                        subtitle = if (isOnlyFavFilter) {
                                            stringResource(R.string.mdir_empty_fav_sub, stringResource(tab.labelRes).lowercase())
                                        } else {
                                            stringResource(R.string.mdir_empty_match_sub)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        actionLabel = if (hasActiveFilters) stringResource(R.string.mdir_clear_filters_btn) else null,
                                        actionIcon = Icons.Default.FilterAltOff,
                                        onAction = if (hasActiveFilters) {
                                            {
                                                query = ""
                                                favOnly = false
                                                recentOnly = false
                                                if (tab == DirectoryTab.DOCTORS) specialtyFilter = ""
                                                if (tab == DirectoryTab.FACILITIES) {
                                                    typeFilter = ""
                                                    natureFilter = ""
                                                }
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                            when (tab) {
                                DirectoryTab.DOCTORS -> items(filteredDoctors, key = { it.doctorId }) { d ->
                                    val checked = d.doctorId in selectedIds
                                    DoctorCard(
                                        d = d,
                                        selectionMode = selectionMode,
                                        isSelected = checked,
                                        onToggleSelect = {
                                            selectedIds = if (checked) selectedIds - d.doctorId else selectedIds + d.doctorId
                                        },
                                        onClick = {
                                            if (selectionMode) {
                                                selectedIds = if (checked) selectedIds - d.doctorId else selectedIds + d.doctorId
                                            } else detailDoctor = d
                                        },
                                        onFav = {
                                            scope.launch {
                                                val newValue = !d.isFavorite
                                                doctors = doctors.map { if (it.doctorId == d.doctorId) it.copy(isFavorite = newValue, updatedAt = System.currentTimeMillis()) else it }
                                                val ok = repo.toggleDoctorFavorite(d.doctorId, newValue)
                                                if (ok == false) { doctors = doctors.map { if (it.doctorId == d.doctorId) it.copy(isFavorite = d.isFavorite) else it }; showErr(context.getString(R.string.mdir_fav_update_err)) }
                                            }
                                        }
                                    )
                                }
                                DirectoryTab.PHARMACIES -> items(filteredPharmacies, key = { it.pharmacyId }) { p ->
                                    val checked = p.pharmacyId in selectedIds
                                    PharmacyCard(
                                        p = p,
                                        selectionMode = selectionMode,
                                        isSelected = checked,
                                        onToggleSelect = {
                                            selectedIds = if (checked) selectedIds - p.pharmacyId else selectedIds + p.pharmacyId
                                        },
                                        onClick = {
                                            if (selectionMode) {
                                                selectedIds = if (checked) selectedIds - p.pharmacyId else selectedIds + p.pharmacyId
                                            } else detailPharmacy = p
                                        },
                                        onFav = {
                                            scope.launch {
                                                val newValue = !p.isFavorite
                                                pharmacies = pharmacies.map { if (it.pharmacyId == p.pharmacyId) it.copy(isFavorite = newValue, updatedAt = System.currentTimeMillis()) else it }
                                                val ok = repo.togglePharmacyFavorite(p.pharmacyId, newValue)
                                                if (ok == false) { pharmacies = pharmacies.map { if (it.pharmacyId == p.pharmacyId) it.copy(isFavorite = p.isFavorite) else it }; showErr(context.getString(R.string.mdir_fav_update_err)) }
                                            }
                                        }
                                    )
                                }
                                DirectoryTab.FACILITIES -> items(filteredFacilities, key = { it.facilityId }) { f ->
                                    val checked = f.facilityId in selectedIds
                                    FacilityCard(
                                        f = f,
                                        selectionMode = selectionMode,
                                        isSelected = checked,
                                        onToggleSelect = {
                                            selectedIds = if (checked) selectedIds - f.facilityId else selectedIds + f.facilityId
                                        },
                                        onClick = {
                                            if (selectionMode) {
                                                selectedIds = if (checked) selectedIds - f.facilityId else selectedIds + f.facilityId
                                            } else detailFacility = f
                                        },
                                        onFav = {
                                            scope.launch {
                                                val newValue = !f.isFavorite
                                                facilities = facilities.map { if (it.facilityId == f.facilityId) it.copy(isFavorite = newValue, updatedAt = System.currentTimeMillis()) else it }
                                                val ok = repo.toggleFacilityFavorite(f.facilityId, newValue)
                                                if (ok == false) { facilities = facilities.map { if (it.facilityId == f.facilityId) it.copy(isFavorite = f.isFavorite) else it }; showErr(context.getString(R.string.mdir_fav_update_err)) }
                                            }
                                        }
                                    )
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
private fun DoctorCard(
    d: DoctorContact,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onClick: () -> Unit,
    onFav: () -> Unit
) {
    val context = LocalContext.current
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)), modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                }
                Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.fullName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(buildString { append(d.specialty); if (d.subspecialty.isNotBlank()) append(" • ${d.subspecialty}") }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onFav) { Icon(if (d.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = stringResource(R.string.mdir_favorite_cd), tint = if (d.isFavorite) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (d.workplaces.isNotEmpty()) Text(stringResource(R.string.mdir_works_at, d.workplaces.joinToString { it.facilityName }), style = MaterialTheme.typography.bodySmall)
            Text(d.primaryPhone, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            QuickActions(phone = d.primaryPhone, whatsapp = d.whatsapp, telegram = d.telegram, instagram = d.instagram, email = d.email)
        }
    }
}

@Composable
private fun PharmacyCard(
    p: PharmacyContact,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onClick: () -> Unit,
    onFav: () -> Unit
) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)), modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                }
                Icon(Icons.Default.LocalPharmacy, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.commercialName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(p.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                IconButton(onClick = onFav) { Icon(if (p.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = stringResource(R.string.mdir_favorite_cd), tint = if (p.isFavorite) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.homeDelivery) AssistChip(onClick = {}, label = { Text(stringResource(R.string.mdir_home_delivery_chip)) })
                if (p.isBranch) AssistChip(onClick = {}, label = { Text(stringResource(R.string.mdir_branch_chip)) })
            }
            Text(p.primaryPhone, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            QuickActions(phone = p.primaryPhone, whatsapp = p.whatsapp, telegram = p.telegram, instagram = p.instagram, email = p.email, address = p.address, website = p.website, lat = p.latitude, lng = p.longitude, mapsUrl = p.mapsUrl)
        }
    }
}

@Composable
private fun FacilityCard(
    f: HealthFacilityContact,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onClick: () -> Unit,
    onFav: () -> Unit
) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)), modifier = Modifier.fillMaxWidth().clickable { onClick() }) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                }
                Icon(Icons.Default.LocalHospital, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("${f.type} • ${f.nature}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onFav) { Icon(if (f.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = stringResource(R.string.mdir_favorite_cd), tint = if (f.isFavorite) MedTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(f.address, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            Text(f.primaryPhone, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            QuickActions(phone = f.primaryPhone, whatsapp = f.whatsapp, telegram = f.telegram, instagram = f.instagram, email = f.email, address = f.address, website = f.website, lat = f.latitude, lng = f.longitude, mapsUrl = f.mapsUrl)
        }
    }
}

@Composable
private fun QuickActions(phone: String = "", whatsapp: String = "", telegram: String = "", instagram: String = "", email: String = "", address: String = "", website: String = "", lat: Double? = null, lng: Double? = null, mapsUrl: String = "") {
    val ctx = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        if (phone.isNotBlank()) IconButton(onClick = { ContactActions.dial(ctx, phone) }) { Icon(Icons.Default.Call, stringResource(R.string.mdir_call_cd), tint = MaterialTheme.colorScheme.primary) }
        if (whatsapp.isNotBlank()) IconButton(onClick = { ContactActions.whatsapp(ctx, whatsapp) }) { Icon(Icons.AutoMirrored.Filled.Chat, "WhatsApp", tint = MedTheme.colors.success) }
        if (telegram.isNotBlank()) IconButton(onClick = { ContactActions.telegram(ctx, telegram) }) { Icon(Icons.AutoMirrored.Filled.Send, "Telegram", tint = MedBrandBlue) }
        if (instagram.isNotBlank()) IconButton(onClick = { ContactActions.instagram(ctx, instagram) }) { Icon(Icons.Default.CameraAlt, "Instagram", tint = MedTheme.colors.socialInstagram) }
        if (email.isNotBlank()) IconButton(onClick = { ContactActions.email(ctx, email) }) { Icon(Icons.Default.Email, stringResource(R.string.mdir_email_label), tint = MaterialTheme.colorScheme.secondary) }
        if (address.isNotBlank() || (lat != null && lng != null) || mapsUrl.isNotBlank()) IconButton(onClick = { ContactActions.maps(ctx, address, lat, lng, mapsUrl) }) { Icon(Icons.Default.LocationOn, stringResource(R.string.mdir_view_location), tint = MedTheme.colors.danger) }
        if (website.isNotBlank()) IconButton(onClick = { ContactActions.website(ctx, website) }) { Icon(Icons.Default.Language, stringResource(R.string.mdir_web_cd), tint = MaterialTheme.colorScheme.tertiary) }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Column { Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary); Text(value, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun DoctorDetailDialog(d: DoctorContact, facilities: List<HealthFacilityContact>, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val linked = facilities.filter { f -> d.workplaces.any { it.facilityId == f.facilityId } || d.workplaceFacilityIds.contains(f.facilityId) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(d.fullName, fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailRow(stringResource(R.string.mdir_specialty_label), listOf(d.specialty, d.subspecialty).filter { it.isNotBlank() }.joinToString(" / "))
            DetailRow(stringResource(R.string.mdir_primary_phone), d.primaryPhone)
            if (d.additionalPhones.isNotEmpty()) DetailRow(stringResource(R.string.mdir_additional_phones), d.additionalPhones.joinToString("\n") { "${it.label}: ${it.number}" })
            DetailRow(stringResource(R.string.mdir_email_label), d.email)
            DetailRow(stringResource(R.string.mdir_prof_address), d.professionalAddress)
            DetailRow(stringResource(R.string.mdir_res_address), d.residenceAddress)
            if (d.workplaces.isNotEmpty()) {
                Text(stringResource(R.string.mdir_workplaces_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                val extTag = stringResource(R.string.mdir_external_tag)
                d.workplaces.forEach { w ->
                    val match = linked.firstOrNull { it.facilityId == w.facilityId }
                    Text("• ${w.facilityName}${if (match != null) " (${match.type})" else if (w.isExternal) extTag else ""}", style = MaterialTheme.typography.bodySmall)
                }
            }
            DetailRow(stringResource(R.string.mdir_notes_label), d.notes)
            QuickActions(phone = d.primaryPhone, whatsapp = d.whatsapp, telegram = d.telegram, instagram = d.instagram, email = d.email)
        }
    }, confirmButton = { TextButton(onClick = onEdit) { ActionButtonLabel(stringResource(R.string.mdir_edit_btn), Icons.Default.Edit, iconSize = 15.dp, spacing = 3.dp) } }, dismissButton = {
        Row {
            TextButton(onClick = onDelete) {
                ActionButtonLabel(stringResource(R.string.action_delete), Icons.Default.DeleteOutline, iconSize = 15.dp, spacing = 3.dp, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 15.dp, spacing = 3.dp) }
        }
    })
}

@Composable
private fun PharmacyDetailDialog(p: PharmacyContact, pharmacies: List<PharmacyContact>, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val branches = pharmacies.filter { it.branchGroupId.isNotBlank() && it.branchGroupId == p.branchGroupId && it.pharmacyId != p.pharmacyId }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(p.commercialName, fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailRow(stringResource(R.string.mdir_legal_name), p.legalName)
            DetailRow(stringResource(R.string.mdir_primary_phone), p.primaryPhone)
            if (p.additionalPhones.isNotEmpty()) DetailRow(stringResource(R.string.mdir_additional_phones), p.additionalPhones.joinToString("\n") { "${it.label}: ${it.number}" })
            DetailRow(stringResource(R.string.mdir_address_label), p.address)
            DetailRow(stringResource(R.string.mdir_locality_label), p.locality)
            DetailRow(stringResource(R.string.mdir_schedule_label), p.schedule)
            DetailRow(stringResource(R.string.mdir_email_label), p.email)
            DetailRow(stringResource(R.string.mdir_website_label), p.website)
            DetailRow(stringResource(R.string.mdir_description_label), p.description)
            if (p.homeDelivery) Text(stringResource(R.string.mdir_offers_delivery), color = MedTheme.colors.success, fontWeight = FontWeight.SemiBold)
            if (branches.isNotEmpty()) {
                Text(stringResource(R.string.mdir_branches_group), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                branches.forEach { b -> Text("• ${b.commercialName} - ${b.address}", style = MaterialTheme.typography.bodySmall) }
            }
            QuickActions(phone = p.primaryPhone, whatsapp = p.whatsapp, telegram = p.telegram, instagram = p.instagram, email = p.email, address = p.address, website = p.website, lat = p.latitude, lng = p.longitude, mapsUrl = p.mapsUrl)
            if (p.mapsUrl.isNotBlank() || p.address.isNotBlank() || (p.latitude != null && p.longitude != null)) {
                OutlinedButton(onClick = { ContactActions.maps(ctx, p.address, p.latitude, p.longitude, p.mapsUrl) }) {
                    Icon(Icons.Default.LocationOn, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mdir_view_location))
                }
            }
            if (p.mapsUrl.isNotBlank()) DetailRow(stringResource(R.string.mdir_maps_link), p.mapsUrl)
        }
    }, confirmButton = { TextButton(onClick = onEdit) { ActionButtonLabel(stringResource(R.string.mdir_edit_btn), Icons.Default.Edit, iconSize = 15.dp, spacing = 3.dp) } }, dismissButton = {
        Row {
            TextButton(onClick = onDelete) {
                ActionButtonLabel(stringResource(R.string.action_delete), Icons.Default.DeleteOutline, iconSize = 15.dp, spacing = 3.dp, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 15.dp, spacing = 3.dp) }
        }
    })
}

@Composable
private fun FacilityDetailDialog(f: HealthFacilityContact, doctors: List<DoctorContact>, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val associatedDoctors = doctors.filter { d -> d.workplaces.any { it.facilityId == f.facilityId } || d.workplaceFacilityIds.contains(f.facilityId) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(f.name, fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailRow(stringResource(R.string.mdir_type_label), f.type)
            DetailRow(stringResource(R.string.mdir_nature_label), f.nature)
            DetailRow(stringResource(R.string.mdir_address_label), f.address)
            DetailRow(stringResource(R.string.mdir_locality_label), f.locality)
            DetailRow(stringResource(R.string.mdir_primary_phone), f.primaryPhone)
            if (f.additionalPhones.isNotEmpty()) DetailRow(stringResource(R.string.mdir_additional_phones), f.additionalPhones.joinToString("\n") { "${it.label}: ${it.number}" })
            DetailRow(stringResource(R.string.mdir_schedule_label), f.schedule)
            DetailRow(stringResource(R.string.mdir_email_label), f.email)
            DetailRow(stringResource(R.string.mdir_website_label), f.website)
            DetailRow(stringResource(R.string.mdir_description_label), f.description)
            if (associatedDoctors.isNotEmpty()) {
                Text(stringResource(R.string.mdir_assoc_profs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                associatedDoctors.forEach { d -> Text("• ${d.fullName} (${d.specialty})", style = MaterialTheme.typography.bodySmall) }
            }
            QuickActions(phone = f.primaryPhone, whatsapp = f.whatsapp, telegram = f.telegram, instagram = f.instagram, email = f.email, address = f.address, website = f.website, lat = f.latitude, lng = f.longitude, mapsUrl = f.mapsUrl)
            if (f.mapsUrl.isNotBlank() || f.address.isNotBlank() || (f.latitude != null && f.longitude != null)) {
                OutlinedButton(onClick = { ContactActions.maps(ctx, f.address, f.latitude, f.longitude, f.mapsUrl) }) {
                    Icon(Icons.Default.LocationOn, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.mdir_view_location))
                }
            }
            if (f.mapsUrl.isNotBlank()) DetailRow(stringResource(R.string.mdir_maps_link), f.mapsUrl)
        }
    }, confirmButton = { TextButton(onClick = onEdit) { ActionButtonLabel(stringResource(R.string.mdir_edit_btn), Icons.Default.Edit, iconSize = 15.dp, spacing = 3.dp) } }, dismissButton = {
        Row {
            TextButton(onClick = onDelete) {
                ActionButtonLabel(stringResource(R.string.action_delete), Icons.Default.DeleteOutline, iconSize = 15.dp, spacing = 3.dp, color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = onDismiss) { ActionButtonLabel(stringResource(R.string.action_close), Icons.Default.Close, iconSize = 15.dp, spacing = 3.dp) }
        }
    })
}
/**
 * Contenedor reutilizable adaptable para formularios del Directorio Médico:
 * encabezado y botones fijos, contenido desplazable, imePadding para teclado y
 * sin alturas fijas ni compresión horizontal.
 */
@Composable
private fun DirectoryFormDialogShell(
    title: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .imePadding()
                .heightIn(max = maxHeight)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel), maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.mdir_save_btn), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/**
 * Campo compacto de una sola línea acompañado de su botón de acción debajo,
 * alineado a la derecha, para evitar compresión horizontal o palabras partidas.
 */
@Composable
private fun CompactFieldWithAddButton(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    buttonLabel: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onAdd,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 40.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(buttonLabel, maxLines = 1, softWrap = false)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhonesEditor(
    phones: List<ContactPhone>,
    onChange: (List<ContactPhone>) -> Unit,
    labelOptions: List<String> = DefaultDirectoryCatalogs.phoneLabels,
    label: String = stringResource(R.string.mdir_additional_phones)
) {
    val defaultPhoneLbl = stringResource(R.string.mdir_default_phone_label)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            if (phones.size < 5) {
                OutlinedButton(
                    onClick = { onChange(phones + ContactPhone(label = labelOptions.firstOrNull() ?: defaultPhoneLbl)) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 38.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.mdir_add_cd), maxLines = 1, softWrap = false)
                }
            }
        }
        phones.forEachIndexed { idx, p ->
            var expanded by remember(p.number, p.label, idx, phones.size) { mutableStateOf(false) }
            val options = (labelOptions + p.label).filter { it.isNotBlank() }.distinct()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = p.number,
                        onValueChange = { v -> onChange(phones.toMutableList().also { it[idx] = p.copy(number = v) }) },
                        label = { Text(stringResource(R.string.mdir_phone_n, idx + 1), maxLines = 1) },
                        modifier = Modifier.weight(1.1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(10.dp)
                    )
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded },
                        modifier = Modifier.weight(0.9f)
                    ) {
                        OutlinedTextField(
                            value = p.label,
                            onValueChange = { v -> onChange(phones.toMutableList().also { it[idx] = p.copy(label = v) }) },
                            label = { Text(stringResource(R.string.mdir_label_field), maxLines = 1) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(),
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            shape = RoundedCornerShape(10.dp)
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            options.forEach { opt ->
                                DropdownMenuItem(text = { Text(opt) }, onClick = {
                                    onChange(phones.toMutableList().also { it[idx] = p.copy(label = opt) })
                                    expanded = false
                                })
                            }
                        }
                    }
                    IconButton(onClick = { onChange(phones.toMutableList().also { it.removeAt(idx) }) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.mdir_remove_cd))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DoctorFormDialog(initial: DoctorContact?, catalogs: DirectoryCatalogs, facilities: List<HealthFacilityContact>, onDismiss: () -> Unit, onSaveCatalogs: (DirectoryCatalogs) -> Unit, onSave: (DoctorContact) -> Unit) {
    var fullName by remember { mutableStateOf(initial?.fullName.orEmpty()) }
    var primaryPhone by remember { mutableStateOf(initial?.primaryPhone.orEmpty()) }
    var additionalPhones by remember { mutableStateOf(initial?.additionalPhones ?: emptyList()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var specialty by remember { mutableStateOf(initial?.specialty.orEmpty()) }
    var subspecialty by remember { mutableStateOf(initial?.subspecialty.orEmpty()) }
    var residence by remember { mutableStateOf(initial?.residenceAddress.orEmpty()) }
    var professional by remember { mutableStateOf(initial?.professionalAddress.orEmpty()) }
    var whatsapp by remember { mutableStateOf(initial?.whatsapp.orEmpty()) }
    var telegram by remember { mutableStateOf(initial?.telegram.orEmpty()) }
    var instagram by remember { mutableStateOf(initial?.instagram.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var workplaces by remember { mutableStateOf(initial?.workplaces ?: emptyList()) }
    var newWorkplace by remember { mutableStateOf("") }
    var addSpecialty by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var specExpanded by remember { mutableStateOf(false) }

    DirectoryFormDialogShell(
        title = stringResource(if (initial == null) R.string.mdir_doctor_form_new else R.string.mdir_doctor_form_edit),
        onDismiss = onDismiss,
        onSave = {
            val candidate = (initial ?: DoctorContact()).copy(
                fullName = fullName, primaryPhone = primaryPhone, additionalPhones = DirectoryValidators.cleanAdditionalPhones(additionalPhones),
                email = email, specialty = specialty, subspecialty = subspecialty, workplaces = workplaces,
                residenceAddress = residence, professionalAddress = professional, whatsapp = whatsapp, telegram = telegram, instagram = instagram, notes = notes
            )
            val clean = DirectoryValidators.sanitizeDoctor(candidate)
            val err = DirectoryValidators.validateDoctor(clean)
            if (err != null) { error = err; return@DirectoryFormDialogShell }
            onSave(clean.copy(doctorId = initial?.doctorId.orEmpty(), userId = initial?.userId.orEmpty(), createdAt = initial?.createdAt ?: System.currentTimeMillis(), isFavorite = initial?.isFavorite ?: false))
        }
    ) {
        OutlinedTextField(fullName, { if (it.length <= 120) fullName = it }, label = { Text(stringResource(R.string.mdir_full_name_req)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(primaryPhone, { if (it.length <= 20) primaryPhone = it }, label = { Text(stringResource(R.string.mdir_primary_phone_req)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        PhonesEditor(additionalPhones, { additionalPhones = it }, labelOptions = catalogs.phoneLabels)
        OutlinedTextField(email, { if (it.length <= 150) email = it }, label = { Text(stringResource(R.string.mdir_email_full)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())

        ExposedDropdownMenuBox(expanded = specExpanded, onExpandedChange = { specExpanded = !specExpanded }) {
            OutlinedTextField(specialty, { specialty = it; specExpanded = true }, label = { Text(stringResource(R.string.mdir_specialty_req)) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(specExpanded) })
            val filtered = catalogs.specialties.filter { it.contains(specialty, true) }
            if (filtered.isNotEmpty()) ExposedDropdownMenu(expanded = specExpanded, onDismissRequest = { specExpanded = false }) {
                filtered.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { specialty = s; specExpanded = false }) }
            }
        }
        CompactFieldWithAddButton(
            value = addSpecialty,
            onValueChange = { addSpecialty = it },
            label = stringResource(R.string.mdir_add_specialty_catalog),
            buttonLabel = stringResource(R.string.mdir_add_short),
            onAdd = {
                val v = DirectoryValidators.sanitize(addSpecialty)
                if (v.length in 2..120 && catalogs.specialties.none { it.equals(v, true) }) {
                    onSaveCatalogs(catalogs.copy(specialties = catalogs.specialties + v))
                    specialty = v
                    addSpecialty = ""
                }
            }
        )
        OutlinedTextField(subspecialty, { if (it.length <= 100) subspecialty = it }, label = { Text(stringResource(R.string.mdir_subspecialty_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text(stringResource(R.string.mdir_workplaces_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        facilities.forEach { f ->
            val selected = workplaces.any { it.facilityId == f.facilityId }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                workplaces = if (selected) workplaces.filterNot { it.facilityId == f.facilityId } else workplaces + WorkLocationLink(facilityId = f.facilityId, facilityName = f.name)
            }) {
                Checkbox(checked = selected, onCheckedChange = null)
                Text(f.name, style = MaterialTheme.typography.bodySmall)
            }
        }
        workplaces.filter { it.isExternal || it.facilityId.isBlank() }.forEach { w ->
            AssistChip(onClick = { workplaces = workplaces - w }, label = { Text(w.facilityName) }, trailingIcon = { Icon(Icons.Default.Close, null) })
        }
        CompactFieldWithAddButton(
            value = newWorkplace,
            onValueChange = { newWorkplace = it },
            label = stringResource(R.string.mdir_add_external_place),
            buttonLabel = stringResource(R.string.mdir_add_cd),
            onAdd = {
                val v = DirectoryValidators.sanitize(newWorkplace)
                if (v.isNotBlank()) {
                    workplaces = workplaces + WorkLocationLink(facilityName = v, isExternal = true)
                    newWorkplace = ""
                }
            }
        )

        OutlinedTextField(professional, { if (it.length <= 250) professional = it }, label = { Text(stringResource(R.string.mdir_prof_address)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(residence, { if (it.length <= 200) residence = it }, label = { Text(stringResource(R.string.mdir_res_address)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(whatsapp, { if (it.length <= 120) whatsapp = it }, label = { Text(stringResource(R.string.mdir_whatsapp_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(telegram, { if (it.length <= 120) telegram = it }, label = { Text(stringResource(R.string.mdir_telegram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(instagram, { if (it.length <= 120) instagram = it }, label = { Text(stringResource(R.string.mdir_instagram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { if (it.length <= 300) notes = it }, label = { Text(stringResource(R.string.mdir_additional_notes)) }, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PharmacyFormDialog(initial: PharmacyContact?, existingPharmacies: List<PharmacyContact>, catalogs: DirectoryCatalogs, onDismiss: () -> Unit, onSave: (PharmacyContact) -> Unit) {
    val context = LocalContext.current
    var commercialName by remember { mutableStateOf(initial?.commercialName.orEmpty()) }
    var legalName by remember { mutableStateOf(initial?.legalName.orEmpty()) }
    var primaryPhone by remember { mutableStateOf(initial?.primaryPhone.orEmpty()) }
    var additionalPhones by remember { mutableStateOf(initial?.additionalPhones ?: emptyList()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var locality by remember { mutableStateOf(initial?.locality.orEmpty()) }
    var latitudeText by remember { mutableStateOf(initial?.latitude?.toString().orEmpty()) }
    var longitudeText by remember { mutableStateOf(initial?.longitude?.toString().orEmpty()) }
    var mapsUrl by remember { mutableStateOf(initial?.mapsUrl.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var whatsapp by remember { mutableStateOf(initial?.whatsapp.orEmpty()) }
    var telegram by remember { mutableStateOf(initial?.telegram.orEmpty()) }
    var instagram by remember { mutableStateOf(initial?.instagram.orEmpty()) }
    var website by remember { mutableStateOf(initial?.website.orEmpty()) }
    var schedule by remember { mutableStateOf(initial?.schedule.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var homeDelivery by remember { mutableStateOf(initial?.homeDelivery ?: false) }
    var isBranch by remember { mutableStateOf(initial?.isBranch ?: false) }
    var branchGroupId by remember { mutableStateOf(initial?.branchGroupId.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val groupOptions = remember(existingPharmacies) { existingPharmacies.mapNotNull { p -> val id = p.branchGroupId.ifBlank { p.pharmacyId }; val name = p.commercialName; if (id.isBlank()) null else id to name }.distinctBy { it.first } }

    DirectoryFormDialogShell(
        title = stringResource(if (initial == null) R.string.mdir_pharmacy_form_new else R.string.mdir_pharmacy_form_edit),
        onDismiss = onDismiss,
        onSave = {
            val lat = latitudeText.trim().replace(',', '.').toDoubleOrNull()
            val lng = longitudeText.trim().replace(',', '.').toDoubleOrNull()
            if ((latitudeText.isNotBlank() && lat == null) || (longitudeText.isNotBlank() && lng == null) || ((latitudeText.isBlank()) != (longitudeText.isBlank()))) {
                error = context.getString(R.string.mdir_invalid_coords); return@DirectoryFormDialogShell
            }
            val candidate = (initial ?: PharmacyContact()).copy(commercialName = commercialName, legalName = legalName, primaryPhone = primaryPhone, additionalPhones = DirectoryValidators.cleanAdditionalPhones(additionalPhones),
                address = address, locality = locality, latitude = lat, longitude = lng, email = email, whatsapp = whatsapp, telegram = telegram, instagram = instagram, website = website, schedule = schedule, description = description,
                homeDelivery = homeDelivery, isBranch = isBranch, branchGroupId = if (isBranch) branchGroupId else "")
            val clean = DirectoryValidators.sanitizePharmacy(candidate)
            val err = DirectoryValidators.validatePharmacy(clean)
            if (err != null) { error = err; return@DirectoryFormDialogShell }
            onSave(clean.copy(pharmacyId = initial?.pharmacyId.orEmpty(), userId = initial?.userId.orEmpty(), createdAt = initial?.createdAt ?: System.currentTimeMillis(), isFavorite = initial?.isFavorite ?: false))
        }
    ) {
        OutlinedTextField(commercialName, { if (it.length <= 120) commercialName = it }, label = { Text(stringResource(R.string.mdir_commercial_name_req)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(legalName, { if (it.length <= 150) legalName = it }, label = { Text(stringResource(R.string.mdir_legal_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(primaryPhone, { if (it.length <= 20) primaryPhone = it }, label = { Text(stringResource(R.string.mdir_primary_phone_req)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        PhonesEditor(additionalPhones, { additionalPhones = it })
        OutlinedTextField(address, { if (it.length <= 250) address = it }, label = { Text(stringResource(R.string.mdir_address_req)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(locality, { if (it.length <= 120) locality = it }, label = { Text(stringResource(R.string.mdir_locality_field)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitudeText, { latitudeText = it }, label = { Text(stringResource(R.string.mdir_lat_opt)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(longitudeText, { longitudeText = it }, label = { Text(stringResource(R.string.mdir_lng_opt)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        OutlinedTextField(mapsUrl, { mapsUrl = it }, label = { Text(stringResource(R.string.mdir_maps_url_opt)) }, placeholder = { Text("https://maps.app.goo.gl/...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.mdir_coords_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(schedule, { if (it.length <= 200) schedule = it }, label = { Text(stringResource(R.string.mdir_hours_label)) }, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(homeDelivery, { homeDelivery = it }); Text(stringResource(R.string.mdir_offers_delivery)) }
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(isBranch, { isBranch = it }); Text(stringResource(R.string.mdir_is_branch)) }
        if (isBranch) {
            var gExp by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded = gExp, onExpandedChange = { gExp = !gExp }) {
                OutlinedTextField(value = groupOptions.firstOrNull { it.first == branchGroupId }?.second ?: branchGroupId, onValueChange = { branchGroupId = it }, label = { Text(stringResource(R.string.mdir_branch_group_label)) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(gExp) })
                ExposedDropdownMenu(expanded = gExp, onDismissRequest = { gExp = false }) {
                    groupOptions.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { branchGroupId = id; gExp = false }) }
                }
            }
            Text(stringResource(R.string.mdir_branch_group_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(email, { if (it.length <= 150) email = it }, label = { Text(stringResource(R.string.mdir_email_full)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(whatsapp, { if (it.length <= 120) whatsapp = it }, label = { Text(stringResource(R.string.mdir_whatsapp_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(telegram, { if (it.length <= 120) telegram = it }, label = { Text(stringResource(R.string.mdir_telegram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(instagram, { if (it.length <= 120) instagram = it }, label = { Text(stringResource(R.string.mdir_instagram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(website, { if (it.length <= 300) website = it }, label = { Text(stringResource(R.string.mdir_website_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { if (it.length <= 300) description = it }, label = { Text(stringResource(R.string.mdir_desc_obs_label)) }, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FacilityFormDialog(initial: HealthFacilityContact?, catalogs: DirectoryCatalogs, onDismiss: () -> Unit, onSaveCatalogs: (DirectoryCatalogs) -> Unit, onSave: (HealthFacilityContact) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type.orEmpty()) }
    var nature by remember { mutableStateOf(initial?.nature.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var locality by remember { mutableStateOf(initial?.locality.orEmpty()) }
    var latitudeText by remember { mutableStateOf(initial?.latitude?.toString().orEmpty()) }
    var longitudeText by remember { mutableStateOf(initial?.longitude?.toString().orEmpty()) }
    var mapsUrl by remember { mutableStateOf(initial?.mapsUrl.orEmpty()) }
    var primaryPhone by remember { mutableStateOf(initial?.primaryPhone.orEmpty()) }
    var additionalPhones by remember { mutableStateOf(initial?.additionalPhones ?: emptyList()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var website by remember { mutableStateOf(initial?.website.orEmpty()) }
    var whatsapp by remember { mutableStateOf(initial?.whatsapp.orEmpty()) }
    var telegram by remember { mutableStateOf(initial?.telegram.orEmpty()) }
    var instagram by remember { mutableStateOf(initial?.instagram.orEmpty()) }
    var schedule by remember { mutableStateOf(initial?.schedule.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var newType by remember { mutableStateOf("") }
    var newNature by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var typeExp by remember { mutableStateOf(false) }
    var natureExp by remember { mutableStateOf(false) }

    DirectoryFormDialogShell(
        title = stringResource(if (initial == null) R.string.mdir_facility_form_new else R.string.mdir_facility_form_edit),
        onDismiss = onDismiss,
        onSave = {
            val lat = latitudeText.trim().replace(',', '.').toDoubleOrNull()
            val lng = longitudeText.trim().replace(',', '.').toDoubleOrNull()
            if ((latitudeText.isNotBlank() && lat == null) || (longitudeText.isNotBlank() && lng == null) || ((latitudeText.isBlank()) != (longitudeText.isBlank()))) {
                error = context.getString(R.string.mdir_invalid_coords); return@DirectoryFormDialogShell
            }
            val candidate = (initial ?: HealthFacilityContact()).copy(name = name, type = type, nature = nature, address = address, locality = locality, latitude = lat, longitude = lng, primaryPhone = primaryPhone, additionalPhones = DirectoryValidators.cleanAdditionalPhones(additionalPhones),
                email = email, website = website, whatsapp = whatsapp, telegram = telegram, instagram = instagram, schedule = schedule, description = description)
            val clean = DirectoryValidators.sanitizeFacility(candidate)
            val err = DirectoryValidators.validateFacility(clean)
            if (err != null) { error = err; return@DirectoryFormDialogShell }
            onSave(clean.copy(facilityId = initial?.facilityId.orEmpty(), userId = initial?.userId.orEmpty(), createdAt = initial?.createdAt ?: System.currentTimeMillis(), isFavorite = initial?.isFavorite ?: false))
        }
    ) {
        OutlinedTextField(name, { if (it.length <= 150) name = it }, label = { Text(stringResource(R.string.mdir_facility_name_req)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

        ExposedDropdownMenuBox(expanded = typeExp, onExpandedChange = { typeExp = !typeExp }) {
            OutlinedTextField(type, { type = it; typeExp = true }, label = { Text(stringResource(R.string.mdir_facility_type_req)) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), singleLine = true, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExp) })
            val filtered = catalogs.facilityTypes.filter { it.contains(type, true) }
            if (filtered.isNotEmpty()) ExposedDropdownMenu(expanded = typeExp, onDismissRequest = { typeExp = false }) {
                filtered.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { type = s; typeExp = false }) }
            }
        }
        CompactFieldWithAddButton(
            value = newType,
            onValueChange = { newType = it },
            label = stringResource(R.string.mdir_add_type_catalog),
            buttonLabel = stringResource(R.string.mdir_add_short),
            onAdd = {
                val v = DirectoryValidators.sanitize(newType)
                if (v.length in 2..120 && catalogs.facilityTypes.none { it.equals(v, true) }) {
                    onSaveCatalogs(catalogs.copy(facilityTypes = catalogs.facilityTypes + v))
                    type = v
                    newType = ""
                }
            }
        )

        ExposedDropdownMenuBox(expanded = natureExp, onExpandedChange = { natureExp = !natureExp }) {
            OutlinedTextField(nature, { nature = it; natureExp = true }, label = { Text(stringResource(R.string.mdir_nature_req)) }, modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(), singleLine = true, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(natureExp) })
            val filtered = catalogs.facilityNatures.filter { it.contains(nature, true) }
            if (filtered.isNotEmpty()) ExposedDropdownMenu(expanded = natureExp, onDismissRequest = { natureExp = false }) {
                filtered.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { nature = s; natureExp = false }) }
            }
        }
        CompactFieldWithAddButton(
            value = newNature,
            onValueChange = { newNature = it },
            label = stringResource(R.string.mdir_add_nature_catalog),
            buttonLabel = stringResource(R.string.mdir_add_short),
            onAdd = {
                val v = DirectoryValidators.sanitize(newNature)
                if (v.length in 2..60 && catalogs.facilityNatures.none { it.equals(v, true) }) {
                    onSaveCatalogs(catalogs.copy(facilityNatures = catalogs.facilityNatures + v))
                    nature = v
                    newNature = ""
                }
            }
        )

        OutlinedTextField(address, { if (it.length <= 250) address = it }, label = { Text(stringResource(R.string.mdir_address_req)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(locality, { if (it.length <= 120) locality = it }, label = { Text(stringResource(R.string.mdir_locality_field)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitudeText, { latitudeText = it }, label = { Text(stringResource(R.string.mdir_lat_opt)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(longitudeText, { longitudeText = it }, label = { Text(stringResource(R.string.mdir_lng_opt)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        OutlinedTextField(mapsUrl, { mapsUrl = it }, label = { Text(stringResource(R.string.mdir_maps_url_opt)) }, placeholder = { Text("https://maps.app.goo.gl/...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.mdir_coords_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(primaryPhone, { if (it.length <= 20) primaryPhone = it }, label = { Text(stringResource(R.string.mdir_primary_phone_req)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        PhonesEditor(additionalPhones, { additionalPhones = it })
        OutlinedTextField(schedule, { if (it.length <= 200) schedule = it }, label = { Text(stringResource(R.string.mdir_hours_label)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(email, { if (it.length <= 150) email = it }, label = { Text(stringResource(R.string.mdir_email_full)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(website, { if (it.length <= 300) website = it }, label = { Text(stringResource(R.string.mdir_website_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(whatsapp, { if (it.length <= 120) whatsapp = it }, label = { Text(stringResource(R.string.mdir_whatsapp_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(telegram, { if (it.length <= 120) telegram = it }, label = { Text(stringResource(R.string.mdir_telegram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(instagram, { if (it.length <= 120) instagram = it }, label = { Text(stringResource(R.string.mdir_instagram_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { if (it.length <= 300) description = it }, label = { Text(stringResource(R.string.mdir_description_label)) }, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DirectoryExportDialog(
    allDoctors: List<DoctorContact>,
    allFacilities: List<HealthFacilityContact>,
    allPharmacies: List<PharmacyContact>,
    filteredDoctors: List<DoctorContact>,
    filteredFacilities: List<HealthFacilityContact>,
    filteredPharmacies: List<PharmacyContact>,
    activeTab: DirectoryTab,
    activeFilterDescription: String,
    initialSelectedIds: Set<String>,
    availableSpecialties: List<String>,
    repo: FirebaseRepository,
    onDismiss: () -> Unit,
    onExportSuccess: (ExportOutputResult, ExportFormat) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var selectedScope by remember {
        mutableStateOf(
            if (initialSelectedIds.isNotEmpty()) DirectoryExportScope.SELECTED_RECORDS
            else DirectoryExportScope.CURRENT_FILTERED
        )
    }
    var targetSpecialty by remember { mutableStateOf(availableSpecialties.firstOrNull().orEmpty()) }
    var targetFacilityId by remember { mutableStateOf(allFacilities.firstOrNull()?.facilityId.orEmpty()) }
    var dialogSelectedIds by remember { mutableStateOf(initialSelectedIds) }
    var specExpanded by remember { mutableStateOf(false) }
    var facExpanded by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val previewDatasetResult = remember(
        selectedScope,
        targetSpecialty,
        targetFacilityId,
        dialogSelectedIds,
        allDoctors,
        allFacilities,
        allPharmacies,
        filteredDoctors,
        filteredFacilities,
        filteredPharmacies,
        activeTab
    ) {
        MedicalDirectoryExporter.buildDataset(
            scope = selectedScope,
            allDoctors = allDoctors,
            allFacilities = allFacilities,
            allPharmacies = allPharmacies,
            filteredDoctors = filteredDoctors,
            filteredFacilities = filteredFacilities,
            filteredPharmacies = filteredPharmacies,
            activeTabCategory = activeTab.name,
            activeFilterDescription = activeFilterDescription,
            targetSpecialty = targetSpecialty,
            targetFacilityId = targetFacilityId,
            selectedIds = dialogSelectedIds
        )
    }

    Dialog(
        onDismissRequest = { if (!exporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.mdir_exp_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.mdir_exp_dialog_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { if (!exporting) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                Text(stringResource(R.string.mdir_exp_step_format), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MedicalDirectoryExporter.supportedFormats.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { if (!exporting) selectedFormat = fmt },
                            label = { Text(stringResource(exportFormatLabelRes(fmt)), style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                Text(stringResource(R.string.mdir_exp_step_scope), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DirectoryExportScope.entries.forEach { sc ->
                        val isCur = selectedScope == sc
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCur) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                if (isCur) 1.5.dp else 1.dp,
                                if (isCur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !exporting) {
                                    selectedScope = sc
                                    errorMessage = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(selected = isCur, onClick = { if (!exporting) selectedScope = sc })
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(directoryExportScopeLabelRes(sc)), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(directoryExportScopeDescRes(sc)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                if (selectedScope == DirectoryExportScope.BY_SPECIALTY) {
                    ExposedDropdownMenuBox(
                        expanded = specExpanded,
                        onExpandedChange = { specExpanded = !specExpanded }
                    ) {
                        OutlinedTextField(
                            value = targetSpecialty.ifBlank { stringResource(R.string.mdir_choose_specialty) },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.mdir_specialty_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(specExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = specExpanded, onDismissRequest = { specExpanded = false }) {
                            availableSpecialties.forEach { spec ->
                                DropdownMenuItem(
                                    text = { Text(spec) },
                                    onClick = {
                                        targetSpecialty = spec
                                        specExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedScope == DirectoryExportScope.BY_FACILITY) {
                    val selectedFacName = allFacilities.firstOrNull { it.facilityId == targetFacilityId }?.name.orEmpty()
                    ExposedDropdownMenuBox(
                        expanded = facExpanded,
                        onExpandedChange = { facExpanded = !facExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedFacName.ifBlank { stringResource(R.string.mdir_choose_facility) },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.mdir_facility_field)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(facExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        ExposedDropdownMenu(expanded = facExpanded, onDismissRequest = { facExpanded = false }) {
                            allFacilities.forEach { fac ->
                                DropdownMenuItem(
                                    text = { Text("${fac.name} (${fac.type})") },
                                    onClick = {
                                        targetFacilityId = fac.facilityId
                                        facExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedScope == DirectoryExportScope.SELECTED_RECORDS) {
                    val selectableItems = remember(allDoctors, allFacilities, allPharmacies, context) {
                        buildList {
                            allDoctors.forEach { add(Triple(it.doctorId, context.getString(R.string.mdir_prefix_doctor, it.fullName), it.specialty)) }
                            allFacilities.forEach { add(Triple(it.facilityId, context.getString(R.string.mdir_prefix_facility, it.name), it.type)) }
                            allPharmacies.forEach { add(Triple(it.pharmacyId, context.getString(R.string.mdir_prefix_pharmacy, it.commercialName), it.locality.ifBlank { it.address })) }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                label = stringResource(R.string.mdir_mark_contacts),
                                count = dialogSelectedIds.size,
                                tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.PRIMARY,
                                size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                showZero = true,
                                textStyle = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                fillTextWeight = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            LazyColumn(modifier = Modifier.heightIn(max = 170.dp)) {
                                items(selectableItems, key = { it.first }) { (id, title, sub) ->
                                    val checked = id in dialogSelectedIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                dialogSelectedIds = if (checked) dialogSelectedIds - id else dialogSelectedIds + id
                                            }
                                            .padding(vertical = 3.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                dialogSelectedIds = if (checked) dialogSelectedIds - id else dialogSelectedIds + id
                                            }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                            if (sub.isNotBlank()) {
                                                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Preview & Validation
                val ds = previewDatasetResult.getOrNull()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ds != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (ds != null) {
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                    label = stringResource(R.string.mdir_tab_doctors),
                                    count = ds.doctorsCount,
                                    tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.TEAL,
                                    size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            item {
                                com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                    label = stringResource(R.string.mdir_centers_short),
                                    count = ds.facilitiesCount,
                                    tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.NEUTRAL,
                                    size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            item {
                                com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                    label = stringResource(R.string.mdir_tab_pharmacies),
                                    count = ds.pharmaciesCount,
                                    tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.NEUTRAL,
                                    size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            item {
                                com.feliz.medfamilia.ui.components.LabelWithCounterBadge(
                                    label = stringResource(R.string.mdir_total_label),
                                    count = ds.totalCount,
                                    tone = com.feliz.medfamilia.ui.components.CounterBadgeTone.PRIMARY,
                                    size = com.feliz.medfamilia.ui.components.CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    } else {
                        Text(
                            text = previewDatasetResult.exceptionOrNull()?.message ?: stringResource(R.string.mdir_no_records_export),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                errorMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !exporting,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { ActionButtonLabel(stringResource(R.string.action_cancel_upper), Icons.Default.Close) }
                    Button(
                        onClick = {
                            if (exporting) return@Button
                            scope.launch {
                                val uid = repo.getCurrentUserId()
                                if (uid.isNullOrBlank()) {
                                    errorMessage = context.getString(R.string.mdir_login_required_export)
                                    return@launch
                                }
                                exporting = true
                                errorMessage = null
                                try {
                                    val actorName = repo.getUserName(uid)
                                    val built = MedicalDirectoryExporter.buildDataset(
                                        scope = selectedScope,
                                        allDoctors = allDoctors,
                                        allFacilities = allFacilities,
                                        allPharmacies = allPharmacies,
                                        filteredDoctors = filteredDoctors,
                                        filteredFacilities = filteredFacilities,
                                        filteredPharmacies = filteredPharmacies,
                                        activeTabCategory = activeTab.name,
                                        activeFilterDescription = activeFilterDescription,
                                        targetSpecialty = targetSpecialty,
                                        targetFacilityId = targetFacilityId,
                                        selectedIds = dialogSelectedIds,
                                        generatedBy = actorName
                                    ).getOrThrow()

                                    val output = MedicalDirectoryExporter.exportToDownloads(context, built, selectedFormat)
                                    repo.saveAuditLog(
                                        action = "export_medical_directory",
                                        entityType = "medical_directory",
                                        entityId = selectedScope.name,
                                        entityName = output.fileName,
                                        details = "Formato=${selectedFormat.ext}; Alcance=${selectedScope.label}; Total=${built.totalCount}"
                                    )
                                    onExportSuccess(output, selectedFormat)
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: context.getString(R.string.mdir_export_failed)
                                } finally {
                                    exporting = false
                                }
                            }
                        },
                        enabled = !exporting && ds != null,
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (exporting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.mdir_exporting_upper))
                        } else {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.mdir_export_upper))
                        }
                    }
                }
            }
        }
    }
}

