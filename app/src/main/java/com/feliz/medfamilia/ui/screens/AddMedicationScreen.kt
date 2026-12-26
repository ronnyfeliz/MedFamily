package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.ConfirmReplaceSchedulesDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.FamilyAvatar
import com.feliz.medfamilia.ui.components.MedTimeSelectorField
import com.feliz.medfamilia.ui.components.MedicationDoseDetailsSection
import com.feliz.medfamilia.ui.components.MedicationFrequencySelectorCard
import com.feliz.medfamilia.ui.components.MedicationInventorySection
import com.feliz.medfamilia.ui.components.MedicationTypeIcon
import com.feliz.medfamilia.ui.components.rememberUnsavedChangesGuard
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.AdministrationFrequencyType
import com.feliz.medfamilia.util.CentralInventoryPolicy
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.MedicationIconCatalog
import kotlinx.coroutines.launch
import java.util.UUID

data class ScheduleEntry(
    val scheduleId: String = UUID.randomUUID().toString(),
    val hora: String = "08:00",
    val ventanaFin: String = "09:00",
    val dosis: String = "1",
    val esDiario: Boolean = true,
    val diasSeleccionados: Set<String> = emptySet()
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddMedicationScreen(
    patientId: String,
    onBack: () -> Unit,
    existingMedication: Medication? = null,
    existingSchedules: List<MedicationSchedule> = emptyList(),
    activeTreatmentLinksCount: Int = 0,
    historicalTreatmentLinksCount: Int = 0,
    isScopeLockedByServer: Boolean = false,
    associatedTreatments: List<CentralInventoryPolicy.AssociatedTreatmentInfo> = emptyList()
) {
    val context = LocalContext.current
    val darkTheme = MedTheme.isDark
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()
    val isEditing = existingMedication != null

    val initialTipo = existingMedication?.tipo?.ifBlank { "pastilla" } ?: "pastilla"
    val initialProfile = remember(initialTipo) { MedicationFormSpec.profileFor(initialTipo) }
    val initialSched = existingSchedules.firstOrNull()
    val initialFreq = remember(existingMedication?.medicationId, existingSchedules.size) {
        when {
            existingMedication?.sinFrecuenciaPeriodica == true -> AdministrationFrequencyType.ONE_TIME
            initialSched?.esSegunNecesidad == true -> AdministrationFrequencyType.AS_NEEDED
            initialSched?.esPuntual == true -> AdministrationFrequencyType.ONE_TIME
            else -> AdministrationFrequencyType.fromStored(
                existingMedication?.frecuenciaTipo?.ifBlank { initialSched?.frecuenciaTipo },
                existingMedication?.frecuencia
            )
        }
    }

    var nombre by remember { mutableStateOf(existingMedication?.nombre ?: "") }
    var tipo by remember { mutableStateOf(initialTipo) }
    var concentracion by remember { mutableStateOf(existingMedication?.concentracion.orEmpty()) }
    var viaAdministracion by remember {
        mutableStateOf(existingMedication?.viaAdministracion?.ifBlank { initialProfile.defaultRoute } ?: initialProfile.defaultRoute)
    }
    var dosisText by remember {
        val rawDose = existingMedication?.dosisPorToma?.takeIf { it > 0.0 }
            ?: initialSched?.dosis
            ?: 1.0
        mutableStateOf(MedicationFormSpec.formatQuantity(rawDose))
    }
    var dosisUnidad by remember {
        mutableStateOf(existingMedication?.dosisUnidad?.ifBlank { initialProfile.defaultDoseUnit } ?: initialProfile.defaultDoseUnit)
    }
    var cantidadPorTomaText by remember {
        val rawQty = existingMedication?.cantidadPorToma ?: 1.0
        mutableStateOf(MedicationFormSpec.formatQuantity(rawQty))
    }
    var dispenseUnit by remember {
        mutableStateOf(existingMedication?.dispenseUnit?.ifBlank { initialProfile.defaultConsumptionUnit } ?: initialProfile.defaultConsumptionUnit)
    }
    var inventoryUnit by remember {
        mutableStateOf(existingMedication?.inventoryUnit?.ifBlank { initialProfile.defaultInventoryUnit } ?: initialProfile.defaultInventoryUnit)
    }
    var stockCantidad by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.stockCantidad)
            else "0"
        )
    }
    var stockMinimo by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.stockMinimo)
            else "5"
        )
    }
    var instruccionesEspeciales by remember { mutableStateOf(existingMedication?.instruccionesEspeciales.orEmpty()) }

    var frequencyType by remember { mutableStateOf(initialFreq) }
    var customIntervalMode by remember {
        mutableStateOf(if ((existingMedication?.intervaloDias ?: 0) > 0) "days" else "hours")
    }
    var customIntervalValue by remember {
        val v = when {
            (existingMedication?.intervaloDias ?: 0) > 0 -> existingMedication!!.intervaloDias.toString()
            (existingMedication?.intervaloHoras ?: 0) > 0 -> existingMedication!!.intervaloHoras.toString()
            else -> ""
        }
        mutableStateOf(v)
    }
    var customSelectedDays by remember {
        val fromMed = existingMedication?.diasFrecuencia.orEmpty().toSet()
        val fromSched = initialSched?.diasSemana
            .orEmpty()
            .filterNot { it in setOf("diario", "segun_necesidad", "puntual", "cada_2_dias") }
            .toSet()
        mutableStateOf(fromMed.ifEmpty { fromSched })
    }
    var prnReason by remember { mutableStateOf(existingMedication?.motivoUso.orEmpty()) }
    var prnRestrictions by remember { mutableStateOf(existingMedication?.restriccionesUso.orEmpty()) }

    var saving by remember { mutableStateOf(false) }
    var tipoExpanded by remember { mutableStateOf(false) }
    var userFamilies by remember { mutableStateOf<List<Family>>(emptyList()) }
    var familyPermsMap by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var currentUid by remember { mutableStateOf("") }
    var shareWithFamily by remember { mutableStateOf(existingMedication?.familyId?.isNotBlank() ?: false) }
    var selectedFamilyId by remember { mutableStateOf(existingMedication?.familyId.orEmpty()) }
    var schedulePendingDelete by remember { mutableStateOf<ScheduleEntry?>(null) }
    var pendingGeneratedReplace by remember { mutableStateOf<Triple<List<String>, Int, AdministrationFrequencyType>?>(null) }
    var pendingVisibilityConfirmFamilyId by remember { mutableStateOf<String?>(null) }
    // En el inventario centralizado los horarios viven normalmente en cada tratamiento;
    // al editar un medicamento suelto con horarios existentes se muestran por defecto.
    var configureStandaloneSchedules by remember(existingMedication?.medicationId) {
        mutableStateOf(isEditing && existingSchedules.isNotEmpty())
    }

    val tipos = MedicationIconCatalog.selectorFormKeys
    val diasSemana = MedicationFormSpec.WEEK_DAYS

    val existingFamilyId = existingMedication?.familyId.orEmpty().trim()
    val eligibleCreateFamilies = remember(userFamilies, familyPermsMap) {
        CentralInventoryPolicy.eligibleFamiliesForMedicationCreate(userFamilies, familyPermsMap)
    }
    val selectableEditFamilies = remember(isEditing, existingFamilyId, userFamilies, eligibleCreateFamilies) {
        if (isEditing && existingFamilyId.isNotEmpty()) {
            val existingFamObj = userFamilies.firstOrNull { it.familyId == existingFamilyId }
            if (existingFamObj != null && eligibleCreateFamilies.none { it.familyId == existingFamilyId }) {
                listOf(existingFamObj) + eligibleCreateFamilies
            } else {
                eligibleCreateFamilies
            }
        } else {
            eligibleCreateFamilies
        }
    }
    val scopeEditState = remember(
        isEditing,
        existingFamilyId,
        existingMedication?.userId,
        existingMedication?.scopePolicyVersion,
        isScopeLockedByServer,
        currentUid,
        activeTreatmentLinksCount,
        historicalTreatmentLinksCount,
        familyPermsMap
    ) {
        CentralInventoryPolicy.evaluateMedicationScopeEdit(
            existingFamilyId = existingFamilyId,
            existingOwnerUid = existingMedication?.userId.orEmpty(),
            currentUid = currentUid,
            activeTreatmentLinksCount = activeTreatmentLinksCount,
            sourcePermContext = if (existingFamilyId.isNotEmpty()) familyPermsMap[existingFamilyId] else null,
            historicalTreatmentLinksCount = historicalTreatmentLinksCount,
            existingScopePolicyVersion = existingMedication?.scopePolicyVersion ?: 0,
            isScopeLockedByServer = isScopeLockedByServer
        )
    }
    val hasFamily = userFamilies.isNotEmpty()
    val canShareWithFamily = eligibleCreateFamilies.isNotEmpty()
    val canToggleVisibility = if (isEditing) {
        scopeEditState.canChangeScope && (existingFamilyId.isNotEmpty() || selectableEditFamilies.isNotEmpty())
    } else {
        canShareWithFamily
    }

    LaunchedEffect(Unit) {
        val uidLoaded = repository.getCurrentUserId().orEmpty()
        val loadedFamilies = repository.getUserFamilies()
        val loadedPerms = repository.getAllMyFamilyPermissions()
        currentUid = uidLoaded
        userFamilies = loadedFamilies
        familyPermsMap = loadedPerms
        if (!isEditing && shareWithFamily) {
            val eligible = CentralInventoryPolicy.eligibleFamiliesForMedicationCreate(loadedFamilies, loadedPerms)
            if (selectedFamilyId.isBlank() || eligible.none { it.familyId == selectedFamilyId }) {
                selectedFamilyId = CentralInventoryPolicy.autoSelectedFamilyIdForMedicationCreate(eligible)
            }
        }
    }

    var schedules by remember {
        mutableStateOf(
            if (existingSchedules.isNotEmpty()) {
                existingSchedules
                    .sortedBy { DateTimeUtils.normalizeHourMinute(it.horaProgramada) ?: it.horaProgramada }
                    .map { s ->
                        val normStart = DateTimeUtils.normalizeHourMinute(s.horaProgramada) ?: s.horaProgramada
                        val normEnd = DateTimeUtils.normalizeHourMinute(s.ventanaFin) ?: s.ventanaFin
                        ScheduleEntry(
                            scheduleId = s.scheduleId,
                            hora = normStart,
                            ventanaFin = normEnd,
                            dosis = MedicationFormSpec.formatQuantity(s.dosis),
                            esDiario = s.diasSemana.contains("diario") || s.diasSemana.isEmpty(),
                            diasSeleccionados = s.diasSemana.filterNot {
                                it in setOf("diario", "segun_necesidad", "puntual", "cada_2_dias")
                            }.toSet()
                        )
                    }.toMutableList()
            } else {
                mutableListOf(ScheduleEntry())
            }
        )
    }

    val initialGeneratorStartTime = remember(existingMedication?.medicationId, existingSchedules.size) {
        existingSchedules
            .mapNotNull { DateTimeUtils.normalizeHourMinute(it.horaProgramada) }
            .minOrNull()
            ?: "08:00"
    }

    fun applyGeneratedClockTimes(times: List<String>, targetFreq: AdministrationFrequencyType, intervalHrs: Int) {
        val cleanTimes = times.distinct()
        if (cleanTimes.isEmpty()) return
        schedules = cleanTimes.map { hhmm ->
            ScheduleEntry(
                hora = hhmm,
                ventanaFin = MedicationFormSpec.defaultWindowEnd(hhmm, targetFreq, intervalHrs),
                dosis = dosisText.ifBlank { "1" },
                esDiario = targetFreq != AdministrationFrequencyType.CUSTOM || customSelectedDays.isEmpty(),
                diasSeleccionados = if (targetFreq == AdministrationFrequencyType.CUSTOM) customSelectedDays else emptySet()
            )
        }.toMutableList()
    }

    fun applyPresentationDefaults(newForm: String) {
        val p = MedicationFormSpec.profileFor(newForm)
        tipo = newForm
        viaAdministracion = p.defaultRoute
        dosisUnidad = p.defaultDoseUnit
        dispenseUnit = p.defaultConsumptionUnit
        inventoryUnit = p.defaultInventoryUnit
    }

    fun addSchedule() {
        schedules = schedules.toMutableList().apply { add(ScheduleEntry(dosis = dosisText.ifBlank { "1" })) }
    }

    fun removeSchedule(index: Int) {
        if (schedules.size > 1) {
            schedules = schedules.toMutableList().apply { removeAt(index) }
        }
    }

    fun updateSchedule(index: Int, entry: ScheduleEntry) {
        val list = schedules.toMutableList()
        if (index in list.indices) {
            list[index] = entry
            schedules = list
        }
    }

    val activeProfile = remember(tipo) { MedicationFormSpec.profileFor(tipo) }

    val currentFormSnapshot = listOf(
        nombre, tipo, concentracion, viaAdministracion, dosisText, dosisUnidad,
        cantidadPorTomaText, dispenseUnit, inventoryUnit, stockCantidad, stockMinimo,
        instruccionesEspeciales, frequencyType.name, customIntervalMode, customIntervalValue,
        customSelectedDays.sorted().joinToString(","), prnReason, prnRestrictions,
        shareWithFamily.toString(), selectedFamilyId,
        schedules.joinToString("|") {
            "${it.scheduleId}:${it.hora}:${it.ventanaFin}:${it.dosis}:${it.esDiario}:${it.diasSeleccionados.sorted().joinToString(",")}"
        }
    ).joinToString("§")
    val initialFormSnapshot = remember(existingMedication?.medicationId, existingSchedules.size) { currentFormSnapshot }
    val unsavedGuard = rememberUnsavedChangesGuard(
        hasUnsavedChanges = currentFormSnapshot != initialFormSnapshot,
        onConfirmExit = onBack
    )

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (isEditing) stringResource(R.string.med_form_edit_title) else stringResource(R.string.med_form_add_title),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { unsavedGuard.requestExit() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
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
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text(stringResource(R.string.med_form_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                ExposedDropdownMenuBox(
                    expanded = tipoExpanded,
                    onExpandedChange = { tipoExpanded = it }
                ) {
                    OutlinedTextField(
                        value = MedicationIconCatalog.formDisplayName(tipo),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.med_form_presentation_label)) },
                        leadingIcon = { MedicationTypeIcon(tipo = tipo, size = 22.dp) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tipoExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = tipoExpanded,
                        onDismissRequest = { tipoExpanded = false }
                    ) {
                        tipos.forEach { t ->
                            DropdownMenuItem(
                                leadingIcon = { MedicationTypeIcon(tipo = t, size = 20.dp) },
                                text = { Text(MedicationIconCatalog.formDisplayName(t)) },
                                onClick = {
                                    applyPresentationDefaults(t)
                                    tipoExpanded = false
                                }
                            )
                        }
                    }
                }

                MedicationDoseDetailsSection(
                    formKey = tipo,
                    concentracion = concentracion,
                    onConcentracionChange = { concentracion = it },
                    dosisText = dosisText,
                    onDosisTextChange = {
                        dosisText = it
                        // Mantiene el primer horario alineado solo si no fue editado diferente.
                        if (schedules.size == 1) {
                            updateSchedule(0, schedules[0].copy(dosis = it))
                        }
                    },
                    dosisUnidad = dosisUnidad,
                    onDosisUnidadChange = { dosisUnidad = it },
                    cantidadPorTomaText = cantidadPorTomaText,
                    onCantidadPorTomaTextChange = { cantidadPorTomaText = it },
                    dispenseUnit = dispenseUnit,
                    onDispenseUnitChange = { dispenseUnit = it },
                    viaAdministracion = viaAdministracion,
                    onViaAdministracionChange = { viaAdministracion = it },
                    instruccionesEspeciales = instruccionesEspeciales,
                    onInstruccionesEspecialesChange = { instruccionesEspeciales = it }
                )

                MedicationInventorySection(
                    formKey = tipo,
                    inventoryUnit = inventoryUnit,
                    onInventoryUnitChange = { inventoryUnit = it },
                    stockActualText = stockCantidad,
                    onStockActualTextChange = { stockCantidad = it },
                    stockMinimoText = stockMinimo,
                    onStockMinimoTextChange = { stockMinimo = it }
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                stringResource(R.string.cinv_configure_schedule_opt),
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                stringResource(R.string.cinv_configure_schedule_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = configureStandaloneSchedules,
                            onCheckedChange = { configureStandaloneSchedules = it }
                        )
                    }
                }

                if (configureStandaloneSchedules) {
                    MedicationFrequencySelectorCard(
                    frequencyType = frequencyType,
                    onFrequencyTypeChange = { newFreq ->
                        frequencyType = newFreq
                        if (newFreq == AdministrationFrequencyType.CUSTOM) {
                            if (customIntervalMode == "days" && customIntervalValue.isBlank()) customIntervalValue = "2"
                        }
                    },
                    customIntervalMode = customIntervalMode,
                    onCustomIntervalModeChange = { customIntervalMode = it },
                    customIntervalValue = customIntervalValue,
                    onCustomIntervalValueChange = { customIntervalValue = it },
                    customSelectedDays = customSelectedDays,
                    onCustomSelectedDaysChange = { customSelectedDays = it },
                    prnReason = prnReason,
                    onPrnReasonChange = { prnReason = it },
                    prnRestrictions = prnRestrictions,
                    onPrnRestrictionsChange = { prnRestrictions = it },
                    initialStartTime = initialGeneratorStartTime,
                    onApplySuggestedClockTimes = { startHhMm ->
                        val intervalHrs = if (frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "hours") {
                            customIntervalValue.trim().toIntOrNull() ?: 0
                        } else 0
                        if (frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "hours" && intervalHrs !in 1..23) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.med_form_invalid_interval_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@MedicationFrequencySelectorCard
                        }
                        val times = MedicationFormSpec.suggestClockTimes(frequencyType, startHhMm, intervalHrs)
                        if (times.isNotEmpty()) {
                            val first = schedules.firstOrNull()
                            val needsConfirm = MedicationFormSpec.shouldConfirmReplaceSchedules(
                                scheduleCount = schedules.size,
                                hasPersistedSchedules = existingSchedules.isNotEmpty(),
                                firstHora = first?.hora.orEmpty(),
                                firstVentanaFin = first?.ventanaFin.orEmpty(),
                                firstDosis = first?.dosis.orEmpty(),
                                globalDosis = dosisText,
                                firstEsDiario = first?.esDiario ?: true,
                                firstSelectedDays = first?.diasSeleccionados.orEmpty()
                            )
                            if (needsConfirm) {
                                pendingGeneratedReplace = Triple(times, intervalHrs, frequencyType)
                            } else {
                                applyGeneratedClockTimes(times, frequencyType, intervalHrs)
                            }
                        }
                    }
                )
                }

                if (isEditing) {
                    AssociatedTreatmentsReadOnlyCard(associatedTreatments = associatedTreatments)
                }

                if (hasFamily || isEditing) {
                    val activeSelectedFamilyObj = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                        userFamilies.firstOrNull { it.familyId == selectedFamilyId }
                    } else null
                    val currentVisibilityText = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                        stringResource(
                            R.string.med_form_scope_current_family_fmt,
                            activeSelectedFamilyObj?.name?.ifBlank { stringResource(R.string.fss_family_fallback) }
                                ?: stringResource(R.string.fss_family_fallback)
                        )
                    } else {
                        stringResource(R.string.med_form_scope_current_personal)
                    }
                    val blockExplanation = if (isEditing && !scopeEditState.canChangeScope) {
                        when (scopeEditState.reason) {
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LEGACY_SCOPE_LOCKED ->
                                stringResource(R.string.med_form_scope_blocked_legacy)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LOCKED_BY_TREATMENT_LOCK ->
                                stringResource(R.string.med_form_scope_blocked_server_lock)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LINKED_TO_TREATMENTS ->
                                stringResource(R.string.med_form_scope_blocked_linked_fmt, activeTreatmentLinksCount)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.LINKED_TO_HISTORICAL_TREATMENTS ->
                                stringResource(R.string.med_form_scope_blocked_historical_fmt, historicalTreatmentLinksCount)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.NOT_OWNER ->
                                stringResource(R.string.med_form_scope_blocked_owner)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.NO_SOURCE_EDIT_PERMISSION ->
                                stringResource(R.string.med_form_scope_blocked_perm)
                            CentralInventoryPolicy.MedicationScopeChangeBlockReason.NONE -> null
                        }
                    } else null

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.med_form_share_title),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                                                    Icons.Default.Group
                                                } else {
                                                    Icons.Default.Lock
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                }
                                            )
                                            Text(
                                                text = currentVisibilityText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (shareWithFamily && selectedFamilyId.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = blockExplanation ?: if (canToggleVisibility) {
                                            stringResource(R.string.med_form_share_allowed_sub)
                                        } else {
                                            stringResource(R.string.med_form_share_denied_sub)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = shareWithFamily,
                                    enabled = canToggleVisibility,
                                    onCheckedChange = { checked ->
                                        shareWithFamily = checked
                                        selectedFamilyId = if (checked) {
                                            if (isEditing && existingFamilyId.isNotEmpty() && selectableEditFamilies.any { it.familyId == existingFamilyId }) {
                                                existingFamilyId
                                            } else {
                                                CentralInventoryPolicy.autoSelectedFamilyIdForMedicationCreate(selectableEditFamilies)
                                            }
                                        } else {
                                            ""
                                        }
                                    }
                                )
                            }

                            if (canToggleVisibility && shareWithFamily && selectableEditFamilies.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                Text(
                                    text = if (selectableEditFamilies.size == 1) {
                                        stringResource(R.string.med_form_family_auto_selected)
                                    } else {
                                        stringResource(R.string.med_form_family_select_label)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                selectableEditFamilies.forEach { fam ->
                                    val isSelected = selectedFamilyId == fam.familyId
                                    val isCurrentExisting = isEditing && fam.familyId == existingFamilyId
                                    val ctx = familyPermsMap[fam.familyId]
                                    val roleLabel = buildString {
                                        append(
                                            when {
                                                ctx == null -> stringResource(R.string.fss_role_none)
                                                ctx.isPrimaryAdmin -> stringResource(R.string.fss_role_primary_admin)
                                                else -> ctx.profile.label
                                            }
                                        )
                                        if (isCurrentExisting) {
                                            append(" · ")
                                            append(stringResource(R.string.med_form_scope_keep_current_hint))
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.surface,
                                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedFamilyId = fam.familyId }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            FamilyAvatar(
                                                family = fam,
                                                size = 34.dp,
                                                shape = CircleShape,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                )
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = fam.name.ifBlank { stringResource(R.string.fss_family_fallback) },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = roleLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            RadioButton(
                                                selected = isSelected,
                                                onClick = { selectedFamilyId = fam.familyId }
                                            )
                                        }
                                    }
                                }
                                if (selectableEditFamilies.size > 1 && selectedFamilyId.isBlank()) {
                                    Text(
                                        text = stringResource(R.string.med_form_family_required_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                if (configureStandaloneSchedules && frequencyType.requiresPeriodicSchedules) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = stringResource(R.string.med_form_schedules_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    schedules.forEachIndexed { index, entry ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.med_form_schedule_n, index + 1),
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (schedules.size > 1) {
                                        IconButton(
                                            onClick = {
                                                val target = schedules.getOrNull(index)
                                                val persisted = target != null && existingSchedules.any { it.scheduleId == target.scheduleId }
                                                if (persisted) {
                                                    schedulePendingDelete = target
                                                } else {
                                                    removeSchedule(index)
                                                }
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = stringResource(R.string.med_form_delete_schedule_title),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = entry.dosis,
                                    onValueChange = { v -> updateSchedule(index, entry.copy(dosis = v)) },
                                    label = { Text(stringResource(R.string.med_form_dose_at_schedule, dosisUnidad)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = if (activeProfile.allowsDecimal) KeyboardType.Decimal else KeyboardType.Number
                                    )
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MedTimeSelectorField(
                                        label = stringResource(R.string.med_form_start_time_req),
                                        timeHhMm = entry.hora,
                                        onTimeSelected = { v ->
                                            val curIntHrs = if (frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "hours") {
                                                customIntervalValue.trim().toIntOrNull() ?: 0
                                            } else 0
                                            val prevDefaultEnd = MedicationFormSpec.defaultWindowEnd(entry.hora, frequencyType, curIntHrs)
                                            val keepCustomEnd = entry.ventanaFin.isNotBlank() &&
                                                entry.ventanaFin != entry.hora &&
                                                entry.ventanaFin != prevDefaultEnd
                                            val nextEnd = if (keepCustomEnd) entry.ventanaFin
                                            else MedicationFormSpec.defaultWindowEnd(v, frequencyType, curIntHrs)
                                            updateSchedule(index, entry.copy(hora = v, ventanaFin = nextEnd))
                                        },
                                        dialogTitle = stringResource(R.string.med_form_start_time_dialog),
                                        modifier = Modifier.weight(1f)
                                    )
                                    MedTimeSelectorField(
                                        label = stringResource(R.string.med_form_window_end),
                                        timeHhMm = entry.ventanaFin,
                                        onTimeSelected = { v -> updateSchedule(index, entry.copy(ventanaFin = v)) },
                                        dialogTitle = stringResource(R.string.med_form_window_end_dialog),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (frequencyType != AdministrationFrequencyType.ALTERNATE_DAYS &&
                                    frequencyType != AdministrationFrequencyType.CUSTOM
                                ) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(stringResource(R.string.med_form_every_day), style = MaterialTheme.typography.bodyMedium)
                                        Switch(
                                            checked = entry.esDiario,
                                            onCheckedChange = { v -> updateSchedule(index, entry.copy(esDiario = v)) }
                                        )
                                    }

                                    if (!entry.esDiario) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            diasSemana.forEach { dia ->
                                                val selected = dia in entry.diasSeleccionados
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        val updatedDays = if (selected) entry.diasSeleccionados - dia else entry.diasSeleccionados + dia
                                                        updateSchedule(index, entry.copy(diasSeleccionados = updatedDays))
                                                    },
                                                    label = { Text(MedicationFormSpec.weekDayDisplayLabel(dia)) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { addSchedule() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.med_form_add_schedule))
                    }
                }

                MedPrimaryButton(
                    text = if (isEditing) stringResource(R.string.action_save_changes) else stringResource(R.string.med_form_save_med),
                    icon = MedIcons.Save,
                    enabled = nombre.isNotBlank() &&
                        (!shareWithFamily || selectedFamilyId.isNotBlank()) &&
                        (!configureStandaloneSchedules || !frequencyType.requiresPeriodicSchedules || schedules.isNotEmpty()),
                    isLoading = saving,
                    onClick = {
                        if (nombre.isBlank()) return@MedPrimaryButton
                        if (configureStandaloneSchedules && frequencyType.requiresPeriodicSchedules) {
                            val invalidEntry = schedules.indexOfFirst {
                                DateTimeUtils.parseHourMinuteOrNull(it.hora) == null
                            }
                            if (invalidEntry >= 0) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.med_form_invalid_start_toast, invalidEntry + 1),
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@MedPrimaryButton
                            }
                            val ignoreDays = frequencyType == AdministrationFrequencyType.ALTERNATE_DAYS ||
                                frequencyType == AdministrationFrequencyType.CUSTOM
                            val conflictHour = MedicationFormSpec.findConflictingScheduleHour(
                                entries = schedules.map { entry ->
                                    MedicationFormSpec.ScheduleConflictInput(
                                        hora = entry.hora,
                                        esDiario = entry.esDiario,
                                        selectedDays = if (frequencyType == AdministrationFrequencyType.CUSTOM) customSelectedDays else entry.diasSeleccionados
                                    )
                                },
                                ignoreDaySelection = ignoreDays
                            )
                            if (conflictHour != null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.med_form_duplicate_schedule_toast, DateTimeUtils.formatTimeForDisplay(conflictHour)),
                                    Toast.LENGTH_LONG
                                ).show()
                                return@MedPrimaryButton
                            }
                        }
                        val stockVal = MedicationFormSpec.parseDecimal(stockCantidad) ?: 0.0
                        val minVal = MedicationFormSpec.parseDecimal(stockMinimo) ?: 5.0
                        if (stockVal < 0.0 || minVal < 0.0) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.cinv_negative_stock_err),
                                Toast.LENGTH_LONG
                            ).show()
                            return@MedPrimaryButton
                        }
                        val doseVal = MedicationFormSpec.parseDecimal(dosisText) ?: 0.0
                        val consumeVal = (
                            if (cantidadPorTomaText.isBlank() && activeProfile.supportsFreeInstructionAmount) 0.0
                            else (MedicationFormSpec.parseDecimal(cantidadPorTomaText) ?: 1.0)
                            ).coerceAtLeast(0.0)
                        val intervalHrs = when {
                            frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "hours" ->
                                customIntervalValue.trim().toIntOrNull() ?: 0
                            frequencyType.defaultIntervalHours > 0 -> frequencyType.defaultIntervalHours
                            else -> 0
                        }
                        val intervalDays = when {
                            frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "days" ->
                                customIntervalValue.trim().toIntOrNull() ?: 0
                            frequencyType.defaultIntervalDays > 0 -> frequencyType.defaultIntervalDays
                            else -> 0
                        }
                        val freqSummary = MedicationFormSpec.buildFrequencySummary(
                            type = frequencyType,
                            intervalHours = intervalHrs,
                            intervalDays = intervalDays,
                            selectedDays = customSelectedDays,
                            prnReason = prnReason,
                            prnRestrictions = prnRestrictions
                        )

                        val resolvedScope = CentralInventoryPolicy.resolveMedicationFamilyIdForSave(
                            isEditing = isEditing,
                            existingFamilyId = existingFamilyId,
                            shareWithFamily = shareWithFamily,
                            selectedFamilyId = selectedFamilyId,
                            eligibleFamilies = if (isEditing) selectableEditFamilies else eligibleCreateFamilies,
                            allowScopeChange = isEditing && scopeEditState.canChangeScope,
                            activeTreatmentLinksCount = activeTreatmentLinksCount,
                            historicalTreatmentLinksCount = historicalTreatmentLinksCount,
                            existingOwnerUid = existingMedication?.userId.orEmpty(),
                            currentUid = currentUid,
                            sourcePermContext = if (existingFamilyId.isNotEmpty()) familyPermsMap[existingFamilyId] else null,
                            existingScopePolicyVersion = existingMedication?.scopePolicyVersion ?: 0,
                            isScopeLockedByServer = isScopeLockedByServer
                        )
                        if (resolvedScope.isFailure) {
                            Toast.makeText(
                                context,
                                resolvedScope.exceptionOrNull()?.message ?: context.getString(R.string.med_form_family_required_hint),
                                Toast.LENGTH_LONG
                            ).show()
                            return@MedPrimaryButton
                        }
                        val targetFamilyIdResolved = resolvedScope.getOrThrow()

                        if (isEditing && targetFamilyIdResolved != existingFamilyId) {
                            pendingVisibilityConfirmFamilyId = targetFamilyIdResolved
                            return@MedPrimaryButton
                        }

                        val familyId = targetFamilyIdResolved
                        saving = true
                        val medId = existingMedication?.medicationId ?: UUID.randomUUID().toString()

                        scope.launch {
                            try {
                                val currentUserId = repository.getCurrentUserId() ?: ""
                                val medication = (existingMedication ?: Medication(
                                    medicationId = medId,
                                    patientId = patientId,
                                    userId = currentUserId,
                                    activo = true
                                )).copy(
                                    medicationId = medId,
                                    familyId = familyId,
                                    nombre = nombre.trim(),
                                    tipo = tipo,
                                    stockCantidad = stockVal,
                                    stockMinimo = minVal,
                                    stockDisponible = if (isEditing && stockVal == existingMedication?.stockCantidad) {
                                        existingMedication?.stockDisponible ?: (stockVal > 0.0)
                                    } else {
                                        stockVal > 0.0
                                    },
                                    inventoryUnit = inventoryUnit.ifBlank { activeProfile.defaultInventoryUnit },
                                    dispenseUnit = dispenseUnit.ifBlank { activeProfile.defaultConsumptionUnit },
                                    concentracion = concentracion.trim(),
                                    viaAdministracion = viaAdministracion.ifBlank { activeProfile.defaultRoute },
                                    dosisPorToma = doseVal,
                                    dosisUnidad = dosisUnidad.ifBlank { activeProfile.defaultDoseUnit },
                                    cantidadPorToma = consumeVal,
                                    frecuencia = freqSummary,
                                    frecuenciaTipo = frequencyType.name,
                                    intervaloHoras = intervalHrs,
                                    intervaloDias = intervalDays,
                                    diasFrecuencia = if (frequencyType == AdministrationFrequencyType.CUSTOM) {
                                        customSelectedDays.toList()
                                    } else emptyList(),
                                    motivoUso = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnReason.trim() else "",
                                    restriccionesUso = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnRestrictions.trim() else "",
                                    instruccionesEspeciales = instruccionesEspeciales.trim(),
                                    sinFrecuenciaPeriodica = !frequencyType.requiresPeriodicSchedules
                                )

                                if (isEditing) {
                                    repository.updateMedicationDetails(
                                        medication = medication,
                                        allowVisibilityChange = scopeEditState.canChangeScope
                                    )
                                } else {
                                    repository.saveMedication(medication, isNew = true)
                                }

                                val existingIds = existingSchedules.map { it.scheduleId }.toSet()
                                if (!configureStandaloneSchedules) {
                                    // Solo limpia horarios sueltos si existían y el usuario apagó la opción.
                                    existingIds.forEach { id -> repository.deleteSchedule(id) }
                                } else if (!frequencyType.requiresPeriodicSchedules) {
                                    // Reemplaza horarios periódicos previos por uno no-recurrente para preservar referencia.
                                    existingIds.forEach { id -> repository.deleteSchedule(id) }
                                    val metaSchedule = MedicationSchedule(
                                        scheduleId = UUID.randomUUID().toString(),
                                        medicationId = medId,
                                        familyId = familyId,
                                        horaProgramada = "",
                                        ventanaInicio = "",
                                        ventanaFin = "",
                                        dosis = doseVal.coerceAtLeast(0.0),
                                        diasSemana = MedicationFormSpec.scheduleDaysForFrequency(frequencyType, emptySet()),
                                        frecuenciaTipo = frequencyType.name,
                                        intervaloDias = 0,
                                        esSegunNecesidad = frequencyType == AdministrationFrequencyType.AS_NEEDED,
                                        esPuntual = frequencyType == AdministrationFrequencyType.ONE_TIME,
                                        notasHorario = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnReason.trim() else ""
                                    )
                                    repository.saveSchedule(metaSchedule, isNew = true)
                                } else {
                                    val currentIds = schedules.map { it.scheduleId }.toSet()
                                    existingIds.subtract(currentIds).forEach { id ->
                                        repository.deleteSchedule(id)
                                    }
                                    val todayIso = DateTimeUtils.getTodayString()
                                    schedules.forEach { entry ->
                                        val horaVal = entry.hora.trim().ifBlank { "08:00" }
                                        val finVal = entry.ventanaFin.trim().ifBlank { horaVal }
                                        val dosisVal = MedicationFormSpec.parseDecimal(entry.dosis) ?: doseVal
                                        val dias = when {
                                            frequencyType == AdministrationFrequencyType.ALTERNATE_DAYS -> listOf("cada_2_dias")
                                            frequencyType == AdministrationFrequencyType.CUSTOM ->
                                                MedicationFormSpec.scheduleDaysForFrequency(frequencyType, customSelectedDays)
                                            entry.esDiario -> listOf("diario")
                                            else -> entry.diasSeleccionados.toList().ifEmpty { listOf("diario") }
                                        }
                                        val prevSchedule = existingSchedules.firstOrNull { it.scheduleId == entry.scheduleId }
                                        val preservedAnchor = if (
                                            intervalDays > 1 &&
                                            prevSchedule != null &&
                                            prevSchedule.intervaloDias == intervalDays &&
                                            prevSchedule.fechaInicioFrecuencia.isNotBlank()
                                        ) {
                                            prevSchedule.fechaInicioFrecuencia
                                        } else if (intervalDays > 1) {
                                            todayIso
                                        } else ""
                                        val schedule = MedicationSchedule(
                                            scheduleId = entry.scheduleId,
                                            medicationId = medId,
                                            familyId = familyId,
                                            horaProgramada = horaVal,
                                            ventanaInicio = horaVal,
                                            ventanaFin = finVal,
                                            dosis = dosisVal,
                                            diasSemana = dias,
                                            frecuenciaTipo = frequencyType.name,
                                            intervaloDias = intervalDays,
                                            fechaInicioFrecuencia = preservedAnchor,
                                            esSegunNecesidad = false,
                                            esPuntual = false
                                        )
                                        repository.saveSchedule(schedule, isNew = prevSchedule == null)
                                    }
                                }
                                val appContext = context.applicationContext
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                    runCatching { repository.syncDeviceReminders(appContext) }
                                }
                                saving = false
                                unsavedGuard.markSaved()
                                onBack()
                            } catch (e: Exception) {
                                saving = false
                                Toast.makeText(
                                    context,
                                    e.message ?: context.getString(R.string.med_form_save_error_toast),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    pendingVisibilityConfirmFamilyId?.let { targetFamId ->
        val fromLabel = if (existingFamilyId.isBlank()) {
            stringResource(R.string.med_form_scope_current_personal)
        } else {
            val fromName = userFamilies.firstOrNull { it.familyId == existingFamilyId }?.name
                ?.ifBlank { stringResource(R.string.fss_family_fallback) }
                ?: stringResource(R.string.fss_family_fallback)
            stringResource(R.string.med_form_scope_current_family_fmt, fromName)
        }
        val toLabel = if (targetFamId.isBlank()) {
            stringResource(R.string.med_form_scope_current_personal)
        } else {
            val toName = userFamilies.firstOrNull { it.familyId == targetFamId }?.name
                ?.ifBlank { stringResource(R.string.fss_family_fallback) }
                ?: stringResource(R.string.fss_family_fallback)
            stringResource(R.string.med_form_scope_current_family_fmt, toName)
        }
        val hasStandaloneScheds = existingSchedules.isNotEmpty() || (configureStandaloneSchedules && schedules.isNotEmpty())
        AlertDialog(
            onDismissRequest = {
                pendingVisibilityConfirmFamilyId = null
                shareWithFamily = existingFamilyId.isNotEmpty()
                selectedFamilyId = existingFamilyId
            },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = if (targetFamId.isBlank()) Icons.Default.Lock else Icons.Default.Group,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.med_vis_confirm_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.med_vis_confirm_body_fmt, fromLabel, toLabel),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (hasStandaloneScheds) {
                        Text(
                            text = stringResource(R.string.med_vis_confirm_sched_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        pendingVisibilityConfirmFamilyId = null
                        val stockVal = MedicationFormSpec.parseDecimal(stockCantidad) ?: 0.0
                        val minVal = MedicationFormSpec.parseDecimal(stockMinimo) ?: 5.0
                        val doseVal = MedicationFormSpec.parseDecimal(dosisText) ?: 0.0
                        val consumeVal = (
                            if (cantidadPorTomaText.isBlank() && activeProfile.supportsFreeInstructionAmount) 0.0
                            else (MedicationFormSpec.parseDecimal(cantidadPorTomaText) ?: 1.0)
                            ).coerceAtLeast(0.0)
                        val intervalHrs = when {
                            frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "hours" ->
                                customIntervalValue.trim().toIntOrNull() ?: 0
                            frequencyType.defaultIntervalHours > 0 -> frequencyType.defaultIntervalHours
                            else -> 0
                        }
                        val intervalDays = when {
                            frequencyType == AdministrationFrequencyType.CUSTOM && customIntervalMode == "days" ->
                                customIntervalValue.trim().toIntOrNull() ?: 0
                            frequencyType.defaultIntervalDays > 0 -> frequencyType.defaultIntervalDays
                            else -> 0
                        }
                        val freqSummary = MedicationFormSpec.buildFrequencySummary(
                            type = frequencyType,
                            intervalHours = intervalHrs,
                            intervalDays = intervalDays,
                            selectedDays = customSelectedDays,
                            prnReason = prnReason,
                            prnRestrictions = prnRestrictions
                        )
                        val medId = existingMedication?.medicationId ?: UUID.randomUUID().toString()
                        saving = true
                        scope.launch {
                            try {
                                val medication = existingMedication!!.copy(
                                    medicationId = medId,
                                    familyId = targetFamId,
                                    nombre = nombre.trim(),
                                    tipo = tipo,
                                    stockCantidad = stockVal,
                                    stockMinimo = minVal,
                                    stockDisponible = if (stockVal == existingMedication.stockCantidad) {
                                        existingMedication.stockDisponible
                                    } else {
                                        stockVal > 0.0
                                    },
                                    inventoryUnit = inventoryUnit.ifBlank { activeProfile.defaultInventoryUnit },
                                    dispenseUnit = dispenseUnit.ifBlank { activeProfile.defaultConsumptionUnit },
                                    concentracion = concentracion.trim(),
                                    viaAdministracion = viaAdministracion.ifBlank { activeProfile.defaultRoute },
                                    dosisPorToma = doseVal,
                                    dosisUnidad = dosisUnidad.ifBlank { activeProfile.defaultDoseUnit },
                                    cantidadPorToma = consumeVal,
                                    frecuencia = freqSummary,
                                    frecuenciaTipo = frequencyType.name,
                                    intervaloHoras = intervalHrs,
                                    intervaloDias = intervalDays,
                                    diasFrecuencia = if (frequencyType == AdministrationFrequencyType.CUSTOM) {
                                        customSelectedDays.toList()
                                    } else emptyList(),
                                    motivoUso = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnReason.trim() else "",
                                    restriccionesUso = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnRestrictions.trim() else "",
                                    instruccionesEspeciales = instruccionesEspeciales.trim(),
                                    sinFrecuenciaPeriodica = !frequencyType.requiresPeriodicSchedules
                                )
                                repository.updateMedicationDetails(
                                    medication = medication,
                                    allowVisibilityChange = true
                                )
                                val existingIds = existingSchedules.map { it.scheduleId }.toSet()
                                if (!configureStandaloneSchedules) {
                                    existingIds.forEach { id -> repository.deleteSchedule(id) }
                                } else if (!frequencyType.requiresPeriodicSchedules) {
                                    existingIds.forEach { id -> repository.deleteSchedule(id) }
                                    val metaSchedule = MedicationSchedule(
                                        scheduleId = UUID.randomUUID().toString(),
                                        medicationId = medId,
                                        familyId = targetFamId,
                                        horaProgramada = "",
                                        ventanaInicio = "",
                                        ventanaFin = "",
                                        dosis = doseVal.coerceAtLeast(0.0),
                                        diasSemana = MedicationFormSpec.scheduleDaysForFrequency(frequencyType, emptySet()),
                                        frecuenciaTipo = frequencyType.name,
                                        intervaloDias = 0,
                                        esSegunNecesidad = frequencyType == AdministrationFrequencyType.AS_NEEDED,
                                        esPuntual = frequencyType == AdministrationFrequencyType.ONE_TIME,
                                        notasHorario = if (frequencyType == AdministrationFrequencyType.AS_NEEDED) prnReason.trim() else ""
                                    )
                                    repository.saveSchedule(metaSchedule, isNew = true)
                                } else {
                                    val currentIds = schedules.map { it.scheduleId }.toSet()
                                    existingIds.subtract(currentIds).forEach { id ->
                                        repository.deleteSchedule(id)
                                    }
                                    val todayIso = DateTimeUtils.getTodayString()
                                    schedules.forEach { entry ->
                                        val horaVal = entry.hora.trim().ifBlank { "08:00" }
                                        val finVal = entry.ventanaFin.trim().ifBlank { horaVal }
                                        val dosisVal = MedicationFormSpec.parseDecimal(entry.dosis) ?: doseVal
                                        val dias = when {
                                            frequencyType == AdministrationFrequencyType.ALTERNATE_DAYS -> listOf("cada_2_dias")
                                            frequencyType == AdministrationFrequencyType.CUSTOM ->
                                                MedicationFormSpec.scheduleDaysForFrequency(frequencyType, customSelectedDays)
                                            entry.esDiario -> listOf("diario")
                                            else -> entry.diasSeleccionados.toList().ifEmpty { listOf("diario") }
                                        }
                                        val prevSchedule = existingSchedules.firstOrNull { it.scheduleId == entry.scheduleId }
                                        val preservedAnchor = if (
                                            intervalDays > 1 &&
                                            prevSchedule != null &&
                                            prevSchedule.intervaloDias == intervalDays &&
                                            prevSchedule.fechaInicioFrecuencia.isNotBlank()
                                        ) {
                                            prevSchedule.fechaInicioFrecuencia
                                        } else if (intervalDays > 1) {
                                            todayIso
                                        } else ""
                                        val schedule = MedicationSchedule(
                                            scheduleId = entry.scheduleId,
                                            medicationId = medId,
                                            familyId = targetFamId,
                                            horaProgramada = horaVal,
                                            ventanaInicio = horaVal,
                                            ventanaFin = finVal,
                                            dosis = dosisVal,
                                            diasSemana = dias,
                                            frecuenciaTipo = frequencyType.name,
                                            intervaloDias = intervalDays,
                                            fechaInicioFrecuencia = preservedAnchor,
                                            esSegunNecesidad = false,
                                            esPuntual = false
                                        )
                                        repository.saveSchedule(schedule, isNew = prevSchedule == null)
                                    }
                                }
                                val appContext = context.applicationContext
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                    runCatching { repository.syncDeviceReminders(appContext) }
                                }
                                saving = false
                                unsavedGuard.markSaved()
                                onBack()
                            } catch (e: Exception) {
                                saving = false
                                Toast.makeText(
                                    context,
                                    e.message ?: context.getString(R.string.med_form_save_error_toast),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) {
                    ActionButtonLabel(stringResource(R.string.med_vis_confirm_btn), MedIcons.Save, iconSize = 16.dp)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        pendingVisibilityConfirmFamilyId = null
                        shareWithFamily = existingFamilyId.isNotEmpty()
                        selectedFamilyId = existingFamilyId
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    pendingGeneratedReplace?.let { (times, intervalHrs, targetFreq) ->
        ConfirmReplaceSchedulesDialog(
            currentCount = schedules.size,
            currentTimes = schedules.map { it.hora },
            generatedTimes = times,
            windowMinutes = MedicationFormSpec.suggestedWindowMinutes(targetFreq, intervalHrs),
            onConfirm = {
                applyGeneratedClockTimes(times, targetFreq, intervalHrs)
                pendingGeneratedReplace = null
            },
            onDismiss = { pendingGeneratedReplace = null }
        )
    }

    schedulePendingDelete?.let { entry ->
        ConfirmDestructiveDialog(
            visible = true,
            title = stringResource(R.string.med_form_delete_schedule_title),
            message = stringResource(R.string.med_form_delete_schedule_msg),
            itemDescription = "${entry.hora} · ${entry.dosis} $dosisUnidad",
            consequences = stringResource(R.string.med_form_delete_schedule_consequences),
            confirmLabel = stringResource(R.string.action_confirm).uppercase(AppLocaleManager.activeLocale()),
            onConfirm = {
                val idx = schedules.indexOfFirst { it.scheduleId == entry.scheduleId }
                if (idx >= 0) removeSchedule(idx)
                schedulePendingDelete = null
            },
            onDismiss = { schedulePendingDelete = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssociatedTreatmentsReadOnlyCard(
    associatedTreatments: List<CentralInventoryPolicy.AssociatedTreatmentInfo>
) {
    val sem = MedTheme.colors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, sem.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MedicalServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.med_assoc_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                CircularCounterBadge(
                    count = associatedTreatments.size,
                    tone = if (associatedTreatments.isEmpty()) CounterBadgeTone.NEUTRAL else CounterBadgeTone.PRIMARY,
                    size = CounterBadgeSize.COMPACT,
                    showZero = true
                )
            }
            Text(
                text = stringResource(R.string.med_assoc_readonly_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (associatedTreatments.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, sem.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.med_assoc_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    associatedTreatments.forEach { info ->
                        val scopeBg = if (info.isPersonal) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        }
                        val scopeFg = if (info.isPersonal) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        val scopeText = if (info.isPersonal) {
                            stringResource(R.string.tr_med_vis_personal)
                        } else if (info.familyName.isNotBlank()) {
                            stringResource(R.string.med_form_scope_current_family_fmt, info.familyName)
                        } else {
                            stringResource(R.string.tr_med_vis_family)
                        }
                        val statusText = when {
                            info.linkArchived -> stringResource(R.string.med_assoc_status_link_archived)
                            info.treatmentArchived -> stringResource(R.string.med_assoc_status_archived)
                            info.isFinalized -> stringResource(R.string.med_assoc_status_finalized)
                            else -> stringResource(R.string.med_assoc_status_active)
                        }
                        val statusBg = when {
                            info.linkArchived || info.treatmentArchived -> MaterialTheme.colorScheme.surfaceVariant
                            info.isFinalized -> sem.warningContainer
                            else -> sem.successContainer
                        }
                        val statusFg = when {
                            info.linkArchived || info.treatmentArchived -> MaterialTheme.colorScheme.onSurfaceVariant
                            info.isFinalized -> sem.onWarningContainer
                            else -> sem.onSuccessContainer
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, sem.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = info.treatmentName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detailMeta = buildList {
                                    if (info.patientName.isNotBlank()) add(info.patientName)
                                    if (info.dosisSummary.isNotBlank()) add(info.dosisSummary)
                                }.joinToString(" · ")
                                if (detailMeta.isNotEmpty()) {
                                    Text(
                                        text = detailMeta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = scopeBg
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (info.isPersonal) Icons.Default.Lock else Icons.Default.Group,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = scopeFg
                                            )
                                            Text(
                                                text = scopeText,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = scopeFg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = statusBg
                                    ) {
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = statusFg,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
}
