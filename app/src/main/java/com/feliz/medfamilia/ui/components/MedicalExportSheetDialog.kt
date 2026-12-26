package com.feliz.medfamilia.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import com.feliz.medfamilia.ui.theme.MedTheme
import com.feliz.medfamilia.util.GeneratedExportArtifact
import com.feliz.medfamilia.util.MedicalDocumentRenderer
import com.feliz.medfamilia.util.MedicalExportDataLoader
import com.feliz.medfamilia.util.MedicalExportFormat
import com.feliz.medfamilia.util.MedicalExportFormatter
import com.feliz.medfamilia.util.MedicalExportKind
import com.feliz.medfamilia.util.MedicalHistoryExportScope
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentExportOptions
import com.feliz.medfamilia.util.TreatmentExportScope
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Diálogo modal completo para configurar, previsualizar, guardar (bajo consentimiento explícito)
 * y compartir documentos médicos en PDF, PNG, XLSX, CSV, JSON y TXT.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicalExportSheetDialog(
    kind: MedicalExportKind,
    availablePatients: List<Patient>,
    availableTreatments: List<Treatment>,
    initialTreatmentId: String = "",
    initialPatientId: String = "",
    initialTreatmentScope: TreatmentExportScope = TreatmentExportScope.ALL_ACCESSIBLE,
    initialHistoryScope: MedicalHistoryExportScope = MedicalHistoryExportScope.FULL_PATIENT,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { FirebaseRepository() }
    val therapyRepo = remember { TherapyRepository() }

    var selectedFormat by remember { mutableStateOf(MedicalExportFormat.PDF) }

    // Alcance de Tratamientos
    var treatmentScope by remember { mutableStateOf(initialTreatmentScope) }
    var chosenTreatmentId by remember {
        mutableStateOf(initialTreatmentId.ifBlank { availableTreatments.firstOrNull()?.treatmentId.orEmpty() })
    }
    var selectedMultiTreatmentIds by remember {
        mutableStateOf(
            when {
                initialTreatmentId.isNotBlank() -> setOf(initialTreatmentId)
                availableTreatments.isNotEmpty() -> availableTreatments.take(2).map { it.treatmentId }.toSet()
                else -> emptySet()
            }
        )
    }
    var chosenTreatmentPatientId by remember {
        mutableStateOf(initialPatientId.ifBlank { availablePatients.firstOrNull()?.patientId.orEmpty() })
    }
    var summaryOnly by remember { mutableStateOf(false) }
    var includeAdminHistory by remember { mutableStateOf(true) }
    var includeReversions by remember { mutableStateOf(true) }
    var includeObservations by remember { mutableStateOf(true) }
    var includeProfessionalInfo by remember { mutableStateOf(true) }
    var includeFinancialInfo by remember { mutableStateOf(false) }

    // Alcance de Historial Médico
    var historyScope by remember { mutableStateOf(initialHistoryScope) }
    var chosenHistoryPatientId by remember {
        mutableStateOf(initialPatientId.ifBlank { availablePatients.firstOrNull()?.patientId.orEmpty() })
    }
    var selectedMultiPatientIds by remember {
        mutableStateOf(
            if (initialPatientId.isNotBlank()) setOf(initialPatientId)
            else availablePatients.take(2).map { it.patientId }.toSet()
        )
    }
    var chosenHistoryTreatmentId by remember {
        mutableStateOf(
            initialTreatmentId.ifBlank {
                availableTreatments.firstOrNull {
                    it.patientId == chosenHistoryPatientId || chosenHistoryPatientId.isBlank()
                }?.treatmentId.orEmpty()
            }
        )
    }
    var startDateIso by remember { mutableStateOf(LocalDate.now().minusDays(30).toString()) }
    var endDateIso by remember { mutableStateOf(LocalDate.now().toString()) }

    var trDropdownExpanded by remember { mutableStateOf(false) }
    var patDropdownExpanded by remember { mutableStateOf(false) }
    var hTrDropdownExpanded by remember { mutableStateOf(false) }

    var isGenerating by remember { mutableStateOf(false) }
    var generationProgress by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var generatedArtifact by remember { mutableStateOf<GeneratedExportArtifact?>(null) }
    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var previewPageIndex by remember { mutableIntStateOf(0) }
    var exportSinglePngPageOnly by remember { mutableStateOf(false) }

    var confirmSavePublicDialog by remember { mutableStateOf(false) }
    var confirmShareSensitiveDialog by remember { mutableStateOf(false) }

    fun clearPreviewState() {
        previewBitmaps.forEach { runCatching { it.recycle() } }
        previewBitmaps = emptyList()
        generatedArtifact = null
        previewPageIndex = 0
        exportSinglePngPageOnly = false
        errorMessage = null
    }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmaps.forEach { runCatching { it.recycle() } }
        }
    }

    // Recargar vista previa al cambiar formato tras haber generado o reiniciar estado al cambiar alcance
    fun runGeneratePreview() {
        SoundManager.playClick(context)
        errorMessage = null
        isGenerating = true
        generationProgress = 0.05f
        progressLabel = context.getString(R.string.medexp_prog_collecting)
        scope.launch {
            previewBitmaps.forEach { runCatching { it.recycle() } }
            previewBitmaps = emptyList()
            generatedArtifact = null
            previewPageIndex = 0

            val artifactRes = when (kind) {
                MedicalExportKind.TREATMENTS -> {
                    val exportOptions = TreatmentExportOptions(
                        summaryOnly = summaryOnly,
                        includeAdministrationHistory = if (summaryOnly) false else includeAdminHistory,
                        includeReversions = if (summaryOnly) false else includeReversions,
                        includeObservations = includeObservations,
                        includeProfessionalInfo = includeProfessionalInfo,
                        includeFinancialInfo = includeFinancialInfo
                    )
                    val docRes = MedicalExportDataLoader.loadTreatmentExportDocument(
                        context = context,
                        repository = repository,
                        scope = treatmentScope,
                        targetTreatmentId = chosenTreatmentId,
                        targetPatientId = chosenTreatmentPatientId,
                        selectedTreatmentIds = selectedMultiTreatmentIds,
                        options = exportOptions
                    )
                    if (docRes.isFailure) {
                        Result.failure(docRes.exceptionOrNull() ?: IllegalStateException(context.getString(R.string.medexp_err_load_tr)))
                    } else {
                        generationProgress = 0.35f
                        progressLabel = context.getString(R.string.medexp_prog_generating_fmt, selectedFormat.label)
                        MedicalDocumentRenderer.generateTreatmentsToCache(
                            context = context,
                            doc = docRes.getOrThrow(),
                            format = selectedFormat,
                            onProgress = { p -> generationProgress = 0.35f + p * 0.55f }
                        )
                    }
                }
                MedicalExportKind.MEDICAL_HISTORY -> {
                    val docRes = MedicalExportDataLoader.loadMedicalHistoryExportDocument(
                        context = context,
                        repository = repository,
                        therapyRepo = therapyRepo,
                        scope = historyScope,
                        primaryPatientId = chosenHistoryPatientId,
                        selectedPatientIds = selectedMultiPatientIds,
                        targetTreatmentId = chosenHistoryTreatmentId,
                        startDateIso = startDateIso,
                        endDateIso = endDateIso
                    )
                    if (docRes.isFailure) {
                        Result.failure(docRes.exceptionOrNull() ?: IllegalStateException(context.getString(R.string.medexp_err_load_hist)))
                    } else {
                        generationProgress = 0.35f
                        progressLabel = context.getString(R.string.medexp_prog_generating_fmt, selectedFormat.label)
                        MedicalDocumentRenderer.generateHistoryToCache(
                            context = context,
                            doc = docRes.getOrThrow(),
                            format = selectedFormat,
                            onProgress = { p -> generationProgress = 0.35f + p * 0.55f }
                        )
                    }
                }
            }

            if (artifactRes.isSuccess) {
                val artifact = artifactRes.getOrThrow()
                progressLabel = context.getString(R.string.medexp_prog_preview)
                val bitmaps = if (artifact.format == MedicalExportFormat.PDF || artifact.format == MedicalExportFormat.PNG) {
                    MedicalDocumentRenderer.loadPreviewBitmaps(artifact)
                } else emptyList()
                generatedArtifact = artifact
                previewBitmaps = bitmaps
                previewPageIndex = 0
                exportSinglePngPageOnly = false
                generationProgress = 1f
            } else {
                errorMessage = artifactRes.exceptionOrNull()?.message ?: context.getString(R.string.medexp_err_generic)
            }
            isGenerating = false
            progressLabel = ""
        }
    }

    if (confirmSavePublicDialog && generatedArtifact != null) {
        val art = generatedArtifact!!
        val singleIdx = if (art.format == MedicalExportFormat.PNG && exportSinglePngPageOnly) previewPageIndex else null
        val countLabel = if (singleIdx != null || art.files.size <= 1) {
            pluralStringResource(R.plurals.medexp_pages_count, 1, 1)
        } else {
            pluralStringResource(R.plurals.medexp_pages_count, art.files.size, art.files.size)
        }
        AlertDialog(
            onDismissRequest = { confirmSavePublicDialog = false },
            icon = { Icon(Icons.Default.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.medexp_save_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.medexp_save_body_fmt, countLabel, art.format.label))
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmSavePublicDialog = false
                        SoundManager.playClick(context)
                        scope.launch {
                            val saveRes = MedicalDocumentRenderer.saveArtifactToDownloads(
                                context = context,
                                artifact = art,
                                selectedPageIndex = singleIdx
                            )
                            if (saveRes.isSuccess) {
                                val list = saveRes.getOrThrow()
                                val msg = if (list.size == 1) list.first().message
                                else context.resources.getQuantityString(R.plurals.medexp_saved_files_msg, list.size, list.size)
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    saveRes.exceptionOrNull()?.message ?: context.getString(R.string.medexp_save_err),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) {
                    ActionButtonLabel(stringResource(R.string.medexp_save_btn), Icons.Default.FileDownload)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSavePublicDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        )
    }

    if (confirmShareSensitiveDialog && generatedArtifact != null) {
        val art = generatedArtifact!!
        val singleIdx = if (art.format == MedicalExportFormat.PNG && exportSinglePngPageOnly) previewPageIndex else null
        AlertDialog(
            onDismissRequest = { confirmShareSensitiveDialog = false },
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.medexp_share_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(stringResource(R.string.medexp_share_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmShareSensitiveDialog = false
                        SoundManager.playClick(context)
                        runCatching {
                            val chooser = MedicalDocumentRenderer.createShareChooserIntent(
                                context = context,
                                artifact = art,
                                selectedPageIndex = singleIdx
                            )
                            context.startActivity(chooser)
                        }.onFailure {
                            Toast.makeText(context, context.getString(R.string.medexp_share_err), Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    ActionButtonLabel(stringResource(R.string.medexp_share_btn), Icons.Default.Share)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmShareSensitiveDialog = false }) { ActionButtonLabel(stringResource(R.string.action_cancel), Icons.Default.Close) }
            }
        )
    }

    Dialog(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (kind == MedicalExportKind.TREATMENTS) R.string.medexp_title_treatments
                                else R.string.medexp_title_history
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.medexp_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { if (!isGenerating) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // 1. Alcance
                Text(stringResource(R.string.medexp_step1_scope), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (kind == MedicalExportKind.TREATMENTS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TreatmentExportScope.entries.forEach { sc ->
                            val enabled = when (sc) {
                                TreatmentExportScope.SINGLE_TREATMENT -> availableTreatments.isNotEmpty()
                                TreatmentExportScope.MULTIPLE_TREATMENTS -> availableTreatments.isNotEmpty()
                                TreatmentExportScope.BY_PATIENT -> availablePatients.isNotEmpty()
                                TreatmentExportScope.ALL_ACCESSIBLE -> true
                            }
                            ScopeRadioCard(
                                selected = treatmentScope == sc,
                                enabled = enabled && !isGenerating,
                                title = sc.label,
                                subtitle = sc.description,
                                onClick = {
                                    treatmentScope = sc
                                    clearPreviewState()
                                }
                            )
                        }
                    }

                    if (treatmentScope == TreatmentExportScope.SINGLE_TREATMENT && availableTreatments.isNotEmpty()) {
                        val currentTr = availableTreatments.firstOrNull { it.treatmentId == chosenTreatmentId }
                        ExposedDropdownMenuBox(
                            expanded = trDropdownExpanded,
                            onExpandedChange = { if (!isGenerating) trDropdownExpanded = !trDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = currentTr?.let { "${it.nombre} (${it.patientName})" } ?: stringResource(R.string.medexp_select_tr),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.medexp_treatment_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(trDropdownExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(expanded = trDropdownExpanded, onDismissRequest = { trDropdownExpanded = false }) {
                                availableTreatments.forEach { tr ->
                                    DropdownMenuItem(
                                        text = { Text("${tr.nombre} · ${tr.patientName} (${tr.estado})") },
                                        onClick = {
                                            chosenTreatmentId = tr.treatmentId
                                            trDropdownExpanded = false
                                            clearPreviewState()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (treatmentScope == TreatmentExportScope.MULTIPLE_TREATMENTS && availableTreatments.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LabelWithCounterBadge(
                                        label = stringResource(R.string.medexp_selected_tr),
                                        count = selectedMultiTreatmentIds.size,
                                        tone = CounterBadgeTone.PRIMARY,
                                        size = CounterBadgeSize.COMPACT,
                                        showZero = true,
                                        textStyle = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            selectedMultiTreatmentIds = if (selectedMultiTreatmentIds.size == availableTreatments.size) {
                                                emptySet()
                                            } else {
                                                availableTreatments.map { it.treatmentId }.toSet()
                                            }
                                            clearPreviewState()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            stringResource(
                                                if (selectedMultiTreatmentIds.size == availableTreatments.size) R.string.medexp_clear
                                                else R.string.medexp_all_m
                                            ),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                val noPatientLabel = stringResource(R.string.medexp_no_patient)
                                availableTreatments.forEach { tr ->
                                    val checked = tr.treatmentId in selectedMultiTreatmentIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isGenerating) {
                                                selectedMultiTreatmentIds = if (checked) {
                                                    selectedMultiTreatmentIds - tr.treatmentId
                                                } else {
                                                    selectedMultiTreatmentIds + tr.treatmentId
                                                }
                                                clearPreviewState()
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = !isGenerating,
                                            onCheckedChange = {
                                                selectedMultiTreatmentIds = if (checked) {
                                                    selectedMultiTreatmentIds - tr.treatmentId
                                                } else {
                                                    selectedMultiTreatmentIds + tr.treatmentId
                                                }
                                                clearPreviewState()
                                            }
                                        )
                                        Text(
                                            "${tr.nombre} · ${tr.patientName.ifBlank { noPatientLabel }} (${tr.estado})",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (treatmentScope == TreatmentExportScope.BY_PATIENT && availablePatients.isNotEmpty()) {
                        val currentPat = availablePatients.firstOrNull { it.patientId == chosenTreatmentPatientId }
                        ExposedDropdownMenuBox(
                            expanded = patDropdownExpanded,
                            onExpandedChange = { if (!isGenerating) patDropdownExpanded = !patDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = currentPat?.nombre ?: stringResource(R.string.medexp_select_pat),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.medexp_patient_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(patDropdownExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(expanded = patDropdownExpanded, onDismissRequest = { patDropdownExpanded = false }) {
                                availablePatients.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text("${p.nombre} (${p.parentesco})") },
                                        onClick = {
                                            chosenTreatmentPatientId = p.patientId
                                            patDropdownExpanded = false
                                            clearPreviewState()
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val canMultiPatient = availablePatients.size >= 2
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MedicalHistoryExportScope.entries.forEach { sc ->
                            val enabled = when (sc) {
                                MedicalHistoryExportScope.MULTIPLE_PATIENTS -> canMultiPatient
                                MedicalHistoryExportScope.SPECIFIC_TREATMENT -> availableTreatments.isNotEmpty()
                                else -> availablePatients.isNotEmpty()
                            }
                            ScopeRadioCard(
                                selected = historyScope == sc,
                                enabled = enabled && !isGenerating,
                                title = sc.label,
                                subtitle = if (sc == MedicalHistoryExportScope.MULTIPLE_PATIENTS && !canMultiPatient) {
                                    stringResource(R.string.medexp_multi_pat_req)
                                } else sc.description,
                                onClick = {
                                    historyScope = sc
                                    clearPreviewState()
                                }
                            )
                        }
                    }

                    if (historyScope != MedicalHistoryExportScope.MULTIPLE_PATIENTS && availablePatients.isNotEmpty()) {
                        val curPat = availablePatients.firstOrNull { it.patientId == chosenHistoryPatientId }
                        ExposedDropdownMenuBox(
                            expanded = patDropdownExpanded,
                            onExpandedChange = { if (!isGenerating) patDropdownExpanded = !patDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = curPat?.nombre ?: stringResource(R.string.medexp_select_pat),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.medexp_patient_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(patDropdownExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(expanded = patDropdownExpanded, onDismissRequest = { patDropdownExpanded = false }) {
                                availablePatients.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text("${p.nombre} (${p.parentesco})") },
                                        onClick = {
                                            chosenHistoryPatientId = p.patientId
                                            chosenHistoryTreatmentId = availableTreatments.firstOrNull {
                                                it.patientId == p.patientId
                                            }?.treatmentId ?: availableTreatments.firstOrNull()?.treatmentId.orEmpty()
                                            patDropdownExpanded = false
                                            clearPreviewState()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (historyScope == MedicalHistoryExportScope.BY_DATE_RANGE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MedDateSelectorField(
                                label = stringResource(R.string.smov_date_from),
                                isoDate = startDateIso,
                                onDateSelected = { startDateIso = it; clearPreviewState() },
                                modifier = Modifier.weight(1f)
                            )
                            MedDateSelectorField(
                                label = stringResource(R.string.smov_date_to),
                                isoDate = endDateIso,
                                onDateSelected = { endDateIso = it; clearPreviewState() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (historyScope == MedicalHistoryExportScope.SPECIFIC_TREATMENT) {
                        val patTreatments = remember(chosenHistoryPatientId, availableTreatments) {
                            val filtered = availableTreatments.filter { it.patientId == chosenHistoryPatientId }
                            filtered.ifEmpty { availableTreatments }
                        }
                        val curTr = patTreatments.firstOrNull { it.treatmentId == chosenHistoryTreatmentId }
                            ?: patTreatments.firstOrNull()
                        LaunchedEffect(curTr?.treatmentId) {
                            if (curTr != null && chosenHistoryTreatmentId.isBlank()) {
                                chosenHistoryTreatmentId = curTr.treatmentId
                            }
                        }
                        ExposedDropdownMenuBox(
                            expanded = hTrDropdownExpanded,
                            onExpandedChange = { if (!isGenerating) hTrDropdownExpanded = !hTrDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = curTr?.let { "${it.nombre} (${it.estado})" } ?: stringResource(R.string.medexp_no_tr_avail),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.medexp_specific_tr)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(hTrDropdownExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, true).fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            ExposedDropdownMenu(expanded = hTrDropdownExpanded, onDismissRequest = { hTrDropdownExpanded = false }) {
                                patTreatments.forEach { tr ->
                                    DropdownMenuItem(
                                        text = { Text("${tr.nombre} · ${tr.estado}") },
                                        onClick = {
                                            chosenHistoryTreatmentId = tr.treatmentId
                                            hTrDropdownExpanded = false
                                            clearPreviewState()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (historyScope == MedicalHistoryExportScope.MULTIPLE_PATIENTS) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.medexp_selected_pat),
                                    count = selectedMultiPatientIds.size,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT,
                                    showZero = true,
                                    textStyle = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    fillTextWeight = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                availablePatients.forEach { pat ->
                                    val checked = pat.patientId in selectedMultiPatientIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isGenerating) {
                                                selectedMultiPatientIds = if (checked) {
                                                    selectedMultiPatientIds - pat.patientId
                                                } else {
                                                    selectedMultiPatientIds + pat.patientId
                                                }
                                                clearPreviewState()
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            enabled = !isGenerating,
                                            onCheckedChange = {
                                                selectedMultiPatientIds = if (checked) {
                                                    selectedMultiPatientIds - pat.patientId
                                                } else {
                                                    selectedMultiPatientIds + pat.patientId
                                                }
                                                clearPreviewState()
                                            }
                                        )
                                        Text("${pat.nombre} (${pat.parentesco})", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Opciones de contenido (para exportación de tratamientos)
                if (kind == MedicalExportKind.TREATMENTS) {
                    Text(stringResource(R.string.medexp_step2_content), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !summaryOnly,
                            onClick = { if (!isGenerating) { summaryOnly = false; clearPreviewState() } },
                            label = { Text(stringResource(R.string.medexp_content_all), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = summaryOnly,
                            onClick = { if (!isGenerating) { summaryOnly = true; clearPreviewState() } },
                            label = { Text(stringResource(R.string.medexp_content_summary), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            ExportOptionToggleRow(stringResource(R.string.medexp_opt_admin_hist), includeAdminHistory && !summaryOnly, !isGenerating && !summaryOnly) {
                                includeAdminHistory = it; clearPreviewState()
                            }
                            ExportOptionToggleRow(stringResource(R.string.medexp_opt_reversions), includeReversions && !summaryOnly, !isGenerating && !summaryOnly) {
                                includeReversions = it; clearPreviewState()
                            }
                            ExportOptionToggleRow(stringResource(R.string.medexp_opt_observations), includeObservations, !isGenerating) {
                                includeObservations = it; clearPreviewState()
                            }
                            ExportOptionToggleRow(stringResource(R.string.medexp_opt_professional), includeProfessionalInfo, !isGenerating) {
                                includeProfessionalInfo = it; clearPreviewState()
                            }
                            ExportOptionToggleRow(stringResource(R.string.medexp_opt_financial), includeFinancialInfo, !isGenerating) {
                                includeFinancialInfo = it; clearPreviewState()
                            }
                        }
                    }
                }

                // Formato
                Text(
                    stringResource(
                        if (kind == MedicalExportKind.TREATMENTS) R.string.medexp_step3_format
                        else R.string.medexp_step2_format
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MedicalExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = {
                                if (!isGenerating && selectedFormat != fmt) {
                                    selectedFormat = fmt
                                    clearPreviewState()
                                }
                            },
                            label = { Text(fmt.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                // Botón Generar / Vista previa
                Button(
                    onClick = { runGeneratePreview() },
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (generatedArtifact == null) R.string.medexp_btn_generate else R.string.medexp_btn_regenerate))
                }

                if (isGenerating) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { generationProgress.coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = progressLabel.ifBlank { stringResource(R.string.medexp_processing) },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }

                // 3. Vista previa + acciones seguras Guardar/Compartir
                generatedArtifact?.let { artifact ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.CheckCircle, null, tint = MedTheme.colors.success, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.medexp_ready_fmt, artifact.format.label),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                LabelWithCounterBadge(
                                    label = stringResource(R.string.medexp_pages_label),
                                    count = if (previewBitmaps.isNotEmpty()) previewBitmaps.size else artifact.pageCount,
                                    tone = CounterBadgeTone.TEAL,
                                    size = CounterBadgeSize.COMPACT
                                )
                            }

                            if (previewBitmaps.isNotEmpty()) {
                                val safeIdx = previewPageIndex.coerceIn(0, previewBitmaps.lastIndex)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Image(
                                        bitmap = previewBitmaps[safeIdx].asImageBitmap(),
                                        contentDescription = stringResource(R.string.medexp_preview_page_cd_fmt, safeIdx + 1),
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 380.dp)
                                    )
                                }
                                if (previewBitmaps.size > 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { if (previewPageIndex > 0) previewPageIndex-- },
                                            enabled = safeIdx > 0,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, modifier = Modifier.size(18.dp))
                                            Text(stringResource(R.string.medexp_prev), style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(
                                            stringResource(R.string.medexp_page_of_fmt, safeIdx + 1, previewBitmaps.size),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        OutlinedButton(
                                            onClick = { if (previewPageIndex < previewBitmaps.lastIndex) previewPageIndex++ },
                                            enabled = safeIdx < previewBitmaps.lastIndex,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(stringResource(R.string.medexp_next), style = MaterialTheme.typography.labelSmall)
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (artifact.format == MedicalExportFormat.PNG) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().clickable { exportSinglePngPageOnly = !exportSinglePngPageOnly }
                                        ) {
                                            Checkbox(
                                                checked = exportSinglePngPageOnly,
                                                onCheckedChange = { exportSinglePngPageOnly = it }
                                            )
                                            Text(
                                                stringResource(R.string.medexp_png_single_fmt, safeIdx + 1, previewBitmaps.size),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            } else if (!artifact.textPreview.isNullOrBlank()) {
                                val truncSuffix = stringResource(R.string.medexp_preview_trunc_fmt, artifact.textPreview.length)
                                val snippet = remember(artifact.textPreview, truncSuffix) {
                                    if (artifact.textPreview.length > 9000) {
                                        artifact.textPreview.take(9000) + truncSuffix
                                    } else artifact.textPreview
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 260.dp)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = snippet,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontFamily = FontFamily.Monospace,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier
                                                .verticalScroll(rememberScrollState())
                                                .padding(10.dp)
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(artifact.baseFileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            val sizeKb = artifact.files.sumOf { it.length() } / 1024L
                                            Text(
                                                stringResource(R.string.medexp_approx_size_fmt, sizeKb.coerceAtLeast(1L)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (artifact.format == MedicalExportFormat.XLSX && kind == MedicalExportKind.TREATMENTS) {
                                        Text(
                                            stringResource(R.string.medexp_sheets_fmt, MedicalExportFormatter.TREATMENT_XLSX_SHEETS.joinToString(" · ")),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Text(
                                stringResource(R.string.medexp_cache_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { SoundManager.playClick(context); confirmSavePublicDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = { SoundManager.playClick(context); confirmShareSensitiveDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.shist_share_btn), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportOptionToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ScopeRadioCard(
    selected: Boolean,
    enabled: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(selected = selected, onClick = { if (enabled) onClick() }, enabled = enabled)
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
