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
import kotlinx.coroutines.launch
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import java.util.UUID

data class ScheduleEntry(
    val scheduleId: String = UUID.randomUUID().toString(),
    val hora: String = "08:00",
    val ventanaFin: String = "09:00",
    val dosis: String = "1",
    val esDiario: Boolean = true,
    val diasSeleccionados: Set<String> = emptySet()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMedicationScreen(
    patientId: String,
    onBack: () -> Unit,
    existingMedication: Medication? = null,
    existingSchedules: List<MedicationSchedule> = emptyList()
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val repository = FirebaseRepository()
    val scope = rememberCoroutineScope()
    val isEditing = existingMedication != null

    var nombre by remember { mutableStateOf(existingMedication?.nombre ?: "") }
    var tipo by remember { mutableStateOf(existingMedication?.tipo ?: "pastilla") }
    var stockCantidad by remember { mutableStateOf(
        if (existingMedication != null) existingMedication.stockCantidad.toInt().toString()
        else "0"
    ) }
    var saving by remember { mutableStateOf(false) }
    var tipoExpanded by remember { mutableStateOf(false) }
    var hasFamily by remember { mutableStateOf(false) }
    var shareWithFamily by remember { mutableStateOf(existingMedication?.familyId?.isNotBlank() ?: false) }

    val tipos = listOf("pastilla", "gotas", "crema", "inyeccion")
    val diasSemana = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo")

    LaunchedEffect(Unit) {
        val fid = repository.getUserFamilyId()
        hasFamily = fid.isNotBlank()
    }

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

    fun addSchedule() {
        schedules = schedules.toMutableList().apply { add(ScheduleEntry()) }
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

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (isEditing) "Editar medicamento" else "Agregar medicamento",
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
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
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre del medicamento") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                ExposedDropdownMenuBox(
                    expanded = tipoExpanded,
                    onExpandedChange = { tipoExpanded = it }
                ) {
                    OutlinedTextField(
                        value = tipo.replaceFirstChar { it.uppercase() },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tipo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tipoExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                    ExposedDropdownMenu(
                        expanded = tipoExpanded,
                        onDismissRequest = { tipoExpanded = false }
                    ) {
                        tipos.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.replaceFirstChar { it.uppercase() }) },
                                onClick = {
                                    tipo = t
                                    tipoExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = stockCantidad,
                    onValueChange = { stockCantidad = it },
                    label = { Text("Stock total") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                if (hasFamily) {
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
                                    "Visible para todos los miembros",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = shareWithFamily,
                                onCheckedChange = { shareWithFamily = it }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    text = "Horarios",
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
                                    text = "Horario ${index + 1}",
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (schedules.size > 1) {
                                    IconButton(
                                        onClick = { removeSchedule(index) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Eliminar horario",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = entry.dosis,
                                    onValueChange = { v -> updateSchedule(index, entry.copy(dosis = v)) },
                                    label = { Text("Dosis") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                                OutlinedTextField(
                                    value = entry.hora,
                                    onValueChange = { v -> updateSchedule(index, entry.copy(hora = v)) },
                                    label = { Text("Hora") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    placeholder = { Text("08:00") }
                                )
                                OutlinedTextField(
                                    value = entry.ventanaFin,
                                    onValueChange = { v -> updateSchedule(index, entry.copy(ventanaFin = v)) },
                                    label = { Text("Fin") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    placeholder = { Text("09:00") }
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Todos los dias", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = entry.esDiario,
                                    onCheckedChange = { v -> updateSchedule(index, entry.copy(esDiario = v)) }
                                )
                            }

                            if (!entry.esDiario) {
                                Spacer(modifier = Modifier.height(8.dp))
                                diasSemana.forEach { dia ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 1.dp)
                                    ) {
                                        Checkbox(
                                            checked = dia in entry.diasSeleccionados,
                                            onCheckedChange = { checked ->
                                                val nuevosDias = if (checked)
                                                    entry.diasSeleccionados + dia
                                                else
                                                    entry.diasSeleccionados - dia
                                                updateSchedule(index, entry.copy(diasSeleccionados = nuevosDias))
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = dia.replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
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
                    Text("Agregar horario")
                }

                Button(
                    onClick = {
                        if (nombre.isBlank() || schedules.isEmpty()) return@Button
                        saving = true
                        val stockVal = stockCantidad.toDoubleOrNull() ?: 0.0
                        val medId = existingMedication?.medicationId ?: UUID.randomUUID().toString()

                        scope.launch {
                            try {
                                val userFamilyId = repository.getUserFamilyId()
                                val familyId = if (shareWithFamily) userFamilyId else ""
                                if (isEditing) {
                                    repository.updateMedication(medId, nombre.trim(), tipo, stockVal)
                                    val existingIds = existingSchedules.map { it.scheduleId }.toSet()
                                    val currentIds = schedules.map { it.scheduleId }.toSet()
                                    existingIds.subtract(currentIds).forEach { id ->
                                        repository.deleteSchedule(id)
                                    }
                                } else {
                                    val currentUserId = repository.getCurrentUserId() ?: ""
                                    val medication = Medication(
                                        medicationId = medId,
                                        patientId = patientId,
                                        familyId = familyId,
                                        userId = currentUserId,
                                        nombre = nombre.trim(),
                                        activo = true,
                                        stockDisponible = true,
                                        tipo = tipo,
                                        stockCantidad = stockVal
                                    )
                                    repository.saveMedication(medication)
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
                                saving = false
                                onBack()
                            } catch (e: Exception) {
                                saving = false
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = nombre.isNotBlank() && schedules.isNotEmpty() && !saving
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isEditing) "Guardar cambios" else "Guardar medicamento")
                    }
                }
            }
        }
    }
}
