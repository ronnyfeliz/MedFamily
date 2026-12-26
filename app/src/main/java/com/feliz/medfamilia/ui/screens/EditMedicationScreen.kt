package com.feliz.medfamilia.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.designsystem.MedEmptyState
import com.feliz.medfamilia.ui.components.designsystem.MedLoadingState
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme

@Composable
fun EditMedicationScreen(
    medicationId: String,
    patientId: String,
    onBack: () -> Unit
) {
    val repository = remember { FirebaseRepository() }

    var medication by remember { mutableStateOf<Medication?>(null) }
    var schedules by remember { mutableStateOf<List<com.feliz.medfamilia.data.model.MedicationSchedule>>(emptyList()) }
    var activeTreatmentLinksCount by remember { mutableIntStateOf(0) }
    var historicalTreatmentLinksCount by remember { mutableIntStateOf(0) }
    var associatedTreatments by remember { mutableStateOf<List<com.feliz.medfamilia.util.CentralInventoryPolicy.AssociatedTreatmentInfo>>(emptyList()) }
    var isScopeLockedByServer by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }

    LaunchedEffect(medicationId) {
        try {
            val found = repository.getMedicationsByIds(listOf(medicationId))[medicationId]
                ?: repository.getAllMedications(patientId).find { it.medicationId == medicationId }
            if (found != null) {
                medication = found
                schedules = repository.getSchedules(medicationId, found.familyId)
                val associations = repository.getMedicationAssociations(
                    medicationId = medicationId,
                    familyId = found.familyId
                )
                activeTreatmentLinksCount = associations.references.activeCount
                historicalTreatmentLinksCount = associations.references.finalizedCount + associations.references.archivedCount
                associatedTreatments = associations.treatments
                isScopeLockedByServer = repository.isMedicationScopeLocked(medicationId)
            }
        } catch (e: Exception) {
            android.util.Log.e("EditMedicationScreen", "Failed to load medicationId=$medicationId", e)
            loadError = true
        }
        isLoading = false
    }

    when {
        isLoading -> {
            AppBackground {
                MedLoadingState(
                    message = stringResource(R.string.edit_med_loading),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        loadError || medication == null -> {
            AppBackground {
                MedEmptyState(
                    icon = MedIcons.Error,
                    title = stringResource(R.string.edit_med_error_title),
                    subtitle = stringResource(R.string.edit_med_error_sub),
                    iconTint = MedTheme.colors.danger,
                    actionLabel = stringResource(R.string.action_back),
                    actionIcon = MedIcons.Back,
                    onAction = onBack,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        else -> {
            AddMedicationScreen(
                patientId = patientId,
                onBack = onBack,
                existingMedication = medication,
                existingSchedules = schedules,
                activeTreatmentLinksCount = activeTreatmentLinksCount,
                historicalTreatmentLinksCount = historicalTreatmentLinksCount,
                isScopeLockedByServer = isScopeLockedByServer,
                associatedTreatments = associatedTreatments
            )
        }
    }
}
