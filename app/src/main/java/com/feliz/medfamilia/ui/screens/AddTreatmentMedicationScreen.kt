package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTreatmentMedicationScreen(
    treatmentId: String,
    existingMedication: TreatmentMedication? = null,
    existingSchedules: List<MedicationSchedule> = emptyList(),
    onBack: () -> Unit,
    onSave: (TreatmentMedication) -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val isEditing = existingMedication != null
    val scope = rememberCoroutineScope()
    val repository = FirebaseRepository()

    var nombre by remember { mutableStateOf(existingMedication?.nombre ?: "") }
    var tipo by remember { mutableStateOf(existingMedication?.tipo ?: "pastilla") }
    var dosis by remember { mutableStateOf(
        if (existingMedication != null) existingMedication.dosis.toString() else "1"
    ) }
    var frecuencia by remember { mutableStateOf(existingMedication?.frecuencia ?: "") }
    var cantidadPorToma by remember { mutableStateOf(
        (if (existingMedication != null) existingMedication.cantidadPorToma.toInt().toString() else "1")
    ) }
    var stockInicial by remember { mutableStateOf(
        (if (existingMedication != null) existingMedication.stockInicial.toInt().toString() else "0")
    ) }
    var stockActual by remember { mutableStateOf(
        (if (existingMedication != null) existingMedication.stockActual.toInt().toString() else "0")
    ) }
    var stockMinimo by remember { mutableStateOf(
        (if (existingMedication != null) existingMedication.stockMinimo.toInt().toString() else "5")
    ) }
    var tipoExpanded by remember { mutableStateOf(false) }
    var treatmentFamilyId by remember { mutableStateOf("") }
    var treatmentLoaded by remember { mutableStateOf(false) }

    val tipos = listOf("pastilla", "capsula", "gotas", "crema", "inyeccion", "jarabe", "spray", "polvo")

    LaunchedEffect(Unit) {
        val treatment = repository.getTreatment(treatmentId)
        treatmentFamilyId = treatment?.familyId ?: ""
        treatmentLoaded = true
        android.util.Log.d("AddTreatmentMed", "treatment loaded: familyId='$treatmentFamilyId'")
    }
    val diasSemana = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo")
    var schedulesLoading by remember { mutableStateOf(isEditing && existingSchedules.isEmpty()) }

    var schedules by remember {
        mutableStateOf(
            if (existingSchedules.isNotEmpty()) {
                existingSchedules.map { s ->
                    ScheduleEntry(
                        scheduleId = s.scheduleId,
                        hora = s.horaProgramada,
                        ventanaFin = s.ventanaFin,
                        dosis = if (s.dosis % 1.0 == 0.0) s.dosis.toInt().toString() else s.dosis.toString(),
                        esDiario = s.diasSemana.contains("diario"),
                        diasSeleccionados = s.diasSemana.filter { it != "diario" }.toSet()
                    )
                }.toMutableList()
            } else {
                mutableListOf(ScheduleEntry())
            }
        )
    }

    LaunchedEffect(existingMedication) {
        if (isEditing && existingSchedules.isEmpty() && existingMedication != null) {
            try {
                val loaded = repository.getSchedules(existingMedication.medicationId)
                if (loaded.isNotEmpty()) {
                    schedules = loaded.map { s ->
                        ScheduleEntry(
                            scheduleId = s.scheduleId,
                            hora = s.horaProgramada,
                            ventanaFin = s.ventanaFin,
                            dosis = if (s.dosis % 1.0 == 0.0) s.dosis.toInt().toString() else s.dosis.toString(),
                            esDiario = s.diasSemana.contains("diario"),
                            diasSeleccionados = s.diasSemana.filter { it != "diario" }.toSet()
                        )
                    }.toMutableList()
                }
            } catch (e: Exception) {
                android.util.Log.e("AddTreatmentMed", "loadSchedules failed", e)
            }
            schedulesLoading = false
        }
    }

    fun addSchedule() { schedules = schedules.toMutableList().apply { add(ScheduleEntry()) } }
    fun removeSchedule(index: Int) { if (schedules.size > 1) schedules = schedules.toMutableList().apply { removeAt(index) } }
    fun updateSchedule(index: Int, entry: ScheduleEntry) {
        val list = schedules.toMutableList()
        if (index in list.indices) { list[index] = entry; schedules = list }
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(if (isEditing) "Editar medicamento" else "Agregar medicamento",
                            fontWeight = FontWeight.SemiBold)
                    },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = MaterialTheme.colorScheme.background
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
                    value = nombre, onValueChange = { nombre = it },
                    label = { Text("Nombre del medicamento") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                ExposedDropdownMenuBox(expanded = tipoExpanded, onExpandedChange = { tipoExpanded = it }) {
                    OutlinedTextField(
                        value = tipo.replaceFirstChar { it.uppercase() },
                        onValueChange = {}, readOnly = true,
                        label = { Text("Tipo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tipoExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                        shape = RoundedCornerShape(12.dp), singleLine = true
                    )
                    ExposedDropdownMenu(expanded = tipoExpanded, onDismissRequest = { tipoExpanded = false }) {
                        tipos.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.replaceFirstChar { it.uppercase() }) },
                                onClick = { tipo = t; tipoExpanded = false }
                            )
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = dosis, onValueChange = { dosis = it },
                        label = { Text("Dosis") }, modifier = Modifier.weight(1f),
                        singleLine = true, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = cantidadPorToma, onValueChange = { cantidadPorToma = it },
                        label = { Text("Cant./toma") }, modifier = Modifier.weight(1f),
                        singleLine = true, shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                OutlinedTextField(
                    value = frecuencia, onValueChange = { frecuencia = it },
                    label = { Text("Frecuencia (ej: cada 8h, diario, etc.)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Stock", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = stockInicial, onValueChange = { stockInicial = it },
                                label = { Text("Stock inicial") }, modifier = Modifier.weight(1f),
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = stockActual, onValueChange = { stockActual = it },
                                label = { Text("Stock actual") }, modifier = Modifier.weight(1f),
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = stockMinimo, onValueChange = { stockMinimo = it },
                                label = { Text("Stock min.") }, modifier = Modifier.weight(1f),
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }
                }

                if (treatmentFamilyId.isNotBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Compartir con familia", fontWeight = FontWeight.Medium)
                                Text(
                                    "Siempre activo para tratamientos familiares",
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text("Horarios", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

                schedules.forEachIndexed { index, entry ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Horario ${index + 1}", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                if (schedules.size > 1) {
                                    IconButton(onClick = { removeSchedule(index) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Eliminar",
                                            modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = entry.dosis, onValueChange = { v -> updateSchedule(index, entry.copy(dosis = v)) },
                                    label = { Text("Dosis") }, modifier = Modifier.weight(1f),
                                    singleLine = true, shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                OutlinedTextField(
                                    value = entry.hora, onValueChange = { v -> updateSchedule(index, entry.copy(hora = v)) },
                                    label = { Text("Hora") }, modifier = Modifier.weight(1f),
                                    singleLine = true, shape = RoundedCornerShape(12.dp),
                                    placeholder = { Text("08:00") }
                                )
                                OutlinedTextField(
                                    value = entry.ventanaFin, onValueChange = { v -> updateSchedule(index, entry.copy(ventanaFin = v)) },
                                    label = { Text("Fin") }, modifier = Modifier.weight(1f),
                                    singleLine = true, shape = RoundedCornerShape(12.dp),
                                    placeholder = { Text("09:00") }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Todos los dias")
                                Switch(checked = entry.esDiario, onCheckedChange = { v -> updateSchedule(index, entry.copy(esDiario = v)) })
                            }
                            if (!entry.esDiario) {
                                Spacer(Modifier.height(8.dp))
                                diasSemana.forEach { dia ->
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                                        Checkbox(
                                            checked = dia in entry.diasSeleccionados,
                                            onCheckedChange = { checked ->
                                                val nuevosDias = if (checked) entry.diasSeleccionados + dia else entry.diasSeleccionados - dia
                                                updateSchedule(index, entry.copy(diasSeleccionados = nuevosDias))
                                            }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(dia.replaceFirstChar { it.uppercase() })
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(onClick = { addSchedule() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar horario")
                }

                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        if (nombre.isBlank() || schedules.isEmpty()) return@Button
                        val medId = existingMedication?.medicationId ?: UUID.randomUUID().toString()
                        scope.launch {
                            try {
                                val familyId = treatmentFamilyId
                                val med = TreatmentMedication(
                                    medicationId = medId,
                                    familyId = familyId,
                                    treatmentId = treatmentId,
                                    nombre = nombre.trim(),
                                    tipo = tipo,
                                    dosis = dosis.toDoubleOrNull() ?: 0.0,
                                    frecuencia = frecuencia.trim(),
                                    cantidadPorToma = cantidadPorToma.toDoubleOrNull() ?: 1.0,
                                    stockInicial = stockInicial.toDoubleOrNull() ?: 0.0,
                                    stockActual = stockActual.toDoubleOrNull() ?: 0.0,
                                    stockMinimo = stockMinimo.toDoubleOrNull() ?: 5.0
                                )
                                if (isEditing) {
                                    repository.updateTreatmentMedication(medId, nombre.trim(), tipo, med.stockActual, med.stockMinimo)
                                    val existingIds = existingSchedules.map { it.scheduleId }.toSet()
                                    val currentIds = schedules.map { it.scheduleId }.toSet()
                                    existingIds.subtract(currentIds).forEach { id ->
                                        repository.deleteSchedule(id)
                                    }
                                }
                                schedules.forEach { entry ->
                                    val horaVal = entry.hora.trim().ifBlank { "08:00" }
                                    val finVal = entry.ventanaFin.trim().ifBlank { horaVal }
                                    val dosisVal = entry.dosis.toDoubleOrNull() ?: 1.0
                                    val dias = if (entry.esDiario) listOf("diario") else entry.diasSeleccionados.toList()
                                    val schedule = MedicationSchedule(
                                        scheduleId = entry.scheduleId,
                                        medicationId = medId,
                                        familyId = familyId,
                                        horaProgramada = horaVal,
                                        ventanaInicio = horaVal,
                                        ventanaFin = finVal,
                                        dosis = dosisVal,
                                        diasSemana = dias
                                    )
                                    repository.saveSchedule(schedule)
                                }
                                onSave(med)
                            } catch (e: Exception) {
                                android.util.Log.e("AddTreatmentMed", "save failed", e)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = nombre.isNotBlank() && schedules.isNotEmpty() && treatmentLoaded
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Guardar medicamento")
                }
            }
        }
    }
}
