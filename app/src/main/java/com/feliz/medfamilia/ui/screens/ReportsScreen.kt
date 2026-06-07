package com.feliz.medfamilia.ui.screens

import android.app.NotificationManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import kotlinx.coroutines.launch

data class ReportMetrics(
    val cumplimientoGeneral: Int = 0,
    val totalDosis: Int = 0,
    val dosisTomadas: Int = 0,
    val dosisOmitidas: Int = 0,
    val medicamentoMasOlvidado: String = "",
    val diaMasIncumplimiento: String = "",
    val horarioMasAfectado: String = "",
    val dosisFueraDeHorario: Int = 0,
    val tendencia: String = "estable",
    val recomendacion: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = SettingsManager.isDarkMode()
    val repository = remember { FirebaseRepository() }
    val scope = rememberCoroutineScope()

    var reporteSemanal by remember { mutableStateOf(SettingsManager.isReportWeeklyEnabled()) }
    var reporteMensual by remember { mutableStateOf(SettingsManager.isReportMonthlyEnabled()) }
    var ultimoReporte by remember { mutableStateOf<ReportMetrics?>(null) }
    var generando by remember { mutableStateOf(false) }
    var treatments by remember { mutableStateOf<List<Treatment>>(emptyList()) }
    var selectedTreatmentId by remember { mutableStateOf("") }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var patientName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val uid = repository.getCurrentUserId()
        if (uid != null) {
            patientName = repository.getUserName(uid)
            val user = repository.getUser(uid)
            val familyId = user?.familyId ?: ""
            val personal = repository.getPersonalTreatments(uid)
            val family = if (familyId.isNotBlank()) repository.getTreatments(familyId) else emptyList()
            treatments = (personal + family)
                .filter { it.estado == "Activo" }
                .distinctBy { it.treatmentId }
        }
    }

    fun generarReportePara(treatment: Treatment, tipoReporte: String = "manual") {
        val isAutomatic = tipoReporte != "manual"
        scope.launch {
            try {
                val days = when (tipoReporte) {
                    "semanal" -> 7
                    "mensual" -> 30
                    else -> 7
                }
                val logs = mutableListOf<MedicationLog>()
                for (i in 0 until days) {
                    logs.addAll(repository.getTreatmentLogsForDate(treatment.treatmentId, DateTimeUtils.getDateDaysAgo(i)))
                }

                val metrics = calcularMetricas(logs)
                if (!isAutomatic) ultimoReporte = metrics

                val tipoLabel = when (tipoReporte) {
                    "semanal" -> "Reporte semanal"
                    "mensual" -> "Reporte mensual"
                    else -> "Reporte"
                }
                val titulo = "$tipoLabel - ${treatment.nombre} - ${treatment.patientName.ifBlank { patientName }}"
                val msg = buildString {
                    appendLine("Cumplimiento general: ${metrics.cumplimientoGeneral}%")
                    appendLine("Dosis tomadas: ${metrics.dosisTomadas}/${metrics.totalDosis}")
                    appendLine("Dosis omitidas: ${metrics.dosisOmitidas}")
                    if (metrics.medicamentoMasOlvidado.isNotBlank()) appendLine("Mas olvidado: ${metrics.medicamentoMasOlvidado}")
                    if (metrics.diaMasIncumplimiento.isNotBlank()) appendLine("Peor dia: ${metrics.diaMasIncumplimiento}")
                    if (metrics.horarioMasAfectado.isNotBlank()) appendLine("Horario critico: ${metrics.horarioMasAfectado}")
                    appendLine("Fuera de horario: ${metrics.dosisFueraDeHorario}")
                    appendLine("Recomendacion: ${metrics.recomendacion}")
                }

                val manager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as NotificationManager
                val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(titulo)
                    .setContentText("Cumplimiento: ${metrics.cumplimientoGeneral}% - ${metrics.recomendacion}")
                    .setStyle(NotificationCompat.BigTextStyle().bigText(msg.toString()))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
                manager.notify("reporte_${treatment.treatmentId}_${System.currentTimeMillis()}".hashCode(), notification)

                // Save to Firestore notifications so it appears in app notification screen
                val reportMsg = "Reporte: ${treatment.nombre} - Cumplimiento ${metrics.cumplimientoGeneral}% - ${metrics.recomendacion}"
                val currentUid = repository.getCurrentUserId() ?: ""
                if (treatment.familyId.isNotBlank()) {
                    val members = repository.getFamilyMembers(treatment.familyId)
                    members.filter { it.uid != currentUid }.forEach { member ->
                        repository.saveNotification(
                            AppNotification(
                                id = java.util.UUID.randomUUID().toString(),
                                userId = member.uid,
                                familyId = treatment.familyId,
                                mensaje = reportMsg,
                                fecha = DateTimeUtils.getTodayString(),
                                hora = DateTimeUtils.getCurrentTimeString(),
                                leido = false
                            )
                        )
                    }
                } else if (currentUid.isNotBlank()) {
                    repository.saveNotification(
                        AppNotification(
                            id = java.util.UUID.randomUUID().toString(),
                            userId = currentUid,
                            familyId = "",
                            mensaje = reportMsg,
                            fecha = DateTimeUtils.getTodayString(),
                            hora = DateTimeUtils.getCurrentTimeString(),
                            leido = false
                        )
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("ReportsScreen", "generarReportePara failed", e)
            }
            if (!isAutomatic) generando = false
        }
    }

    fun generarReporte() {
        if (selectedTreatmentId.isBlank()) return
        generando = true
        val treatment = treatments.firstOrNull { it.treatmentId == selectedTreatmentId } ?: run {
            generando = false
            return
        }
        generarReportePara(treatment, tipoReporte = "manual")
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
                    title = { Text("Reportes", fontWeight = FontWeight.Bold) },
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
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Seleccionar tratamiento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }

                        ExposedDropdownMenuBox(
                            expanded = dropdownExpanded,
                            onExpandedChange = { dropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = treatments.firstOrNull { it.treatmentId == selectedTreatmentId }?.nombre ?: "Seleccionar...",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                treatments.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text("${t.nombre} - ${t.patientName.ifBlank { patientName }}") },
                                        onClick = {
                                            selectedTreatmentId = t.treatmentId
                                            dropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Button(
                            onClick = {
                                SoundManager.playClick(context)
                                generarReporte()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !generando && selectedTreatmentId.isNotBlank()
                        ) {
                            if (generando) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Generar reporte ahora")
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Programar reportes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Reporte semanal", fontWeight = FontWeight.Medium)
                                Text("Cada lunes por la manana",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                                Switch(
                                    checked = reporteSemanal,
                                    onCheckedChange = {
                                        reporteSemanal = it
                                        SettingsManager.setReportWeeklyEnabled(it)
                                    }
                                )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Reporte mensual", fontWeight = FontWeight.Medium)
                                Text("El primer dia de cada mes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                                Switch(
                                    checked = reporteMensual,
                                    onCheckedChange = {
                                        reporteMensual = it
                                        SettingsManager.setReportMonthlyEnabled(it)
                                    }
                                )
                        }
                    }
                }

                ultimoReporte?.let { metrics ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Ultimo reporte", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(12.dp))
                            ReportRow("Cumplimiento general", "${metrics.cumplimientoGeneral}%")
                            ReportRow("Dosis tomadas", "${metrics.dosisTomadas}/${metrics.totalDosis}")
                            ReportRow("Dosis omitidas", "${metrics.dosisOmitidas}")
                            if (metrics.medicamentoMasOlvidado.isNotBlank()) ReportRow("Mas olvidado", metrics.medicamentoMasOlvidado)
                            if (metrics.diaMasIncumplimiento.isNotBlank()) ReportRow("Peor dia", metrics.diaMasIncumplimiento)
                            if (metrics.horarioMasAfectado.isNotBlank()) ReportRow("Horario critico", metrics.horarioMasAfectado)
                            ReportRow("Fuera de horario", "${metrics.dosisFueraDeHorario}")
                            Spacer(Modifier.height(8.dp))
                            Text(metrics.recomendacion, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private suspend fun calcularMetricas(logs: List<MedicationLog>): ReportMetrics {
    val tomadas = logs.filter { it.estado == "tomado" }
    val olvidadas = logs.filter { it.estado == "olvidado" }
    val total = logs.size
    val tomadasCount = tomadas.size
    val omitidasCount = olvidadas.size

    val cumplimiento = if (total > 0) ((tomadasCount.toDouble() / total) * 100).toInt() else 0

    val fueraDeHorario = tomadas.count { it.fueraDeHorario }

    val olvidosPorMed = olvidadas.groupBy { it.medicationId }
        .mapValues { it.value.size }
        .entries.maxByOrNull { it.value }
    val medMasOlvidado = olvidosPorMed?.let { (medId, _) ->
        logs.firstOrNull { it.medicationId == medId }?.medicationId ?: ""
    } ?: ""

    val diaSemana = listOf("Domingo", "Lunes", "Martes", "Miercoles", "Jueves", "Viernes", "Sabado")
    val olvidosPorDia = olvidadas.groupBy {
        try { it.horaProgramada.split(":").firstOrNull() ?: "00" } catch (_: Exception) { "00" }
    }.mapValues { it.value.size }
    val diaMasOlvidos = olvidosPorDia.maxByOrNull { it.value }?.key ?: ""

    val horariosOlvidos = olvidadas.groupBy {
        try {
            val h = it.horaProgramada.split(":").firstOrNull()?.toIntOrNull() ?: 0
            "${h.toString().padStart(2, '0')}:00"
        } catch (_: Exception) { "00:00" }
    }.mapValues { it.value.size }
    val horarioCritico = horariosOlvidos.maxByOrNull { it.value }?.key ?: ""

    val tendencia = when {
        cumplimiento >= 80 -> "buena"
        cumplimiento >= 50 -> "regular"
        else -> "baja"
    }

    val recomendacion = when (tendencia) {
        "buena" -> "Sigue asi, buen cumplimiento!"
        "regular" -> "Intenta establecer alarmas para no olvidar las dosis."
        else -> "Considera revisar tus horarios y usar recordatorios adicionales."
    }

    return ReportMetrics(
        cumplimientoGeneral = cumplimiento,
        totalDosis = total,
        dosisTomadas = tomadasCount,
        dosisOmitidas = omitidasCount,
        medicamentoMasOlvidado = medMasOlvidado,
        diaMasIncumplimiento = diaMasOlvidos,
        horarioMasAfectado = horarioCritico,
        dosisFueraDeHorario = fueraDeHorario,
        tendencia = tendencia,
        recomendacion = recomendacion
    )
}
