package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentDetailScreen(
    treatmentId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onAddMedication: (String) -> Unit,
    onEditMedication: (String) -> Unit,
    onTreatmentHome: (String) -> Unit,
    onDeleteMedication: (String, String) -> Unit,
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(treatmentId) {
        Log.d("TreatmentDetail", "LaunchedEffect: loadTreatment $treatmentId")
        viewModel.loadTreatment(treatmentId)
        viewModel.loadStockMovements(treatmentId)
    }

    val treatment = uiState.currentTreatment

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    },
                    title = {
                        Column {
                            Text(treatment?.nombre ?: "Tratamiento", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            treatment?.let {
                                Text("${it.patientName} - ${it.estado}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            treatment?.let { onTreatmentHome(treatmentId) }
                        }) {
                            Icon(Icons.Default.Home, contentDescription = "Inicio del tratamiento")
                        }
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            treatment?.let { onEdit(treatmentId) }
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            floatingActionButton = {
                if (selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { SoundManager.playClick(context); onAddMedication(treatmentId) },
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Agregar medicamento")
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            when {
                uiState.isLoading -> {
                    Log.d("TreatmentDetailRender", "branch=loading isLoading=${uiState.isLoading} treatment=${treatment?.treatmentId}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.error != null && treatment == null -> {
                    Log.d("TreatmentDetailRender", "branch=error error=${uiState.error} treatment=${treatment?.treatmentId}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Error", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text(uiState.error ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { viewModel.loadTreatment(treatmentId) }) {
                                Text("Reintentar")
                            }
                        }
                    }
                }
                treatment == null -> {
                    Log.d("TreatmentDetailRender", "branch=not_found treatment=${treatment?.treatmentId}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Text("Tratamiento no encontrado", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    Log.d("TreatmentDetailRender", "branch=content treatment=${treatment?.treatmentId} meds=${uiState.medications.size}")
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        treatment?.let { t ->
                            if (t.notas.isNotBlank()) {
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                ) {
                                    Text(t.notas, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        TabRow(selectedTabIndex = selectedTab) {
                            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                                Text("Medicamentos", modifier = Modifier.padding(12.dp))
                            }
                            Tab(selected = selectedTab == 1, onClick = {
                                selectedTab = 1
                                viewModel.loadHistoricalLogs(treatmentId, uiState.historicalDate.ifBlank { DateTimeUtils.getTodayString() })
                            }) {
                                Text("Registro", modifier = Modifier.padding(12.dp))
                            }
                            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                                Text("Historial", modifier = Modifier.padding(12.dp))
                            }
                        }

                        when (selectedTab) {
                            0 -> MedicationsTab(
                                medications = uiState.medications,
                                cantidades = uiState.medicationCantidades,
                                onEdit = { onEditMedication(it) },
                                onDelete = { onDeleteMedication(it, treatmentId) }
                            )
                            1 -> HistoricalLogsTab(
                                date = uiState.historicalDate.ifBlank { DateTimeUtils.getTodayString() },
                                logs = uiState.historicalLogs,
                                medicationNames = uiState.medicationNames,
                                onPreviousDay = { viewModel.navigateHistoricalDate(treatmentId, -1) },
                                onNextDay = { viewModel.navigateHistoricalDate(treatmentId, 1) }
                            )
                            2 -> HistoryTab(movements = uiState.stockMovements)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MedicationsTab(
    medications: List<TreatmentMedication>,
    cantidades: Map<String, Double>,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    if (medications.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Sin medicamentos", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(medications, key = { it.medicationId }) { med ->
                val cantidad = cantidades[med.medicationId] ?: med.stockActual
                val cantStr = if (cantidad % 1.0 == 0.0) cantidad.toInt().toString() else cantidad.toString()
                val minStr = if (med.stockMinimo % 1.0 == 0.0) med.stockMinimo.toInt().toString() else med.stockMinimo.toString()
                val lowStock = cantidad <= med.stockMinimo && cantidad > 0
                val outOfStock = cantidad <= 0

                Card(
                    onClick = { onEdit(med.medicationId) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            outOfStock -> MaterialTheme.colorScheme.errorContainer
                            lowStock -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(med.nombre, style = MaterialTheme.typography.titleMedium)
                                Text(med.tipo.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(med.medicationId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Stock: $cantStr / ${med.stockInicial} (min: $minStr)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (outOfStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        if (med.dosis > 0) {
                            Text("Dosis: ${med.dosis} - Frecuencia: ${med.frecuencia.ifBlank { "N/A" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalLogsTab(
    date: String,
    logs: List<MedicationLog>,
    medicationNames: Map<String, String>,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(onClick = onPreviousDay) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Día anterior")
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            Text(
                DateTimeUtils.formatDateDisplay(date),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onNextDay) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Día siguiente")
            }
        }

        if (logs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.HourglassEmpty, contentDescription = null, modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("Sin registros para esta fecha",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(logs, key = { it.logId }) { log ->
                    val estadoIcon = when (log.estado) {
                        "tomado" -> Icons.Default.CheckCircle
                        "olvidado" -> Icons.Default.Warning
                        else -> Icons.Default.HourglassEmpty
                    }
                    val estadoColor = when (log.estado) {
                        "tomado" -> MaterialTheme.colorScheme.primary
                        "olvidado" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.outline
                    }
                    val estadoLabel = when (log.estado) {
                        "tomado" -> "Tomado"
                        "olvidado" -> "No tomado"
                        else -> "Pendiente"
                    }

                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(estadoIcon, contentDescription = null,
                                tint = estadoColor, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(medicationNames[log.medicationId] ?: log.medicationId.take(8),
                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Row {
                                    Text(estadoLabel, style = MaterialTheme.typography.labelSmall, color = estadoColor)
                                    if (log.horaReal != null) {
                                        Text(" · ${DateTimeUtils.formatTimeForDisplay(log.horaReal)}",
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (log.fueraDeHorario) {
                                        Text(" · Fuera de horario",
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                                if (log.razon != null) {
                                    Text("Razón: ${log.razon}", style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text(log.horaProgramada, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(movements: List<StockMovement>) {
    if (movements.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Sin historial", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(movements, key = { it.movementId }) { mov ->
                val actionLabel = when (mov.accion) {
                    "consumo" -> "Consumo"
                    "reversion" -> "Reversión"
                    "no_tomado" -> "No tomado"
                    "ajuste_manual" -> "Ajuste manual"
                    else -> mov.accion
                }
                val cantidadStr = if (mov.cantidadModificada != 0.0)
                    (if (mov.cantidadModificada > 0) "+" else "") + mov.cantidadModificada.toString()
                else "—"

                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(mov.medicationName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("$actionLabel · $cantidadStr", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${mov.fecha} ${mov.hora}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (mov.usuarioResponsable.isNotBlank()) {
                        Text("por ${mov.usuarioResponsable}",
                            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
