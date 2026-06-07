package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentHomeScreen(
    treatmentId: String,
    onBack: () -> Unit,
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()

    LaunchedEffect(treatmentId) {
        Log.d("TreatmentHome", "LaunchedEffect: loadTreatment $treatmentId")
        viewModel.loadTreatment(treatmentId)
    }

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
                            Text(
                                uiState.currentTreatment?.nombre ?: "Tratamiento",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                DateTimeUtils.getTodayString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            when {
                uiState.isLoading -> {
                    Log.d("TreatmentHomeRender", "branch=loading isLoading=${uiState.isLoading} logs=${uiState.logs.size} currentTreatment=${uiState.currentTreatment?.treatmentId}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.logs.isEmpty() -> {
                    Log.d("TreatmentHomeRender", "branch=empty logs=${uiState.logs.size} isLoading=${uiState.isLoading}")
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Sin medicamentos hoy", style = MaterialTheme.typography.titleMedium)
                            Text("Los medicamentos apareceran aqui",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> {
                    Log.d("TreatmentHomeRender", "branch=content logs=${uiState.logs.size} meds=${uiState.medications.size} currentTreatment=${uiState.currentTreatment?.treatmentId}")
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("Medicamentos de hoy", style = MaterialTheme.typography.titleLarge)
                            Text(DateTimeUtils.getTodayString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Cargados: ${uiState.medicationNames.values.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary)
                            Text("Logs: ${uiState.logs.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary)
                        }
                        items(uiState.logs, key = { it.logId }) { log ->
                            val stockCantidad = uiState.medicationCantidades[log.medicationId] ?: 0.0
                            val tipo = uiState.medicationTipos[log.medicationId] ?: ""
                            MedicationCard(
                                log = log,
                                medicationName = uiState.medicationNames[log.medicationId] ?: log.medicationId,
                                medicationDose = uiState.medicationDoseAmounts[log.medicationId]?.let {
                                    val s = if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
                                    "$s $tipo"
                                } ?: "",
                                medicationTipo = tipo,
                                stockDisponible = stockCantidad > 0.0,
                                stockCantidad = stockCantidad,
                                markedByName = uiState.userNames[log.userId],
                                onMarkTaken = { SoundManager.playTaken(context); viewModel.markAsTaken(log, treatmentId) },
                                onMarkRazon = { razon -> SoundManager.playNotTaken(context); viewModel.markRazon(log, razon, treatmentId) },
                                onUndo = { SoundManager.playUndo(context); viewModel.undoMark(log, treatmentId) }
                            )
                        }
                    }
                }
            }

            uiState.error?.let {
                Snackbar(Modifier.padding(16.dp), shape = RoundedCornerShape(12.dp)) { Text(it) }
            }
        }
    }
}
