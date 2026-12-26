package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.ConfirmReplaceSchedulesDialog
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
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.MedicationFormSpec
import com.feliz.medfamilia.util.MedicationIconCatalog
import com.feliz.medfamilia.util.NetworkUtils
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTreatmentMedicationScreen(
    treatmentId: String,
    existingMedication: TreatmentMedication? = null,
    existingSchedules: List<MedicationSchedule> = emptyList(),
    onBack: () -> Unit,
    onSave: (TreatmentMedication) -> Unit = {},
    onSaveMedication: (suspend (TreatmentMedication) -> Result<Unit>)? = null,
    onSaveMedicationStep: (suspend (TreatmentMedication, Boolean, Boolean) -> Result<Unit>)? = null,
    onFinalizeSave: (suspend (String) -> Unit)? = null,
    onSavedWithMessage: ((String) -> Unit)? = null,
    onSaved: () -> Unit = onBack,
    onCreateInInventory: () -> Unit = {},
    onOpenInventoryEdit: ((inventoryItemId: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val darkTheme = MedTheme.isDark
    val isEditing = existingMedication != null
    val scope = rememberCoroutineScope()
    val repository = remember { FirebaseRepository() }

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
    var dosis by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.dosis)
            else "1"
        )
    }
    var dosisUnidad by remember {
        mutableStateOf(existingMedication?.dosisUnidad?.ifBlank { initialProfile.defaultDoseUnit } ?: initialProfile.defaultDoseUnit)
    }
    var cantidadPorToma by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.cantidadPorToma)
            else "1"
        )
    }
    var dispenseUnit by remember {
        mutableStateOf(existingMedication?.dispenseUnit?.ifBlank { initialProfile.defaultConsumptionUnit } ?: initialProfile.defaultConsumptionUnit)
    }
    var inventoryUnit by remember {
        mutableStateOf(existingMedication?.inventoryUnit?.ifBlank { initialProfile.defaultInventoryUnit } ?: initialProfile.defaultInventoryUnit)
    }
    var stockInicial by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.stockInicial)
            else "0"
        )
    }
    var stockActual by remember {
        mutableStateOf(
            if (existingMedication != null) MedicationFormSpec.formatQuantity(existingMedication.stockActual)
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

    var tipoExpanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val isSubmitting = remember { AtomicBoolean(false) }
    var persistedMedId by remember(existingMedication?.medicationId) { mutableStateOf(existingMedication?.medicationId) }
    var medicationPersisted by remember(existingMedication?.medicationId) { mutableStateOf(isEditing) }
    var notificationSent by remember(existingMedication?.medicationId) { mutableStateOf(isEditing) }
    var lastPersistedMedPayload by remember(existingMedication?.medicationId) { mutableStateOf<TreatmentMedication?>(null) }
    var saveErrorMessage by remember { mutableStateOf<String?>(null) }
    var schedulePendingDelete by remember { mutableStateOf<ScheduleEntry?>(null) }
    var pendingGeneratedReplace by remember { mutableStateOf<Triple<List<String>, Int, AdministrationFrequencyType>?>(null) }
    var treatmentFamilyId by remember { mutableStateOf("") }
    var loadedTreatment by remember { mutableStateOf<com.feliz.medfamilia.data.model.Treatment?>(null) }
    var treatmentLoaded by remember { mutableStateOf(false) }

    // Inventario centralizado: seleccionar un medicamento existente sin crear duplicados.
    val isLinkedExisting = isEditing && existingMedication?.inventoryItemId.orEmpty().isNotBlank()
    val requiresInventoryPick = !isEditing
    var inventoryRefreshToken by remember { mutableStateOf(0) }
    var inventoryCandidates by remember { mutableStateOf<List<com.feliz.medfamilia.data.model.Medication>>(emptyList()) }
    var existingLinksInTreatment by remember { mutableStateOf<List<TreatmentMedication>>(emptyList()) }
    var inventoryLoading by remember { mutableStateOf(!isEditing || isLinkedExisting) }
    var linkedInventoryAccessible by remember { mutableStateOf(true) }
    var inventorySearch by remember { mutableStateOf("") }
    var selectedInventoryMed by remember { mutableStateOf<com.feliz.medfamilia.data.model.Medication?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inventoryRefreshToken++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val tipos = MedicationIconCatalog.selectorFormKeys
    val diasSemana = MedicationFormSpec.WEEK_DAYS

    LaunchedEffect(treatmentId, inventoryRefreshToken) {
        val treatment = repository.getTreatment(treatmentId)
        loadedTreatment = treatment
        treatmentFamilyId = treatment?.familyId ?: ""
        treatmentLoaded = true
        if (!isEditing) {
            inventoryLoading = true
            val scopeMeds = repository.getMedications("paciente_principal", treatmentFamilyId)
            inventoryCandidates = scopeMeds
            existingLinksInTreatment = repository.getTreatmentMedications(treatmentId, treatmentFamilyId)
            // Si el medicamento seleccionado fue editado en inventario, refrescar su ficha viva.
            selectedInventoryMed?.let { sel ->
                selectedInventoryMed = scopeMeds.firstOrNull { it.medicationId == sel.medicationId }
            }
            inventoryLoading = false
        } else if (isLinkedExisting) {
            val invId = existingMedication!!.inventoryItemId
            inventoryLoading = true
            val fetched = repository.getMedicationsByIds(listOf(invId))[invId]
            selectedInventoryMed = fetched
            linkedInventoryAccessible = fetched != null
            inventoryLoading = false
        }
    }

    var schedulesLoading by remember { mutableStateOf(isEditing && existingSchedules.isEmpty()) }
    var loadedExistingSchedules by remember { mutableStateOf(existingSchedules) }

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

    fun applySelectedInventoryMed(med: com.feliz.medfamilia.data.model.Medication) {
        selectedInventoryMed = med
        nombre = med.nombre
        val p = MedicationFormSpec.profileFor(med.tipo)
        tipo = med.tipo.ifBlank { "pastilla" }
        concentracion = med.concentracion
        viaAdministracion = med.viaAdministracion.ifBlank { p.defaultRoute }
        inventoryUnit = med.inventoryUnit.ifBlank { p.defaultInventoryUnit }
        dispenseUnit = med.dispenseUnit.ifBlank { p.defaultConsumptionUnit }
        dosisUnidad = med.dosisUnidad.ifBlank { p.defaultDoseUnit }
        val suggestedDose = med.dosisPorToma.takeIf { it > 0.0 } ?: 1.0
        dosis = MedicationFormSpec.formatQuantity(suggestedDose)
        cantidadPorToma = MedicationFormSpec.formatQuantity(med.cantidadPorToma.takeIf { it > 0.0 } ?: 1.0)
        stockInicial = MedicationFormSpec.formatQuantity(med.stockCantidad)
        stockActual = MedicationFormSpec.formatQuantity(med.stockCantidad)
        stockMinimo = MedicationFormSpec.formatQuantity(med.stockMinimo)
        if (instruccionesEspeciales.isBlank()) {
            instruccionesEspeciales = med.instruccionesEspeciales
        }
        if (schedules.size == 1) {
            schedules = mutableListOf(schedules[0].copy(dosis = dosis))
        }
    }

    val initialGeneratorStartTime = remember(existingMedication?.medicationId, loadedExistingSchedules.size) {
        loadedExistingSchedules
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
                dosis = dosis.ifBlank { "1" },
                esDiario = targetFreq != AdministrationFrequencyType.CUSTOM || customSelectedDays.isEmpty(),
                diasSeleccionados = if (targetFreq == AdministrationFrequencyType.CUSTOM) customSelectedDays else emptySet()
            )
        }.toMutableList()
    }

    LaunchedEffect(existingMedication) {
        if (isEditing && existingSchedules.isEmpty() && existingMedication != null) {
            try {
                val loaded = repository.getSchedules(existingMedication.medicationId, existingMedication.familyId)
                loadedExistingSchedules = loaded
                if (loaded.isNotEmpty()) {
                    val first = loaded.first()
                    if (first.esSegunNecesidad) {
                        frequencyType = AdministrationFrequencyType.AS_NEEDED
                    } else if (first.esPuntual) {
                        frequencyType = AdministrationFrequencyType.ONE_TIME
                    } else if (first.frecuenciaTipo.isNotBlank()) {
                        frequencyType = AdministrationFrequencyType.fromStored(first.frecuenciaTipo, existingMedication.frecuencia)
                    }
                    if (customSelectedDays.isEmpty()) {
                        customSelectedDays = first.diasSemana.filterNot {
                            it in setOf("diario", "segun_necesidad", "puntual", "cada_2_dias")
                        }.toSet()
                    }
                    schedules = loaded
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
                }
            } catch (e: Exception) {
                android.util.Log.e("AddTreatmentMed", "loadSchedules failed", e)
            }
            schedulesLoading = false
        }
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
        schedules = schedules.toMutableList().apply { add(ScheduleEntry(dosis = dosis.ifBlank { "1" })) }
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
        nombre, tipo, concentracion, viaAdministracion, dosis, dosisUnidad,
        cantidadPorToma, dispenseUnit, inventoryUnit, stockInicial, stockActual, stockMinimo,
        instruccionesEspeciales, frequencyType.name, customIntervalMode, customIntervalValue,
        customSelectedDays.sorted().joinToString(","), prnReason, prnRestrictions,
        schedules.joinToString("|") {
            "${it.scheduleId}:${it.hora}:${it.ventanaFin}:${it.dosis}:${it.esDiario}:${it.diasSeleccionados.sorted().joinToString(",")}"
        }
    ).joinToString("§")
    var initialFormSnapshot by remember(existingMedication?.medicationId) { mutableStateOf<String?>(null) }
    LaunchedEffect(schedulesLoading, existingMedication?.medicationId) {
        if (!schedulesLoading && initialFormSnapshot == null) {
            initialFormSnapshot = currentFormSnapshot
        }
    }
    val hasUnsavedChanges = initialFormSnapshot != null && currentFormSnapshot != initialFormSnapshot
    val unsavedGuard = rememberUnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges && !saving,
        onConfirmExit = onBack
    )
    BackHandler(enabled = saving) { /* Evita cancelar un guardado en curso en Firebase */ }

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
                        IconButton(
                            enabled = !saving,
                            onClick = { SoundManager.playClick(context); unsavedGuard.requestExit() }
                        ) {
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
                if (requiresInventoryPick && selectedInventoryMed == null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.cinv_pick_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = inventorySearch,
                                onValueChange = { inventorySearch = it },
                                placeholder = { Text(stringResource(R.string.cinv_pick_search_ph)) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            val filtered = remember(inventoryCandidates, treatmentFamilyId, inventorySearch) {
                                com.feliz.medfamilia.util.CentralInventoryPolicy.filterEligibleForTreatment(
                                    inventoryMeds = inventoryCandidates,
                                    treatmentFamilyId = treatmentFamilyId,
                                    query = inventorySearch
                                )
                            }
                            when {
                                inventoryLoading -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    }
                                }
                                filtered.isEmpty() -> {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Inventory2,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.cinv_pick_empty_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = stringResource(R.string.cinv_pick_empty_sub),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                else -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        filtered.forEach { candidate ->
                                            val elig = com.feliz.medfamilia.util.CentralInventoryPolicy.evaluateLinkEligibility(
                                                inventoryMed = candidate,
                                                treatmentFamilyId = treatmentFamilyId,
                                                existingLinksInTreatment = existingLinksInTreatment
                                            )
                                            val stockLabel = MedicationFormSpec.formatStockWithUnit(
                                                candidate.stockCantidad,
                                                candidate.inventoryUnit,
                                                candidate.tipo
                                            )
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (elig.allowed) {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                                    },
                                                    contentColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                onClick = {
                                                    if (elig.allowed) {
                                                        SoundManager.playClick(context)
                                                        applySelectedInventoryMed(candidate)
                                                    }
                                                },
                                                enabled = elig.allowed
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    MedicationTypeIcon(tipo = candidate.tipo, size = 24.dp)
                                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            text = candidate.nombre,
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        val sub = listOfNotNull(
                                                            candidate.concentracion.takeIf { it.isNotBlank() },
                                                            stockLabel
                                                        ).joinToString(" · ")
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (!elig.allowed) {
                                                        Text(
                                                            text = stringResource(R.string.cinv_already_added),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    SoundManager.playClick(context)
                                    onCreateInInventory()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                ActionButtonLabel(
                                    text = stringResource(R.string.cinv_create_in_inv_btn),
                                    icon = Icons.Default.Add,
                                    iconSize = 18.dp
                                )
                            }
                        }
                    }
                } else {
                    if (requiresInventoryPick || isLinkedExisting) {
                        val liveStock = selectedInventoryMed?.stockCantidad ?: existingMedication?.stockActual ?: 0.0
                        val liveUnit = selectedInventoryMed?.inventoryUnit?.ifBlank { inventoryUnit } ?: inventoryUnit
                        val liveType = selectedInventoryMed?.tipo?.ifBlank { tipo } ?: tipo
                        val stockSummary = MedicationFormSpec.formatStockWithUnit(liveStock, liveUnit, liveType)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MedicationTypeIcon(tipo = liveType, size = 26.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = nombre.ifBlank { selectedInventoryMed?.nombre.orEmpty() },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val meta = listOfNotNull(
                                            concentracion.takeIf { it.isNotBlank() },
                                            MedicationIconCatalog.formDisplayName(liveType)
                                        ).joinToString(" · ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (requiresInventoryPick && !medicationPersisted) {
                                        androidx.compose.material3.TextButton(
                                            enabled = !saving,
                                            onClick = {
                                                saveErrorMessage = null
                                                selectedInventoryMed = null
                                            }
                                        ) {
                                            Text(stringResource(R.string.cinv_change_med_btn))
                                        }
                                    }
                                }
                                if (isLinkedExisting && !linkedInventoryAccessible) {
                                    Text(
                                        text = stringResource(R.string.tr_med_inv_private_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.cinv_shared_stock_fmt, stockSummary),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.cinv_shared_stock_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isLinkedExisting && onOpenInventoryEdit != null) {
                                        val invId = existingMedication?.inventoryItemId.orEmpty()
                                        if (invId.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = { onOpenInventoryEdit(invId) },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(stringResource(R.string.cinv_manage_stock_in_inv))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = nombre,
                            onValueChange = { nombre = it },
                            label = { Text(stringResource(R.string.med_form_name_label)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        ExposedDropdownMenuBox(expanded = tipoExpanded, onExpandedChange = { tipoExpanded = it }) {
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
                            ExposedDropdownMenu(expanded = tipoExpanded, onDismissRequest = { tipoExpanded = false }) {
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
                    }

                MedicationDoseDetailsSection(
                    formKey = tipo,
                    concentracion = concentracion,
                    onConcentracionChange = { concentracion = it },
                    dosisText = dosis,
                    onDosisTextChange = {
                        dosis = it
                        if (schedules.size == 1) updateSchedule(0, schedules[0].copy(dosis = it))
                    },
                    dosisUnidad = dosisUnidad,
                    onDosisUnidadChange = { dosisUnidad = it },
                    cantidadPorTomaText = cantidadPorToma,
                    onCantidadPorTomaTextChange = { cantidadPorToma = it },
                    dispenseUnit = dispenseUnit,
                    onDispenseUnitChange = { dispenseUnit = it },
                    viaAdministracion = viaAdministracion,
                    onViaAdministracionChange = { viaAdministracion = it },
                    instruccionesEspeciales = instruccionesEspeciales,
                    onInstruccionesEspecialesChange = { instruccionesEspeciales = it }
                )

                if (!requiresInventoryPick && !isLinkedExisting) {
                    MedicationInventorySection(
                        formKey = tipo,
                        inventoryUnit = inventoryUnit,
                        onInventoryUnitChange = { inventoryUnit = it },
                        stockActualText = stockActual,
                        onStockActualTextChange = { stockActual = it },
                        stockMinimoText = stockMinimo,
                        onStockMinimoTextChange = { stockMinimo = it },
                        stockInicialText = stockInicial,
                        onStockInicialTextChange = { stockInicial = it }
                    )
                }

                MedicationFrequencySelectorCard(
                    frequencyType = frequencyType,
                    onFrequencyTypeChange = { newFreq ->
                        frequencyType = newFreq
                        if (newFreq == AdministrationFrequencyType.CUSTOM && customIntervalMode == "days" && customIntervalValue.isBlank()) {
                            customIntervalValue = "2"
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
                                hasPersistedSchedules = loadedExistingSchedules.isNotEmpty(),
                                firstHora = first?.hora.orEmpty(),
                                firstVentanaFin = first?.ventanaFin.orEmpty(),
                                firstDosis = first?.dosis.orEmpty(),
                                globalDosis = dosis,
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

                if (treatmentFamilyId.isNotBlank()) {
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
                            Column {
                                Text(stringResource(R.string.med_form_share_title), fontWeight = FontWeight.Medium)
                                Text(
                                    stringResource(R.string.med_form_share_always_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = true,
                                onCheckedChange = {},
                                enabled = false,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    checkedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledCheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    disabledCheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        }
                    }
                }

                if (frequencyType.requiresPeriodicSchedules) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(stringResource(R.string.med_form_schedules_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

                    schedules.forEachIndexed { index, entry ->
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.med_form_schedule_n, index + 1), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    if (schedules.size > 1) {
                                        IconButton(
                                            onClick = {
                                                val target = schedules.getOrNull(index)
                                                val persisted = target != null && loadedExistingSchedules.any { it.scheduleId == target.scheduleId }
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
                                                contentDescription = stringResource(R.string.action_delete),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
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
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(stringResource(R.string.med_form_every_day))
                                        Switch(checked = entry.esDiario, onCheckedChange = { v -> updateSchedule(index, entry.copy(esDiario = v)) })
                                    }
                                    if (!entry.esDiario) {
                                        Spacer(Modifier.height(8.dp))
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

                    OutlinedButton(onClick = { addSchedule() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.med_form_add_schedule))
                    }
                }

                saveErrorMessage?.let { errMsg ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                MedPrimaryButton(
                    text = if (isEditing) stringResource(R.string.action_save_changes) else stringResource(R.string.med_form_save_med),
                    icon = MedIcons.Save,
                    enabled = nombre.isNotBlank() && treatmentLoaded && !schedulesLoading && !saving &&
                        (!frequencyType.requiresPeriodicSchedules || schedules.isNotEmpty()),
                    isLoading = saving,
                    onClick = {
                        SoundManager.playClick(context)
                        if (saving || !isSubmitting.compareAndSet(false, true)) return@MedPrimaryButton
                        fun abortWithError(msg: String) {
                            saveErrorMessage = msg
                            isSubmitting.set(false)
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                        saveErrorMessage = null
                        if (requiresInventoryPick && selectedInventoryMed == null) {
                            abortWithError(context.getString(R.string.cinv_select_required_err))
                            return@MedPrimaryButton
                        }
                        if (nombre.isBlank()) {
                            isSubmitting.set(false)
                            return@MedPrimaryButton
                        }
                        val currentTreatment = loadedTreatment
                        if (currentTreatment != null && !com.feliz.medfamilia.util.TreatmentPolicies.canEdit(currentTreatment)) {
                            abortWithError(
                                context.getString(
                                    R.string.med_form_treatment_locked_toast,
                                    AppLocaleManager.localizedStatusLabel(context, currentTreatment.estado).lowercase(AppLocaleManager.activeLocale())
                                )
                            )
                            return@MedPrimaryButton
                        }
                        if (frequencyType.requiresPeriodicSchedules) {
                            val invalidEntry = schedules.indexOfFirst {
                                DateTimeUtils.parseHourMinuteOrNull(it.hora) == null
                            }
                            if (invalidEntry >= 0) {
                                abortWithError(context.getString(R.string.med_form_invalid_start_toast, invalidEntry + 1))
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
                                abortWithError(
                                    context.getString(
                                        R.string.med_form_duplicate_schedule_toast,
                                        DateTimeUtils.formatTimeForDisplay(conflictHour)
                                    )
                                )
                                return@MedPrimaryButton
                            }
                        }
                        if (!NetworkUtils.checkConnection(context)) {
                            abortWithError(context.getString(R.string.med_form_no_internet_err))
                            return@MedPrimaryButton
                        }
                        val medId = persistedMedId ?: UUID.randomUUID().toString()
                        val doseVal = MedicationFormSpec.parseDecimal(dosis) ?: 0.0
                        val consumeVal = (
                            if (cantidadPorToma.isBlank() && activeProfile.supportsFreeInstructionAmount) 0.0
                            else (MedicationFormSpec.parseDecimal(cantidadPorToma) ?: 1.0)
                            ).coerceAtLeast(0.0)
                        val initStockVal = MedicationFormSpec.parseDecimal(stockInicial) ?: 0.0
                        val currentStockVal = MedicationFormSpec.parseDecimal(stockActual) ?: 0.0
                        val minStockVal = MedicationFormSpec.parseDecimal(stockMinimo) ?: 5.0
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

                        saving = true
                        scope.launch {
                            var medStepCompleted = medicationPersisted
                            try {
                                val familyId = treatmentFamilyId
                                val med = (existingMedication ?: TreatmentMedication(
                                    medicationId = medId,
                                    treatmentId = treatmentId
                                )).copy(
                                    medicationId = medId,
                                    inventoryItemId = selectedInventoryMed?.medicationId
                                        ?: existingMedication?.inventoryItemId.orEmpty(),
                                    familyId = familyId,
                                    treatmentId = treatmentId,
                                    nombre = nombre.trim(),
                                    tipo = tipo,
                                    dosis = doseVal,
                                    frecuencia = freqSummary,
                                    cantidadPorToma = consumeVal,
                                    stockInicial = initStockVal,
                                    stockActual = currentStockVal,
                                    stockMinimo = minStockVal,
                                    inventoryUnit = inventoryUnit.ifBlank { activeProfile.defaultInventoryUnit },
                                    dispenseUnit = dispenseUnit.ifBlank { activeProfile.defaultConsumptionUnit },
                                    concentracion = concentracion.trim(),
                                    viaAdministracion = viaAdministracion.ifBlank { activeProfile.defaultRoute },
                                    dosisUnidad = dosisUnidad.ifBlank { activeProfile.defaultDoseUnit },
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
                                // Guardar primero el medicamento para que firestore.rules pueda validar
                                // medicationTreatmentIsActive(medicationId) antes de crear o editar horarios.
                                // Si ya se guardó en un intento previo sin cambios en la ficha (p. ej. falló un horario),
                                // omitimos reescribir el enlace para evitar errores de permiso o duplicados.
                                val needMedWrite = !medicationPersisted || lastPersistedMedPayload != med
                                if (needMedWrite) {
                                    val saveIsNew = !medicationPersisted
                                    val sendNotify = !notificationSent
                                    when {
                                        onSaveMedicationStep != null -> {
                                            val saveMedRes = onSaveMedicationStep(med, saveIsNew, sendNotify)
                                            if (saveMedRes.isFailure) {
                                                val err = saveMedRes.exceptionOrNull()
                                                val msg = err?.message?.takeIf { it.isNotBlank() }
                                                    ?: context.getString(R.string.med_form_save_error_toast)
                                                saveErrorMessage = msg
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                return@launch
                                            }
                                        }
                                        onSaveMedication != null -> {
                                            val saveMedRes = onSaveMedication(med)
                                            if (saveMedRes.isFailure) {
                                                val err = saveMedRes.exceptionOrNull()
                                                val msg = err?.message?.takeIf { it.isNotBlank() }
                                                    ?: context.getString(R.string.med_form_save_error_toast)
                                                saveErrorMessage = msg
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                return@launch
                                            }
                                        }
                                        else -> {
                                            repository.saveTreatmentMedication(med, isNew = saveIsNew)
                                        }
                                    }
                                    persistedMedId = medId
                                    medicationPersisted = true
                                    notificationSent = true
                                    lastPersistedMedPayload = med
                                    medStepCompleted = true
                                }

                                val existingIds = loadedExistingSchedules.map { it.scheduleId }.toSet()
                                if (!frequencyType.requiresPeriodicSchedules) {
                                    existingIds.forEach { id ->
                                        repository.deleteSchedule(id, rethrowOnError = true)
                                        loadedExistingSchedules = loadedExistingSchedules.filterNot { it.scheduleId == id }
                                    }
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
                                    loadedExistingSchedules = listOf(metaSchedule)
                                } else {
                                    val currentIds = schedules.map { it.scheduleId }.toSet()
                                    existingIds.subtract(currentIds).forEach { id ->
                                        repository.deleteSchedule(id, rethrowOnError = true)
                                        loadedExistingSchedules = loadedExistingSchedules.filterNot { it.scheduleId == id }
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
                                        val prevSchedule = loadedExistingSchedules.firstOrNull { it.scheduleId == entry.scheduleId }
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
                                        loadedExistingSchedules = loadedExistingSchedules
                                            .filterNot { it.scheduleId == schedule.scheduleId } + schedule
                                    }
                                }

                                // Actualizar lista, horarios, registros de hoy y recordatorios ANTES de cerrar el formulario.
                                if (onFinalizeSave != null) {
                                    onFinalizeSave(treatmentId)
                                } else {
                                    runCatching { repository.syncDeviceReminders(context) }
                                }

                                val successMsg = if (isEditing) {
                                    context.getString(R.string.med_form_updated_ok)
                                } else {
                                    context.getString(R.string.med_form_added_to_treatment_ok)
                                }
                                saveErrorMessage = null
                                unsavedGuard.markSaved()
                                when {
                                    onSavedWithMessage != null -> {
                                        onSavedWithMessage(successMsg)
                                    }
                                    onSaveMedicationStep != null || onSaveMedication != null -> {
                                        Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show()
                                        onSaved()
                                    }
                                    else -> {
                                        Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show()
                                        onSave(med)
                                    }
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                android.util.Log.e("AddTreatmentMed", "save failed", e)
                                val rawReason = e.message?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.med_form_save_error_toast)
                                val msg = if (medStepCompleted && !isEditing) {
                                    context.getString(R.string.med_form_schedule_partial_err, rawReason)
                                } else {
                                    rawReason
                                }
                                saveErrorMessage = msg
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            } finally {
                                saving = false
                                isSubmitting.set(false)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                }
            }
        }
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
