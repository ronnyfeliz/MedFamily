package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import kotlinx.coroutines.launch
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTreatmentScreen(
    existingTreatment: Treatment? = null,
    onBack: () -> Unit,
    onSave: (Treatment) -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val isEditing = existingTreatment != null

    var nombre by remember { mutableStateOf(existingTreatment?.nombre ?: "") }
    var patientName by remember { mutableStateOf(existingTreatment?.patientName ?: "") }
    var fechaInicio by remember { mutableStateOf(existingTreatment?.fechaInicio ?: "") }
    var fechaFin by remember { mutableStateOf(existingTreatment?.fechaFin ?: "") }
    var estado by remember { mutableStateOf(existingTreatment?.estado ?: "Activo") }
    var notas by remember { mutableStateOf(existingTreatment?.notas ?: "") }
    var estadoExpanded by remember { mutableStateOf(false) }
    var hasFamily by remember { mutableStateOf(false) }
    var shareWithFamily by remember { mutableStateOf(false) }
    val repository = remember { FirebaseRepository() }

    LaunchedEffect(Unit) {
        val fid = repository.getUserFamilyId()
        hasFamily = fid.isNotBlank()
        if (existingTreatment?.familyId?.isNotBlank() == true) shareWithFamily = true
    }

    val scope = rememberCoroutineScope()

    val estados = listOf("Activo", "Finalizado", "Suspendido")

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (isEditing) "Editar tratamiento" else "Nuevo tratamiento",
                            fontWeight = FontWeight.SemiBold
                        )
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
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre del tratamiento") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = patientName,
                    onValueChange = { patientName = it },
                    label = { Text("Nombre del paciente") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = fechaInicio,
                    onValueChange = { fechaInicio = it },
                    label = { Text("Fecha de inicio (yyyy-MM-dd)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("2026-01-01") }
                )

                OutlinedTextField(
                    value = fechaFin,
                    onValueChange = { fechaFin = it },
                    label = { Text("Fecha de finalización (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("2026-12-31") }
                )

                ExposedDropdownMenuBox(
                    expanded = estadoExpanded,
                    onExpandedChange = { estadoExpanded = it }
                ) {
                    OutlinedTextField(
                        value = estado,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Estado") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = estadoExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = estadoExpanded, onDismissRequest = { estadoExpanded = false }) {
                        estados.forEach { e ->
                            DropdownMenuItem(
                                text = { Text(e) },
                                onClick = { estado = e; estadoExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notas,
                    onValueChange = { notas = it },
                    label = { Text("Notas u observaciones") },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    shape = RoundedCornerShape(12.dp)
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
                                    "El tratamiento sera visible para todos los miembros",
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

                Button(
                    onClick = {
                        SoundManager.playClick(context)
                        scope.launch {
                            val userFamilyId = repository.getUserFamilyId()
                            val familyId = if (shareWithFamily) userFamilyId else ""
                    val currentUserId = repository.getCurrentUserId() ?: ""
                    val treatment = Treatment(
                        treatmentId = existingTreatment?.treatmentId ?: UUID.randomUUID().toString(),
                        familyId = familyId,
                        userId = if (shareWithFamily) "" else currentUserId,
                        patientName = patientName.trim(),
                        nombre = nombre.trim(),
                        fechaInicio = fechaInicio.trim(),
                        fechaFin = fechaFin.trim(),
                        estado = estado,
                        notas = notas.trim()
                    )
                            onSave(treatment)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = nombre.isNotBlank() && patientName.isNotBlank() && fechaInicio.isNotBlank()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Guardar tratamiento")
                }
            }
        }
    }
}
