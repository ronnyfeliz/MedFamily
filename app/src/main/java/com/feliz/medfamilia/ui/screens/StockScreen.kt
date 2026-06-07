package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Menu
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.viewmodel.HomeViewModel
import com.feliz.medfamilia.ui.viewmodel.HomeViewModelFactory
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModel
import com.feliz.medfamilia.ui.viewmodel.TreatmentViewModelFactory
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch

private data class DeleteTreatmentInfo(
    val treatmentId: String,
    val medicationId: String,
    val medicationName: String,
    val treatmentName: String,
    val familyId: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit,
    onAddMedication: (treatmentId: String) -> Unit,
    onEditMedication: (medicationId: String) -> Unit,
    onEditTreatmentMedication: (treatmentId: String, medicationId: String) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(LocalContext.current)),
    treatmentViewModel: TreatmentViewModel = viewModel(factory = TreatmentViewModelFactory(LocalContext.current))
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val scope = rememberCoroutineScope()
    val repository = remember { FirebaseRepository() }

    var deleteConfirmMedicationId by remember { mutableStateOf<String?>(null) }
    var deleteConfirmTreatmentInfo by remember { mutableStateOf<DeleteTreatmentInfo?>(null) }
    var treatmentMeds by remember { mutableStateOf<Map<String, List<TreatmentMedication>>>(emptyMap()) }
    var treatments by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var showAddTreatmentDialog by remember { mutableStateOf(false) }

    fun loadStockData() {
        scope.launch {
            try {
                val userId = repository.getCurrentUserId() ?: ""
                val familyId = repository.getUserFamilyId()
                val personal = repository.getPersonalTreatments(userId)
                val family = if (familyId.isNotBlank()) repository.getTreatments(familyId) else emptyList()
                treatments = (personal + family).distinctBy { it.treatmentId }
                val medMap = mutableMapOf<String, List<TreatmentMedication>>()
                treatments.forEach { t ->
                    medMap[t.treatmentId] = repository.getTreatmentMedications(t.treatmentId)
                }
                treatmentMeds = medMap
            } catch (e: Exception) {
                android.util.Log.e("StockScreen", "loadStockData failed", e)
            }
        }
    }

    LaunchedEffect(Unit) {
        Log.d("StockScreen", "LaunchedEffect: loading stock data")
        loadStockData()
    }

    if (showAddTreatmentDialog) {
        AlertDialog(
            onDismissRequest = { showAddTreatmentDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Seleccionar tratamiento", fontWeight = FontWeight.SemiBold) },
            text = {
                if (treatments.isEmpty()) {
                    Text("No hay tratamientos activos. Crea un tratamiento primero.")
                } else {
                    Column {
                        treatments.forEach { t ->
                            TextButton(
                                onClick = {
                                    showAddTreatmentDialog = false
                                    onAddMedication(t.treatmentId)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${t.nombre} - ${t.patientName.ifBlank { "Paciente" }}")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddTreatmentDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (deleteConfirmMedicationId != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmMedicationId = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar medicamento", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Estás seguro de eliminar este medicamento? Los registros asociados también se eliminarán.") },
            confirmButton = {
                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        viewModel.deleteMedication(deleteConfirmMedicationId!!, patientId)
                        deleteConfirmMedicationId = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    SoundManager.playClick(context)
                    deleteConfirmMedicationId = null
                }) { Text("Cancelar") }
            }
        )
    }

    if (deleteConfirmTreatmentInfo != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmTreatmentInfo = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Eliminar medicamento", fontWeight = FontWeight.SemiBold) },
            text = { Text("¿Estás seguro de eliminar este medicamento? Los registros asociados también se eliminarán.") },
            confirmButton = {
                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        val info = deleteConfirmTreatmentInfo
                        scope.launch {
                            if (info != null) {
                                repository.deleteTreatmentMedication(info.medicationId, info.familyId.ifBlank { null })
                                if (info.familyId.isNotBlank()) {
                                    val userName = repository.getUserName(repository.getCurrentUserId() ?: "")
                                    val hora = DateTimeUtils.getCurrentTimeString()
                                    val mensaje = "$userName eliminó el medicamento ${info.medicationName} del tratamiento ${info.treatmentName}"
                                    val members = repository.getFamilyMembers(info.familyId)
                                    members.filter { it.uid != repository.getCurrentUserId() }.forEach { member ->
                                        repository.saveNotification(
                                            com.feliz.medfamilia.data.model.AppNotification(
                                                id = java.util.UUID.randomUUID().toString(),
                                                userId = member.uid,
                                                familyId = info.familyId,
                                                mensaje = mensaje,
                                                fecha = DateTimeUtils.getTodayString(),
                                                hora = hora,
                                                leido = false
                                            )
                                        )
                                    }
                                }
                            }
                            deleteConfirmTreatmentInfo = null
                            loadStockData()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    SoundManager.playClick(context)
                    deleteConfirmTreatmentInfo = null
                }) { Text("Cancelar") }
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
                    title = { Text("Stock", fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        SoundManager.playClick(context)
                        if (treatments.size == 1) {
                            onAddMedication(treatments.first().treatmentId)
                        } else {
                            showAddTreatmentDialog = true
                        }
                    },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Agregar medicamento")
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->

            when {
                uiState.isLoading -> {
                    Log.d("StockRender", "branch=loading isLoading=${uiState.isLoading} meds=${uiState.medications.size} treatments=${treatments.size}")
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                uiState.medications.isEmpty() && treatmentMeds.isEmpty() -> {
                    Log.d("StockRender", "branch=empty meds=${uiState.medications.size} treatments=${treatments.size} treatmentMeds=${treatmentMeds.size}")
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Sin medicamentos",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Agrega medicamentos desde el boton +",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                else -> {
                    Log.d("StockRender", "branch=content meds=${uiState.medications.size} treatments=${treatments.size} treatmentMeds=${treatmentMeds.size}")
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = "Estado del inventario",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        if (uiState.medications.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Medicamentos",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                )
                            }
                            items(uiState.medications, key = { it.medicationId }) { medication ->
                                val disponible = uiState.medicationStock[medication.medicationId] != false
                                val tipo = uiState.medicationTipos[medication.medicationId] ?: ""
                                val cantidad = uiState.medicationCantidades[medication.medicationId] ?: 0.0
                                var editCantidad by remember { mutableStateOf(false) }
                                var editValue by remember(medication.medicationId) { mutableStateOf(cantidad.toString()) }

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(
                                                if (disponible) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.error
                                            ), contentAlignment = Alignment.Center) {
                                                Text(text = if (disponible) "✓" else "✗", fontSize = 16.sp,
                                                    color = if (disponible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onError)
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(medication.nombre, style = MaterialTheme.typography.titleMedium)
                                                if (tipo.isNotEmpty()) Text(tipo.replaceFirstChar { it.uppercase() },
                                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(text = if (disponible) "En stock" else "Agotado",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (disponible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                                            }
                                            IconButton(onClick = { SoundManager.playClick(context); onEditMedication(medication.medicationId) }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { SoundManager.playClick(context); deleteConfirmMedicationId = medication.medicationId }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                            }
                                            Button(onClick = {
                                                if (disponible) { SoundManager.playStockAgotado(context); viewModel.toggleStock(medication.medicationId, false) }
                                                else { SoundManager.playStockRepuesto(context); viewModel.toggleStock(medication.medicationId, true) }
                                            }, shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = if (disponible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                                                Text(text = if (disponible) "Agotado" else "Repuesto", fontSize = 12.sp)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                            Text("Stock:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            if (editCantidad) {
                                                OutlinedTextField(value = editValue, onValueChange = { editValue = it },
                                                    modifier = Modifier.width(100.dp).height(48.dp), shape = RoundedCornerShape(8.dp),
                                                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    textStyle = MaterialTheme.typography.bodySmall)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                IconButton(onClick = { val nueva = editValue.toDoubleOrNull() ?: cantidad; viewModel.updateStockCantidad(medication.medicationId, nueva); editCantidad = false },
                                                    modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Default.Check, contentDescription = "Guardar", modifier = Modifier.size(18.dp))
                                                }
                                            } else {
                                                Text("$cantidad ${tipo}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                IconButton(onClick = { editValue = cantidad.toString(); editCantidad = true }, modifier = Modifier.size(24.dp)) {
                                                    Icon(Icons.Default.Add, contentDescription = "Editar stock", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        treatments.forEach { treatment ->
                            val meds = treatmentMeds[treatment.treatmentId].orEmpty()
                            if (meds.isNotEmpty()) {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                                        Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Text(text = treatment.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                items(meds, key = { it.medicationId }) { med ->
                                    val disponible = med.stockActual > 0
                                    val cantidad = med.stockActual
                                    val tipo = med.tipo
                                    var editCantidad by remember { mutableStateOf(false) }
                                    var editValue by remember(med.medicationId) { mutableStateOf(cantidad.toString()) }

                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(
                                                    if (disponible) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.error
                                                ), contentAlignment = Alignment.Center) {
                                                    Text(text = if (disponible) "✓" else "✗", fontSize = 16.sp,
                                                        color = if (disponible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onError)
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(med.nombre, style = MaterialTheme.typography.titleMedium)
                                                    if (tipo.isNotEmpty()) Text(tipo.replaceFirstChar { it.uppercase() },
                                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(text = if (disponible) "En stock" else "Agotado",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (disponible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                                                }
                                                IconButton(onClick = { SoundManager.playClick(context); onEditTreatmentMedication(treatment.treatmentId, med.medicationId) }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
                                                }
                                                IconButton(onClick = {
                                                    SoundManager.playClick(context)
                                                    deleteConfirmTreatmentInfo = DeleteTreatmentInfo(
                                                        treatmentId = treatment.treatmentId,
                                                        medicationId = med.medicationId,
                                                        medicationName = med.nombre,
                                                        treatmentName = treatment.nombre,
                                                        familyId = treatment.familyId
                                                    )
                                                }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                                }
                                                Button(onClick = {
                                                    if (disponible) {
                                                        SoundManager.playStockAgotado(context)
                                                        scope.launch {
                                                            repository.updateTreatmentMedicationStock(med.medicationId, 0.0)
                                                            val currentUserId = repository.getCurrentUserId() ?: ""
                                                            val hora = DateTimeUtils.getCurrentTimeString()
                                                            if (treatment.familyId.isNotBlank()) {
                                                                val userName = repository.getUserName(currentUserId)
                                                                val mensaje = "$med.nombre fue marcado como agotado por $userName a las $hora"
                                                                val members = repository.getFamilyMembers(treatment.familyId)
                                                                members.filter { it.uid != currentUserId }.forEach { member ->
                                                                    repository.saveNotification(
                                                                        com.feliz.medfamilia.data.model.AppNotification(
                                                                            id = java.util.UUID.randomUUID().toString(),
                                                                            userId = member.uid,
                                                                            familyId = treatment.familyId,
                                                                            mensaje = mensaje,
                                                                            fecha = DateTimeUtils.getTodayString(),
                                                                            hora = hora,
                                                                            leido = false
                                                                        )
                                                                    )
                                                                }
                                                            } else {
                                                                val mensaje = "${med.nombre} marcado como agotado"
                                                                repository.saveNotification(
                                                                    com.feliz.medfamilia.data.model.AppNotification(
                                                                        id = java.util.UUID.randomUUID().toString(),
                                                                        userId = currentUserId,
                                                                        familyId = "",
                                                                        mensaje = mensaje,
                                                                        fecha = DateTimeUtils.getTodayString(),
                                                                        hora = hora,
                                                                        leido = false
                                                                    )
                                                                )
                                                            }
                                                            NotificationHelper.showStockNotification(context, "${med.nombre} marcado como agotado")
                                                            loadStockData()
                                                        }
                                                    } else {
                                                        SoundManager.playStockRepuesto(context)
                                                        scope.launch {
                                                            repository.updateTreatmentMedicationStock(med.medicationId, med.stockInicial)
                                                            val currentUserId = repository.getCurrentUserId() ?: ""
                                                            val hora = DateTimeUtils.getCurrentTimeString()
                                                            if (treatment.familyId.isNotBlank()) {
                                                                val userName = repository.getUserName(currentUserId)
                                                                val mensaje = "$userName marcó como repuesto ${med.nombre} a las $hora"
                                                                val members = repository.getFamilyMembers(treatment.familyId)
                                                                members.filter { it.uid != currentUserId }.forEach { member ->
                                                                    repository.saveNotification(
                                                                        com.feliz.medfamilia.data.model.AppNotification(
                                                                            id = java.util.UUID.randomUUID().toString(),
                                                                            userId = member.uid,
                                                                            familyId = treatment.familyId,
                                                                            mensaje = mensaje,
                                                                            fecha = DateTimeUtils.getTodayString(),
                                                                            hora = hora,
                                                                            leido = false
                                                                        )
                                                                    )
                                                                }
                                                            } else {
                                                                val mensaje = "${med.nombre} marcado como repuesto"
                                                                repository.saveNotification(
                                                                    com.feliz.medfamilia.data.model.AppNotification(
                                                                        id = java.util.UUID.randomUUID().toString(),
                                                                        userId = currentUserId,
                                                                        familyId = "",
                                                                        mensaje = mensaje,
                                                                        fecha = DateTimeUtils.getTodayString(),
                                                                        hora = hora,
                                                                        leido = false
                                                                    )
                                                                )
                                                            }
                                                            NotificationHelper.showStockNotification(context, "${med.nombre} marcado como repuesto")
                                                            loadStockData()
                                                        }
                                                    }
                                                }, shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = if (disponible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                                                    Text(text = if (disponible) "Agotado" else "Repuesto", fontSize = 12.sp)
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                                Text("Stock:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                if (editCantidad) {
                                                    OutlinedTextField(value = editValue, onValueChange = { editValue = it },
                                                        modifier = Modifier.width(100.dp).height(48.dp), shape = RoundedCornerShape(8.dp),
                                                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                        textStyle = MaterialTheme.typography.bodySmall)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    IconButton(onClick = {
                                                        val nueva = editValue.toDoubleOrNull() ?: cantidad
                                                        scope.launch {
                                                            repository.updateTreatmentMedicationStock(med.medicationId, nueva)
                                                            loadStockData()
                                                        }
                                                        editCantidad = false
                                                    }, modifier = Modifier.size(32.dp)) {
                                                        Icon(Icons.Default.Check, contentDescription = "Guardar", modifier = Modifier.size(18.dp))
                                                    }
                                                } else {
                                                    Text("$cantidad ${tipo}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    IconButton(onClick = { editValue = cantidad.toString(); editCantidad = true }, modifier = Modifier.size(24.dp)) {
                                                        Icon(Icons.Default.Add, contentDescription = "Editar stock", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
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
    }
}
