package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.SettingsManager

@Composable
fun EditMedicationScreen(
    medicationId: String,
    patientId: String,
    onBack: () -> Unit
) {
    val darkTheme = SettingsManager.isDarkMode()
    val repository = remember { FirebaseRepository() }

    var medication by remember { mutableStateOf<Medication?>(null) }
    var schedules by remember { mutableStateOf<List<com.feliz.medfamilia.data.model.MedicationSchedule>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(medicationId) {
        try {
            val meds = repository.getMedications(patientId, "")
            val found = meds.find { it.medicationId == medicationId }
            if (found != null) {
                medication = found
                schedules = repository.getSchedules(medicationId)
            }
        } catch (_: Exception) {
            loadError = true
        }
        isLoading = false
    }

    when {
        isLoading -> {
            AppBackground(darkTheme = darkTheme) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        loadError || medication == null -> {
            AppBackground(darkTheme = darkTheme) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Error al cargar medicamento",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onBack,
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Volver") }
                    }
                }
            }
        }
        else -> {
            AddMedicationScreen(
                patientId = patientId,
                onBack = onBack,
                existingMedication = medication,
                existingSchedules = schedules
            )
        }
    }
}
