package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.HomeUiState
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NotificationHistory
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    patientId: String,
    onLogout: () -> Unit,
    onOpenDrawer: () -> Unit,
    onTreatmentClick: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(LocalContext.current)),
    treatmentViewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val treatmentState by treatmentViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()

    var showLogoutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(patientId) {
        Log.d("HomeScreen", "LaunchedEffect: loadData patientId=$patientId")
        viewModel.loadData(patientId)
        treatmentViewModel.loadTreatments()
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("Cerrar sesión", fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text("¿Estás seguro de que deseas cerrar sesión?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        SoundManager.playClick(context)
                        onLogout()
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    SoundManager.playClick(context)
                    showLogoutDialog = false
                }) {
                    Text("Cancelar")
                }
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            onOpenDrawer()
                        }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menú")
                        }
                    },
                    title = {
                        Column {
                            val userName = uiState.user?.nombre
                            Text(
                                text = if (userName != null) "Hola, $userName" else "MedFamily",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = DateTimeUtils.getTodayString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            SoundManager.playClick(context)
                            showLogoutDialog = true
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = "Cerrar sesión",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->

            when {
                !uiState.isConnected -> {
                    Log.d("HomeRender", "branch=no_connection")
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Sin conexion",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Verifica tu conexion e intenta de nuevo",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = {
                                    SoundManager.playClick(context)
                                    viewModel.loadData(patientId)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Reintentar")
                            }
                        }
                    }
                }

                uiState.isLoading -> {
                    Log.d("HomeRender", "branch=loading isLoading=${uiState.isLoading} meds=${uiState.medications.size} logs=${uiState.logs.size}")
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                uiState.logs.isEmpty() && treatmentState.treatments.isEmpty() -> {
                    Log.d("HomeRender", "branch=empty logs=${uiState.logs.size} treatments=${treatmentState.treatments.size}")
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Sin medicamentos hoy",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Los medicamentos apareceran aqui",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                else -> {
                    Log.d("HomeRender", "branch=content meds=${uiState.medications.size} logs=${uiState.logs.size} treatments=${treatmentState.treatments.size}")
                    val hasTreatments = treatmentState.treatments.isNotEmpty()
                    val hasPersonal = uiState.personalLogs.isNotEmpty()
                    val hasFamily = uiState.familyLogs.isNotEmpty()
                    val hasMedications = hasPersonal || hasFamily
                    val showSections = hasPersonal && hasFamily

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (hasTreatments) {
                            item {
                                Text(
                                    text = "Tus tratamientos",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            items(treatmentState.treatments, key = { it.treatmentId }) { treatment ->
                                val isFamily = treatment.familyId.isNotBlank()
                                Card(
                                    onClick = { onTreatmentClick(treatment.treatmentId) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    elevation = CardDefaults.cardElevation(1.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Favorite,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(treatment.nombre, style = MaterialTheme.typography.titleMedium)
                                            Text(treatment.patientName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                val statusColor = when (treatment.estado) {
                                                    "Activo" -> MaterialTheme.colorScheme.primary
                                                    "Finalizado" -> MaterialTheme.colorScheme.outline
                                                    else -> MaterialTheme.colorScheme.error
                                                }
                                                Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.15f)) {
                                                    Text(treatment.estado, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall, color = statusColor)
                                                }
                                                Spacer(Modifier.width(8.dp))
                                                Surface(shape = RoundedCornerShape(6.dp),
                                                    color = if (isFamily) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                                                    else MaterialTheme.colorScheme.surfaceVariant) {
                                                    Text(if (isFamily) "Familiar" else "Personal",
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (isFamily) MaterialTheme.colorScheme.tertiary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (hasMedications) {
                                item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                            }
                        }

                        if (hasMedications) {
                            if (showSections) {
                                if (hasPersonal) {
                                    item {
                                        Text(
                                            text = "Tus medicamentos",
                                            style = MaterialTheme.typography.titleLarge,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                        Text(
                                            text = DateTimeUtils.getTodayString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    items(uiState.personalLogs, key = { it.logId }) { log ->
                                        MedicationCardLog(log, uiState, viewModel, patientId)
                                    }
                                    item { Spacer(modifier = Modifier.height(8.dp)) }
                                }
                                if (hasFamily) {
                                    item {
                                        Text(
                                            text = "Medicamentos familiares",
                                            style = MaterialTheme.typography.titleLarge,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    items(uiState.familyLogs, key = { it.logId }) { log ->
                                        MedicationCardLog(log, uiState, viewModel, patientId)
                                    }
                                }
                            } else {
                                item {
                                    Text(
                                        text = "Medicamentos de hoy",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                    Text(
                                        text = DateTimeUtils.getTodayString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                items(uiState.logs, key = { it.logId }) { log ->
                                    MedicationCardLog(log, uiState, viewModel, patientId)
                                }
                            }
                        }
                    }
                }
            }

            uiState.error?.let {
                Snackbar(
                    modifier = Modifier.padding(16.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(it) }
            }
        }
    }
}

@Composable
fun MedicationCard(
    log: MedicationLog,
    medicationName: String,
    medicationDose: String,
    medicationTipo: String,
    stockDisponible: Boolean,
    stockCantidad: Double,
    markedByName: String?,
    onMarkTaken: () -> Unit,
    onMarkRazon: (String) -> Unit,
    onUndo: () -> Unit
) {
    val isTaken = log.estado == "tomado"
    val isForgotten = log.estado == "olvidado"
    val canRevert = DateTimeUtils.isWithin24Hours(log.fecha, log.horaReal, log.horaProgramada)
    val stockAgotado = stockCantidad <= 0.0 && medicationTipo == "pastilla"
    val stockBajo = !stockAgotado && stockCantidad <= 5.0 && medicationTipo == "pastilla"
    var showRazonDialog by remember { mutableStateOf(false) }

    val containerColor = when {
        isTaken -> MaterialTheme.colorScheme.primaryContainer
        isForgotten -> MaterialTheme.colorScheme.errorContainer
        stockAgotado -> MaterialTheme.colorScheme.errorContainer
        !stockDisponible -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }

    if (showRazonDialog) {
        RazonDialog(
            medicationName = medicationName,
            onConfirm = { razon ->
                onMarkRazon(razon)
                showRazonDialog = false
            },
            onDismiss = { showRazonDialog = false }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isTaken || isForgotten) 0.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isTaken -> MaterialTheme.colorScheme.primary
                                isForgotten -> MaterialTheme.colorScheme.error
                                !stockDisponible -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val tipoIcon = when (medicationTipo) {
                        "pastilla" -> "💊"
                        "gotas" -> "💧"
                        "crema" -> "🧴"
                        "inyeccion" -> "💉"
                        else -> medicationTipo.take(1).uppercase()
                    }
                    Text(
                        text = when {
                            isTaken -> "✓"
                            isForgotten -> "✗"
                            !stockDisponible -> "!"
                            else -> tipoIcon
                        },
                        fontSize = 18.sp,
                        color = when {
                            isTaken -> MaterialTheme.colorScheme.onPrimary
                            isForgotten -> MaterialTheme.colorScheme.onError
                            !stockDisponible -> MaterialTheme.colorScheme.onError
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = medicationName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (medicationDose.isNotEmpty()) {
                        Text(
                            text = medicationDose,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (medicationTipo.isNotEmpty()) {
                        Text(
                            text = medicationTipo.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = DateTimeUtils.formatTimeForDisplay(log.horaProgramada),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))

            if (isTaken && log.horaReal != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Tomado ${DateTimeUtils.formatTimeForDisplay(log.horaReal)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (log.fueraDeHorario) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Fuera de horario",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    markedByName?.let {
                        Text(
                            text = "por $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (canRevert) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = onUndo, contentPadding = PaddingValues(0.dp)) {
                        Text("Revertir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else if (isForgotten) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "No tomado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    markedByName?.let {
                        Text(
                            text = "por $it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (log.razon != null) {
                    Text(
                        text = "Razón: ${log.razon}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canRevert) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = onUndo, contentPadding = PaddingValues(0.dp)) {
                        Text("Revertir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else if (stockAgotado || !stockDisponible) {
                Text(
                    text = "Medicamento agotado",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (stockBajo) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Stock bajo (${stockCantidad.toInt()} ${medicationTipo})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (!isTaken && !isForgotten) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onMarkTaken,
                        enabled = stockDisponible && !stockAgotado,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Tomado", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { showRazonDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("No tomado", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MedicationCardLog(
    log: MedicationLog,
    uiState: HomeUiState,
    viewModel: HomeViewModel,
    patientId: String
) {
    val context = LocalContext.current
    val stockDisponible = uiState.medicationStock[log.medicationId] != false
    val stockCantidad = uiState.medicationCantidades[log.medicationId] ?: 0.0
    val tipo = uiState.medicationTipos[log.medicationId] ?: ""
    MedicationCard(
        log = log,
        medicationName = uiState.medicationNames[log.medicationId] ?: log.medicationId,
        medicationDose = uiState.medicationDoses[log.medicationId] ?: "",
        medicationTipo = tipo,
        stockDisponible = stockDisponible,
        stockCantidad = stockCantidad,
        markedByName = uiState.userNames[log.userId],
        onMarkTaken = { SoundManager.playTaken(context); viewModel.markAsTaken(log) },
        onMarkRazon = { razon -> SoundManager.playNotTaken(context); viewModel.markRazon(log, razon) },
        onUndo = { SoundManager.playUndo(context); viewModel.undoMark(log, patientId) }
    )
}

@Composable
fun RazonDialog(
    medicationName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val razones = listOf("Agotado", "Se olvidó", "Efecto secundario", "Otro")
    var selectedRazon by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                "¿Por qué no se tomó?",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                Text(
                    text = medicationName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                razones.forEach { razon ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selectedRazon == razon)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else
                                    Color.Transparent
                            )
                            .padding(4.dp)
                    ) {
                        RadioButton(
                            selected = selectedRazon == razon,
                            onClick = { selectedRazon = razon }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = razon,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedRazon.isNotEmpty()) onConfirm(selectedRazon)
                },
                enabled = selectedRazon.isNotEmpty(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Confirmar")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                SoundManager.playClick(context)
                onDismiss()
            }) {
                Text("Cancelar")
            }
        }
    )
}
