package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TreatmentListScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onTreatmentClick: (String) -> Unit,
    onAddTreatment: () -> Unit,
    viewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    var showDeleteDialog by remember { mutableStateOf<Treatment?>(null) }

    LaunchedEffect(Unit) {
        Log.d("TreatmentList", "LaunchedEffect: loadTreatments")
        viewModel.loadTreatments()
    }

    if (showDeleteDialog != null) {
        val t = showDeleteDialog!!
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar tratamiento", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Eliminar ${t.nombre}? Se eliminaran todos sus medicamentos e historial.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTreatment(t.treatmentId)
                        showDeleteDialog = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = null }) { Text("Cancelar") }
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); onOpenDrawer() }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    title = { Text("Tratamientos", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { SoundManager.playClick(context); onAddTreatment() },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Agregar tratamiento")
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            when {
                uiState.isLoading -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.treatments.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Sin tratamientos", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Crea un tratamiento para comenzar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.treatments, key = { it.treatmentId }) { treatment ->
                            TreatmentCard(
                                treatment = treatment,
                                onClick = {
                                    SoundManager.playClick(context)
                                    onTreatmentClick(treatment.treatmentId)
                                },
                                onDelete = { showDeleteDialog = treatment }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TreatmentCard(
    treatment: Treatment,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (treatment.estado) {
        "Activo" -> MaterialTheme.colorScheme.primary
        "Finalizado" -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.error
    }
    val isFamily = treatment.familyId.isNotBlank()

    Card(
        onClick = onClick,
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            treatment.estado,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isFamily) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            if (isFamily) "Familiar" else "Personal",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isFamily) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
