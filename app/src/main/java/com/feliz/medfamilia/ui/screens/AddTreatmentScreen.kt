package com.feliz.medfamilia.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.feliz.medfamilia.R
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.ui.components.ActionButtonLabel
import com.feliz.medfamilia.ui.components.CircularCounterBadge
import com.feliz.medfamilia.ui.components.ConfirmDestructiveDialog
import com.feliz.medfamilia.ui.components.CounterBadgeSize
import com.feliz.medfamilia.ui.components.CounterBadgeTone
import com.feliz.medfamilia.ui.components.EMPTY_MEDICAL_DIRECTORY_MESSAGE
import com.feliz.medfamilia.ui.components.FamilyShareSelectorDialog
import com.feliz.medfamilia.ui.components.TreatmentProfessionalCard
import com.feliz.medfamilia.ui.components.TreatmentProfessionalsSelectorDialog
import com.feliz.medfamilia.ui.components.UnavailableProfessionalCard
import com.feliz.medfamilia.ui.components.rememberUnsavedChangesGuard
import com.feliz.medfamilia.ui.components.designsystem.MedBadgeTone
import com.feliz.medfamilia.ui.components.designsystem.MedOutlinedButton
import com.feliz.medfamilia.ui.components.designsystem.MedPrimaryButton
import com.feliz.medfamilia.ui.components.designsystem.MedStatusBadge
import com.feliz.medfamilia.ui.components.designsystem.MedTextButton
import com.feliz.medfamilia.ui.components.help.ContextualHelpIcon
import com.feliz.medfamilia.ui.components.help.HelpTopic
import com.feliz.medfamilia.ui.theme.MedIcons
import com.feliz.medfamilia.ui.theme.MedTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import com.feliz.medfamilia.ui.theme.AppBackground
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.PatientAssociationMode
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.SoundManager
import com.feliz.medfamilia.util.TreatmentPatientAssociationHelper
import com.feliz.medfamilia.util.TreatmentPolicies
import com.feliz.medfamilia.util.TreatmentProfessionalHelper
import com.feliz.medfamilia.util.TreatmentShareDecision
import com.feliz.medfamilia.util.TreatmentSharePolicy
import java.util.UUID

@StringRes
private fun treatmentTypeLabelRes(canonical: String): Int = when (canonical) {
    "Dosis fija" -> R.string.add_tr_type_fixed
    "Dosis progresiva" -> R.string.add_tr_type_progressive
    "Dosis intermitente" -> R.string.add_tr_type_intermittent
    "Por fases" -> R.string.add_tr_type_phased
    "Calendario personalizado" -> R.string.add_tr_type_custom
    "Según necesidad (PRN)" -> R.string.add_tr_type_prn
    else -> R.string.add_tr_type_fixed
}

@StringRes
private fun treatmentTypeDescRes(canonical: String): Int = when (canonical) {
    "Dosis fija" -> R.string.add_tr_type_fixed_desc
    "Dosis progresiva" -> R.string.add_tr_type_progressive_desc
    "Dosis intermitente" -> R.string.add_tr_type_intermittent_desc
    "Por fases" -> R.string.add_tr_type_phased_desc
    "Calendario personalizado" -> R.string.add_tr_type_custom_desc
    "Según necesidad (PRN)" -> R.string.add_tr_type_prn_desc
    else -> R.string.add_tr_type_fixed_desc
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTreatmentScreen(
    existingTreatment: Treatment? = null,
    initialPatientId: String = "",
    onBack: () -> Unit,
    onSave: (Treatment) -> Unit,
    onSaveWithShare: ((Treatment, Family?, String) -> Unit)? = null,
    onOpenMedicalDirectory: () -> Unit = {}
) {
    val context = LocalContext.current
    val darkTheme = com.feliz.medfamilia.ui.theme.MedTheme.isDark
    val isEditing = existingTreatment != null
    val initialLinkedPatientId = existingTreatment?.patientId?.trim().orEmpty()

    var nombre by remember { mutableStateOf(existingTreatment?.nombre ?: "") }
    var description by remember { mutableStateOf(existingTreatment?.description ?: "") }
    var manualPatientName by remember {
        mutableStateOf(if (initialLinkedPatientId.isBlank()) existingTreatment?.patientName.orEmpty() else "")
    }
    var selectedPatientId by remember { mutableStateOf(initialLinkedPatientId) }
    var linkedPatientFallbackName by remember {
        mutableStateOf(if (initialLinkedPatientId.isNotBlank()) existingTreatment?.patientName.orEmpty() else "")
    }
    var authorizedPatients by remember { mutableStateOf<List<Patient>>(emptyList()) }
    var patientSearchQuery by remember { mutableStateOf("") }
    var showPatientPicker by remember { mutableStateOf(initialLinkedPatientId.isBlank()) }
    var showUnlinkPatientDialog by remember { mutableStateOf(false) }
    var patientMode by remember {
        mutableStateOf(
            if (initialLinkedPatientId.isNotBlank() || (existingTreatment == null && initialPatientId.isNotBlank())) {
                PatientAssociationMode.REGISTERED
            } else {
                PatientAssociationMode.MANUAL
            }
        )
    }
    var tipoTratamiento by remember { mutableStateOf(existingTreatment?.tipoTratamiento?.ifBlank { "Dosis fija" } ?: "Dosis fija") }
    var fechaInicio by remember { mutableStateOf(existingTreatment?.fechaInicio ?: "") }
    var fechaFin by remember { mutableStateOf(existingTreatment?.fechaFin ?: "") }
    val initialLinkedProfessionalIds = remember(existingTreatment?.treatmentId) {
        TreatmentProfessionalHelper.normalizeIds(existingTreatment?.professionalIds.orEmpty())
    }
    var selectedProfessionalIds by remember(existingTreatment?.treatmentId) {
        mutableStateOf(initialLinkedProfessionalIds)
    }
    val initialAssignmentsHydrated = remember(existingTreatment?.treatmentId) {
        existingTreatment?.let { TreatmentProfessionalHelper.hydrateAssignments(it) }.orEmpty()
    }
    var professionalAssociatedAtByKey by remember(existingTreatment?.treatmentId) {
        mutableStateOf(
            initialAssignmentsHydrated
                .filter { it.active }
                .associate {
                    TreatmentProfessionalHelper.assignmentKey(it.doctorId, it.displayName) to
                        (it.associatedAt.takeIf { ts -> ts > 0L } ?: it.startedAt)
                }
        )
    }
    var primaryProfessionalManuallySet by remember(existingTreatment?.treatmentId) {
        mutableStateOf(existingTreatment?.primaryProfessionalManuallySet ?: false)
    }
    var primaryProfessionalKey by remember(existingTreatment?.treatmentId) {
        val activeHydrated = initialAssignmentsHydrated.filter { it.active }
        val explicitLegacy = existingTreatment?.primaryProfessionalId?.takeIf { it in initialLinkedProfessionalIds }
            ?.let { TreatmentProfessionalHelper.assignmentKey(it, "") }
        val existingResp = activeHydrated
            .firstOrNull { it.role.equals(TreatmentProfessionalHelper.ROLE_RESPONSIBLE, ignoreCase = true) }
            ?.let { TreatmentProfessionalHelper.assignmentKey(it.doctorId, it.displayName) }
        val allLackAssoc = activeHydrated.isNotEmpty() && activeHydrated.all {
            (it.associatedAt.takeIf { ts -> ts > 0L } ?: 0L) <= 0L
        }
        val initialKey = when {
            existingTreatment?.primaryProfessionalManuallySet == true && !existingResp.isNullOrBlank() -> existingResp
            allLackAssoc && !existingResp.isNullOrBlank() -> existingResp
            allLackAssoc && !explicitLegacy.isNullOrBlank() -> explicitLegacy
            activeHydrated.isNotEmpty() -> {
                val oldest = activeHydrated.minByOrNull { it.associatedAt.takeIf { ts -> ts > 0L } ?: 0L }
                oldest?.let { TreatmentProfessionalHelper.assignmentKey(it.doctorId, it.displayName) }.orEmpty()
            }
            !explicitLegacy.isNullOrBlank() -> explicitLegacy
            else -> initialLinkedProfessionalIds.firstOrNull()?.let { TreatmentProfessionalHelper.assignmentKey(it, "") }.orEmpty()
        }
        mutableStateOf(initialKey)
    }
    var primaryProfessionalId by remember(existingTreatment?.treatmentId) {
        mutableStateOf(
            if (primaryProfessionalKey.startsWith("id:")) primaryProfessionalKey.removePrefix("id:") else ""
        )
    }
    var professionalChangeReason by remember(existingTreatment?.treatmentId) { mutableStateOf("") }
    var dialogChangeReason by remember { mutableStateOf("") }
    var legacyLinkedProfessionalSummary by remember(existingTreatment?.treatmentId) {
        mutableStateOf(
            if (initialLinkedProfessionalIds.isNotEmpty()) existingTreatment?.responsibleProfessional.orEmpty()
            else ""
        )
    }
    var manualProfessionals by remember(existingTreatment?.treatmentId) {
        val fromAssignments = existingTreatment?.professionalAssignments
            ?.filter { it.active && it.doctorId.isBlank() && it.displayName.isNotBlank() }
            ?.map { it.displayName.trim() }
            .orEmpty()
        val initialList = when {
            fromAssignments.isNotEmpty() -> fromAssignments
            initialLinkedProfessionalIds.isEmpty() && !existingTreatment?.responsibleProfessional.isNullOrBlank() ->
                TreatmentProfessionalHelper.parseSummaryNames(existingTreatment!!.responsibleProfessional)
            else -> emptyList()
        }
        mutableStateOf(initialList.distinctBy { it.lowercase() })
    }
    var manualProfessionalInput by remember { mutableStateOf("") }
    var replaceTargetInfo by remember { mutableStateOf<Pair<String, String>?>(null) } // ("dir:<id>" or "man:<idx>", currentDisplayName)
    var replaceManualDraft by remember { mutableStateOf("") }
    var replaceUseDirectory by remember { mutableStateOf(true) }
    var pendingRemoveProf by remember { mutableStateOf<Pair<String, String>?>(null) } // ("dir:<id>" or "man:<idx>", displayName)
    var pendingReplaceProf by remember { mutableStateOf<Triple<String, String, Pair<String, String>>?>(null) } // (slotKey, oldName, ("dir:<id>" or "man:<name>") to newName)
    var pendingSelectorRemovedIds by remember { mutableStateOf<Pair<List<String>, List<String>>?>(null) } // (nextIds, removedIds)
    var pendingSetPrimaryProf by remember { mutableStateOf<Pair<String, String>?>(null) } // (assignmentKey, displayName)
    var showManualProfessionalField by remember(existingTreatment?.treatmentId) {
        mutableStateOf(false)
    }
    var initialFormHydrated by remember { mutableStateOf(false) }
    var directoryDoctors by remember { mutableStateOf<List<DoctorContact>>(emptyList()) }
    var doctorsLoading by remember { mutableStateOf(true) }
    var showProfessionalsSelector by remember { mutableStateOf(false) }
    var notas by remember { mutableStateOf(existingTreatment?.notas ?: "") }

    var allUserFamilies by remember { mutableStateOf<List<Family>>(emptyList()) }
    var eligibleFamilies by remember { mutableStateOf<List<Family>>(emptyList()) }
    var familyPerms by remember { mutableStateOf<Map<String, EffectiveFamilyPermissionContext>>(emptyMap()) }
    var currentUserId by remember { mutableStateOf("") }
    var selectedFamilyId by remember { mutableStateOf(existingTreatment?.familyId ?: "") }
    var shareNote by remember { mutableStateOf("") }
    var showFamilySelectorDialog by remember { mutableStateOf(false) }
    var familyMembers by remember { mutableStateOf<List<FamilyMember>>(emptyList()) }
    var familyMemberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var assignedUids by remember { mutableStateOf(existingTreatment?.assignedMemberUids.orEmpty().toSet()) }
    var shareWithFamily by remember { mutableStateOf(existingTreatment?.familyId?.isNotBlank() == true) }
    val repository = remember { FirebaseRepository() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    suspend fun refreshDirectoryDoctors() {
        doctorsLoading = true
        directoryDoctors = runCatching { repository.getDoctors() }.getOrDefault(emptyList())
        doctorsLoading = false
    }

    LaunchedEffect(Unit) {
        refreshDirectoryDoctors()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { refreshDirectoryDoctors() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        currentUserId = repository.getCurrentUserId() ?: ""
        val allFamilies = repository.getUserFamilies()
        allUserFamilies = allFamilies
        val perms = repository.getAllMyFamilyPermissions()
        familyPerms = perms
        val allowed = allFamilies.filter { fam ->
            val ctx = perms[fam.familyId]
            ctx != null && !ctx.isSuspended
        }
        eligibleFamilies = allowed
        if (existingTreatment != null) {
            selectedFamilyId = existingTreatment.familyId
            shareWithFamily = existingTreatment.familyId.isNotBlank()
        } else {
            val activeFid = repository.getUserFamilyId()
            selectedFamilyId = if (allowed.any { it.familyId == activeFid }) activeFid
            else allowed.firstOrNull()?.familyId.orEmpty()
        }
        authorizedPatients = runCatching {
            repository.getAuthorizedPatientsForUser(includeArchived = true)
        }.getOrDefault(emptyList())
        if (existingTreatment == null && initialPatientId.isNotBlank()) {
            val preSelected = authorizedPatients.firstOrNull {
                it.patientId == initialPatientId && !it.archivado
            }
            if (preSelected != null) {
                patientMode = PatientAssociationMode.REGISTERED
                selectedPatientId = preSelected.patientId
                linkedPatientFallbackName = preSelected.nombre
                showPatientPicker = false
                if (preSelected.familyId.isNotBlank() && allowed.any { it.familyId == preSelected.familyId }) {
                    selectedFamilyId = preSelected.familyId
                }
            } else {
                patientMode = PatientAssociationMode.MANUAL
                showPatientPicker = true
            }
        }
        initialFormHydrated = true
    }

    LaunchedEffect(selectedFamilyId, shareWithFamily) {
        if (shareWithFamily && selectedFamilyId.isNotBlank()) {
            val loadedMembers = repository.getFamilyMembers(selectedFamilyId)
            familyMembers = loadedMembers
            val names = mutableMapOf<String, String>()
            for (m in loadedMembers) {
                names[m.uid] = m.name.ifBlank { repository.getUserName(m.uid) }.ifBlank { context.getString(R.string.add_tr_member_default) }
            }
            familyMemberNames = names
        } else {
            familyMembers = emptyList()
            familyMemberNames = emptyMap()
        }
    }

    val hasFamily = eligibleFamilies.isNotEmpty()
    val canAssignInSelected = selectedFamilyId.isNotBlank() &&
        (familyPerms[selectedFamilyId]?.let { it.isPrimaryAdmin || it.permissions.treatAssignMembers } == true)

    val doctorsById = remember(directoryDoctors) {
        directoryDoctors.associateBy { it.doctorId }
    }
    val resolvedProfessionals = remember(selectedProfessionalIds, doctorsById) {
        TreatmentProfessionalHelper.resolveAssociations(selectedProfessionalIds, doctorsById)
    }
    val unresolvedFallbackNames = remember(
        resolvedProfessionals.missingIds,
        resolvedProfessionals.found,
        legacyLinkedProfessionalSummary,
        directoryDoctors
    ) {
        if (resolvedProfessionals.missingIds.isEmpty()) emptyList()
        else TreatmentProfessionalHelper.extractUnresolvedFallbackNames(
            responsibleSummary = legacyLinkedProfessionalSummary,
            resolvedDoctors = resolvedProfessionals.found,
            allKnownDoctors = directoryDoctors
        )
    }

    val existingFinalized = existingTreatment?.let { TreatmentPolicies.isFinalized(it) } == true
    val effectiveTreatmentFamilyId = if (isEditing) {
        existingTreatment?.familyId.orEmpty()
    } else if (shareWithFamily) {
        selectedFamilyId
    } else {
        ""
    }
    val familyNamesMap = remember(allUserFamilies) {
        allUserFamilies.associate { it.familyId to it.name }
    }
    val eligiblePatients = remember(authorizedPatients, effectiveTreatmentFamilyId, initialLinkedPatientId) {
        TreatmentPatientAssociationHelper.eligiblePatientsForTreatment(
            patients = authorizedPatients,
            treatmentFamilyId = effectiveTreatmentFamilyId,
            currentLinkedPatientId = initialLinkedPatientId
        )
    }
    val filteredPatients = remember(eligiblePatients, patientSearchQuery) {
        TreatmentPatientAssociationHelper.filterPatientsByQuery(eligiblePatients, patientSearchQuery)
    }
    val selectedPatientObj = remember(authorizedPatients, selectedPatientId) {
        selectedPatientId.takeIf { it.isNotBlank() }?.let { pid ->
            authorizedPatients.firstOrNull { it.patientId == pid }
        }
    }
    val hasCrossFamilyPatientConflict = remember(selectedPatientObj, effectiveTreatmentFamilyId, initialLinkedPatientId) {
        TreatmentPatientAssociationHelper.hasCrossFamilyConflict(
            selectedPatient = selectedPatientObj,
            treatmentFamilyId = effectiveTreatmentFamilyId,
            existingPatientId = initialLinkedPatientId
        )
    }
    val resolvedPatient = TreatmentPatientAssociationHelper.resolveAssociation(
        mode = patientMode,
        selectedPatient = selectedPatientObj,
        fallbackLinkedPatientId = selectedPatientId,
        fallbackLinkedPatientName = linkedPatientFallbackName,
        manualPatientName = manualPatientName
    )
    val canSavePatient = TreatmentPatientAssociationHelper.canSavePatientSelection(
        mode = patientMode,
        selectedPatient = selectedPatientObj,
        fallbackLinkedPatientId = selectedPatientId,
        fallbackLinkedPatientName = linkedPatientFallbackName,
        manualPatientName = manualPatientName,
        treatmentFamilyId = effectiveTreatmentFamilyId,
        existingPatientId = initialLinkedPatientId
    )

    fun oldestRemainingProfessionalKey(
        dirIds: List<String>,
        manNames: List<String>,
        assocMap: Map<String, Long>
    ): String {
        val candidates = buildList {
            dirIds.forEachIndexed { idx, id ->
                val k = TreatmentProfessionalHelper.assignmentKey(id, "")
                add(Triple(k, assocMap[k] ?: 0L, idx))
            }
            manNames.forEachIndexed { idx, nm ->
                val k = TreatmentProfessionalHelper.assignmentKey("", nm)
                add(Triple(k, assocMap[k] ?: 0L, dirIds.size + idx))
            }
        }
        return candidates.minWithOrNull(
            compareBy<Triple<String, Long, Int>> { it.second.takeIf { ts -> ts > 0L } ?: Long.MAX_VALUE }
                .thenBy { it.third }
        )?.first.orEmpty()
    }

    fun applyPrimaryKey(newKey: String, manual: Boolean) {
        primaryProfessionalKey = newKey
        primaryProfessionalManuallySet = manual
        primaryProfessionalId = if (newKey.startsWith("id:")) newKey.removePrefix("id:") else ""
    }

    if (showProfessionalsSelector) {
        TreatmentProfessionalsSelectorDialog(
            doctors = directoryDoctors,
            initiallySelectedIds = selectedProfessionalIds.toSet(),
            loading = doctorsLoading,
            onDismiss = { showProfessionalsSelector = false },
            onConfirm = { pickedIds ->
                val normalized = TreatmentProfessionalHelper.normalizeIds(pickedIds.toList())
                val removed = selectedProfessionalIds.filter { it !in normalized }
                if (removed.isNotEmpty()) {
                    dialogChangeReason = professionalChangeReason
                    pendingSelectorRemovedIds = normalized to removed
                } else {
                    val now = System.currentTimeMillis()
                    val nextAssoc = professionalAssociatedAtByKey.toMutableMap()
                    normalized.forEach { id ->
                        val k = TreatmentProfessionalHelper.assignmentKey(id, "")
                        if (!nextAssoc.containsKey(k)) nextAssoc[k] = now
                    }
                    selectedProfessionalIds = normalized
                    // Evitar duplicados si un profesional agregado manualmente ahora se seleccionó desde el directorio
                    val pickedNamesLower = selectedProfessionalIds.mapNotNull { doctorsById[it]?.fullName?.trim()?.lowercase() }.toSet()
                    manualProfessionals = manualProfessionals.filterNot { it.trim().lowercase() in pickedNamesLower }
                    professionalAssociatedAtByKey = nextAssoc
                    val remainingKeys = (selectedProfessionalIds.map { TreatmentProfessionalHelper.assignmentKey(it, "") } +
                        manualProfessionals.map { TreatmentProfessionalHelper.assignmentKey("", it) }).toSet()
                    if (primaryProfessionalKey.isBlank() || primaryProfessionalKey !in remainingKeys) {
                        applyPrimaryKey(oldestRemainingProfessionalKey(selectedProfessionalIds, manualProfessionals, nextAssoc), manual = false)
                    }
                    showProfessionalsSelector = false
                }
            },
            onOpenMedicalDirectory = onOpenMedicalDirectory
        )
    }

    replaceTargetInfo?.let { (slotKey, currentName) ->
        val isDirSlot = slotKey.startsWith("dir:")
        val oldDirId = if (isDirSlot) slotKey.removePrefix("dir:") else ""
        val oldManIdx = if (!isDirSlot) slotKey.removePrefix("man:").toIntOrNull() ?: -1 else -1
        AlertDialog(
            onDismissRequest = { replaceTargetInfo = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = stringResource(R.string.add_tr_replace_prof_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.add_tr_replace_prof_body, currentName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        FilterChip(
                            selected = replaceUseDirectory,
                            onClick = { replaceUseDirectory = true },
                            label = { Text(stringResource(R.string.add_tr_dir_chip), maxLines = 1, softWrap = false) },
                            leadingIcon = { Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = !replaceUseDirectory,
                            onClick = { replaceUseDirectory = false },
                            label = { Text(stringResource(R.string.add_tr_manual_chip), maxLines = 1, softWrap = false) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (replaceUseDirectory) {
                        val candidateDocs = directoryDoctors.filter { it.doctorId != oldDirId && it.doctorId !in selectedProfessionalIds }
                        if (candidateDocs.isEmpty()) {
                            Text(
                                text = stringResource(R.string.add_tr_no_other_dir_docs),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            candidateDocs.forEach { cand ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pendingReplaceProf = Triple(
                                                slotKey,
                                                currentName,
                                                "dir:${cand.doctorId}" to cand.fullName
                                            )
                                        }
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(cand.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val spec = TreatmentProfessionalHelper.formatSpecialty(cand)
                                        if (spec.isNotBlank()) {
                                            Text(spec, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = replaceManualDraft,
                            onValueChange = { replaceManualDraft = it },
                            label = { Text(stringResource(R.string.add_tr_prof_name_label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text(stringResource(R.string.add_tr_prof_name_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (!replaceUseDirectory) {
                    MedPrimaryButton(
                        text = stringResource(R.string.add_tr_change_btn),
                        icon = Icons.Default.SwapHoriz,
                        enabled = replaceManualDraft.trim().isNotBlank(),
                        onClick = {
                            val clean = replaceManualDraft.trim()
                            val lower = clean.lowercase()
                            val dupDir = selectedProfessionalIds
                                .filter { it != oldDirId }
                                .any { doctorsById[it]?.fullName?.trim()?.lowercase() == lower }
                            val dupMan = manualProfessionals.withIndex()
                                .any { (i, nm) -> i != oldManIdx && nm.trim().lowercase() == lower }
                            if (dupDir || dupMan) {
                                Toast.makeText(context, context.getString(R.string.add_tr_prof_already_linked), Toast.LENGTH_SHORT).show()
                                return@MedPrimaryButton
                            }
                            pendingReplaceProf = Triple(
                                slotKey,
                                currentName,
                                "man:$clean" to clean
                            )
                        }
                    )
                }
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { replaceTargetInfo = null }
                )
            }
        )
    }

    // Confirmación antes de desvincular un profesional desde su tarjeta
    pendingRemoveProf?.let { (slotKey, displayName) ->
        AlertDialog(
            onDismissRequest = { pendingRemoveProf = null },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.LinkOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.add_tr_unlink_prof_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.add_tr_unlink_prof_body, displayName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.add_tr_unlink_prof_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dialogChangeReason,
                        onValueChange = { dialogChangeReason = it },
                        label = { Text(stringResource(R.string.add_tr_change_reason_opt)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        SoundManager.playClick(context)
                        val removedKey: String
                        if (slotKey.startsWith("dir:")) {
                            val targetId = slotKey.removePrefix("dir:")
                            removedKey = TreatmentProfessionalHelper.assignmentKey(targetId, "")
                            selectedProfessionalIds = TreatmentProfessionalHelper.removeAssociation(
                                selectedProfessionalIds,
                                targetId
                            )
                        } else {
                            val idx = slotKey.removePrefix("man:").toIntOrNull() ?: -1
                            removedKey = if (idx in manualProfessionals.indices) {
                                TreatmentProfessionalHelper.assignmentKey("", manualProfessionals[idx])
                            } else ""
                            if (idx in manualProfessionals.indices) {
                                manualProfessionals = manualProfessionals.toMutableList().apply { removeAt(idx) }
                            }
                        }
                        if (dialogChangeReason.isNotBlank()) {
                            professionalChangeReason = dialogChangeReason.trim()
                        }
                        if (removedKey.isNotBlank() && primaryProfessionalKey == removedKey) {
                            applyPrimaryKey(
                                oldestRemainingProfessionalKey(selectedProfessionalIds, manualProfessionals, professionalAssociatedAtByKey),
                                manual = false
                            )
                        }
                        pendingRemoveProf = null
                    }
                ) { ActionButtonLabel(stringResource(R.string.add_tr_unlink_btn), Icons.Default.LinkOff) }
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { pendingRemoveProf = null }
                )
            }
        )
    }

    // Confirmación antes de quitar profesionales al desmarcarlos en el selector del Directorio
    pendingSelectorRemovedIds?.let { (nextIds, removedIds) ->
        val profUnavailableText = stringResource(R.string.add_tr_prof_unavailable)
        val removedNames = removedIds.map { id ->
            doctorsById[id]?.fullName?.takeIf { it.isNotBlank() }
                ?: existingTreatment?.professionalAssignments?.firstOrNull { it.doctorId == id && it.displayName.isNotBlank() }?.displayName
                ?: profUnavailableText
        }
        AlertDialog(
            onDismissRequest = { pendingSelectorRemovedIds = null },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.LinkOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    pluralStringResource(R.plurals.add_tr_unlink_profs_title, removedIds.size, removedIds.size),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = removedNames.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.add_tr_unlink_multi_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dialogChangeReason,
                        onValueChange = { dialogChangeReason = it },
                        label = { Text(stringResource(R.string.add_tr_change_reason_opt)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = {
                        SoundManager.playClick(context)
                        val now = System.currentTimeMillis()
                        val nextAssoc = professionalAssociatedAtByKey.toMutableMap()
                        nextIds.forEach { id ->
                            val k = TreatmentProfessionalHelper.assignmentKey(id, "")
                            if (!nextAssoc.containsKey(k)) nextAssoc[k] = now
                        }
                        selectedProfessionalIds = nextIds
                        val pickedNamesLower = selectedProfessionalIds.mapNotNull { doctorsById[it]?.fullName?.trim()?.lowercase() }.toSet()
                        manualProfessionals = manualProfessionals.filterNot { it.trim().lowercase() in pickedNamesLower }
                        professionalAssociatedAtByKey = nextAssoc
                        if (dialogChangeReason.isNotBlank()) {
                            professionalChangeReason = dialogChangeReason.trim()
                        }
                        val removedKeys = removedIds.map { TreatmentProfessionalHelper.assignmentKey(it, "") }.toSet()
                        val remainingKeys = (selectedProfessionalIds.map { TreatmentProfessionalHelper.assignmentKey(it, "") } +
                            manualProfessionals.map { TreatmentProfessionalHelper.assignmentKey("", it) }).toSet()
                        if (primaryProfessionalKey in removedKeys || primaryProfessionalKey !in remainingKeys) {
                            applyPrimaryKey(
                                oldestRemainingProfessionalKey(selectedProfessionalIds, manualProfessionals, nextAssoc),
                                manual = false
                            )
                        }
                        pendingSelectorRemovedIds = null
                        showProfessionalsSelector = false
                    }
                ) { ActionButtonLabel(stringResource(R.string.add_tr_unlink_btn), Icons.Default.LinkOff) }
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { pendingSelectorRemovedIds = null }
                )
            }
        )
    }

    // Confirmación antes de sustituir/cambiar un profesional
    pendingReplaceProf?.let { (slotKey, oldName, newTarget) ->
        val (newKey, newName) = newTarget
        val isOldDir = slotKey.startsWith("dir:")
        val oldDirId = if (isOldDir) slotKey.removePrefix("dir:") else ""
        val oldManIdx = if (!isOldDir) slotKey.removePrefix("man:").toIntOrNull() ?: -1 else -1
        AlertDialog(
            onDismissRequest = { pendingReplaceProf = null },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.add_tr_replace_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.add_tr_replace_confirm_body, oldName, newName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.add_tr_replace_confirm_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dialogChangeReason,
                        onValueChange = { dialogChangeReason = it },
                        label = { Text(stringResource(R.string.add_tr_change_reason_opt)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_confirm_upper),
                    icon = Icons.Default.SwapHoriz,
                    onClick = {
                        SoundManager.playClick(context)
                        val now = System.currentTimeMillis()
                        val nextAssoc = professionalAssociatedAtByKey.toMutableMap()
                        val oldAssignKey = if (isOldDir) {
                            TreatmentProfessionalHelper.assignmentKey(oldDirId, "")
                        } else if (oldManIdx in manualProfessionals.indices) {
                            TreatmentProfessionalHelper.assignmentKey("", manualProfessionals[oldManIdx])
                        } else ""
                        val newAssignKey: String
                        if (newKey.startsWith("dir:")) {
                            val candId = newKey.removePrefix("dir:")
                            newAssignKey = TreatmentProfessionalHelper.assignmentKey(candId, "")
                            if (isOldDir) {
                                selectedProfessionalIds = selectedProfessionalIds.map {
                                    if (it == oldDirId) candId else it
                                }.distinct()
                            } else if (oldManIdx in manualProfessionals.indices) {
                                manualProfessionals = manualProfessionals.toMutableList().apply { removeAt(oldManIdx) }
                                selectedProfessionalIds = (selectedProfessionalIds + candId).distinct()
                            }
                            val candNameLower = newName.trim().lowercase()
                            manualProfessionals = manualProfessionals.filterNot { it.trim().lowercase() == candNameLower }
                        } else {
                            val clean = newKey.removePrefix("man:")
                            newAssignKey = TreatmentProfessionalHelper.assignmentKey("", clean)
                            if (isOldDir) {
                                selectedProfessionalIds = TreatmentProfessionalHelper.removeAssociation(selectedProfessionalIds, oldDirId)
                                manualProfessionals = (manualProfessionals + clean).distinctBy { it.lowercase() }
                            } else if (oldManIdx in manualProfessionals.indices) {
                                manualProfessionals = manualProfessionals.toMutableList().apply { set(oldManIdx, clean) }
                            }
                        }
                        if (!nextAssoc.containsKey(newAssignKey)) nextAssoc[newAssignKey] = now
                        professionalAssociatedAtByKey = nextAssoc
                        if (dialogChangeReason.isNotBlank()) {
                            professionalChangeReason = dialogChangeReason.trim()
                        }
                        if (oldAssignKey.isNotBlank() && primaryProfessionalKey == oldAssignKey) {
                            applyPrimaryKey(newAssignKey, manual = primaryProfessionalManuallySet)
                        }
                        pendingReplaceProf = null
                        replaceTargetInfo = null
                    }
                )
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { pendingReplaceProf = null }
                )
            }
        )
    }

    // Confirmación antes de cambiar al profesional Principal (la elección manual prevalece sobre la antigüedad)
    pendingSetPrimaryProf?.let { (targetKey, targetName) ->
        AlertDialog(
            onDismissRequest = { pendingSetPrimaryProf = null },
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.add_tr_set_primary_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.add_tr_set_primary_body, targetName),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.add_tr_set_primary_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dialogChangeReason,
                        onValueChange = { dialogChangeReason = it },
                        label = { Text(stringResource(R.string.add_tr_change_reason_opt)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.action_confirm_upper),
                    icon = Icons.Default.Check,
                    onClick = {
                        SoundManager.playClick(context)
                        applyPrimaryKey(targetKey, manual = true)
                        if (dialogChangeReason.isNotBlank()) {
                            professionalChangeReason = dialogChangeReason.trim()
                        }
                        pendingSetPrimaryProf = null
                    }
                )
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { pendingSetPrimaryProf = null }
                )
            }
        )
    }

    val currentTreatmentSnapshot = listOf(
        nombre, description, manualPatientName, selectedPatientId, patientMode.name,
        tipoTratamiento, fechaInicio, fechaFin,
        selectedProfessionalIds.sorted().joinToString(","),
        primaryProfessionalKey,
        primaryProfessionalManuallySet.toString(),
        manualProfessionals.joinToString("|"),
        professionalChangeReason, notas, selectedFamilyId,
        shareWithFamily.toString(), shareNote,
        assignedUids.sorted().joinToString(",")
    ).joinToString("§")
    var initialTreatmentSnapshot by remember(existingTreatment?.treatmentId) { mutableStateOf<String?>(null) }
    LaunchedEffect(initialFormHydrated, existingTreatment?.treatmentId) {
        if (initialFormHydrated && initialTreatmentSnapshot == null) {
            initialTreatmentSnapshot = currentTreatmentSnapshot
        }
    }
    val unsavedGuard = rememberUnsavedChangesGuard(
        hasUnsavedChanges = initialTreatmentSnapshot != null && currentTreatmentSnapshot != initialTreatmentSnapshot,
        onConfirmExit = onBack
    )

    if (showUnlinkPatientDialog) {
        val currentName = selectedPatientObj?.nombre?.ifBlank { linkedPatientFallbackName }
            ?: linkedPatientFallbackName
        AlertDialog(
            onDismissRequest = { showUnlinkPatientDialog = false },
            shape = RoundedCornerShape(18.dp),
            title = { Text(stringResource(R.string.add_tr_unlink_patient_title), fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    stringResource(R.string.add_tr_unlink_patient_body, currentName),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                MedPrimaryButton(
                    text = stringResource(R.string.add_tr_unlink_btn),
                    icon = Icons.Default.LinkOff,
                    onClick = {
                        if (manualPatientName.isBlank()) {
                            manualPatientName = currentName
                        }
                        selectedPatientId = ""
                        patientMode = PatientAssociationMode.MANUAL
                        showUnlinkPatientDialog = false
                    }
                )
            },
            dismissButton = {
                MedTextButton(
                    text = stringResource(R.string.action_cancel),
                    icon = Icons.Default.Close,
                    onClick = { showUnlinkPatientDialog = false }
                )
            }
        )
    }

    if (showFamilySelectorDialog) {
        FamilyShareSelectorDialog(
            families = allUserFamilies,
            familyPermissions = familyPerms,
            currentUid = currentUserId,
            treatment = existingTreatment,
            isNewDraft = existingTreatment == null,
            initiallySelectedFamilyId = selectedFamilyId,
            onDismiss = {
                showFamilySelectorDialog = false
                if (selectedFamilyId.isBlank()) shareWithFamily = false
            },
            onConfirmShare = { family, note, _ ->
                selectedFamilyId = family.familyId
                shareNote = note
                shareWithFamily = true
                assignedUids = emptySet()
                showFamilySelectorDialog = false
            }
        )
    }

    AppBackground(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            stringResource(if (isEditing) R.string.add_tr_title_edit else R.string.add_tr_title_new),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { SoundManager.playClick(context); unsavedGuard.requestExit() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    actions = {
                        ContextualHelpIcon(topic = HelpTopic.TREATMENT_FORM)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background)
                )
            },
            containerColor = Color.Transparent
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
                    label = { Text(stringResource(R.string.add_tr_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 300) description = it },
                    label = { Text(stringResource(R.string.add_tr_desc_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text(stringResource(R.string.add_tr_desc_placeholder)) }
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.add_tr_patient_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            MedStatusBadge(
                                label = stringResource(
                                    if (patientMode == PatientAssociationMode.REGISTERED && resolvedPatient.patientId.isNotBlank()) {
                                        R.string.add_tr_badge_linked
                                    } else {
                                        R.string.add_tr_manual_chip
                                    }
                                ),
                                icon = if (patientMode == PatientAssociationMode.REGISTERED && resolvedPatient.patientId.isNotBlank()) {
                                    Icons.Default.VerifiedUser
                                } else {
                                    Icons.Default.Edit
                                },
                                tone = if (patientMode == PatientAssociationMode.REGISTERED && resolvedPatient.patientId.isNotBlank()) {
                                    MedBadgeTone.SUCCESS
                                } else {
                                    MedBadgeTone.NEUTRAL
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = patientMode == PatientAssociationMode.REGISTERED,
                                onClick = {
                                    patientMode = PatientAssociationMode.REGISTERED
                                    if (selectedPatientId.isBlank()) {
                                        showPatientPicker = true
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                label = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonSearch,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (patientMode == PatientAssociationMode.REGISTERED) {
                                                LocalContentColor.current
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.add_tr_patient_existing), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            )
                            FilterChip(
                                selected = patientMode == PatientAssociationMode.MANUAL,
                                onClick = {
                                    if (patientMode == PatientAssociationMode.REGISTERED &&
                                        manualPatientName.isBlank() &&
                                        resolvedPatient.patientName.isNotBlank()
                                    ) {
                                        manualPatientName = resolvedPatient.patientName
                                    }
                                    patientMode = PatientAssociationMode.MANUAL
                                },
                                modifier = Modifier.weight(1f),
                                label = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (patientMode == PatientAssociationMode.MANUAL) {
                                                LocalContentColor.current
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.add_tr_manual_chip), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            )
                        }

                        if (patientMode == PatientAssociationMode.REGISTERED) {
                            if (selectedPatientId.isNotBlank()) {
                                val displayName = selectedPatientObj?.nombre ?: linkedPatientFallbackName
                                val relLabel = selectedPatientObj?.let { p ->
                                    if (p.parentesco == "Otro" && p.parentescoOtro.isNotBlank()) p.parentescoOtro
                                    else patientRelationshipLabel(p.parentesco)
                                }.orEmpty()
                                val age = selectedPatientObj?.fechaNacimiento?.let { calculateAgeOrNull(it) }
                                val scopeLabel = selectedPatientObj?.let { p ->
                                    if (p.familyId.isBlank()) stringResource(R.string.add_tr_scope_personal)
                                    else stringResource(
                                        R.string.add_tr_scope_family_fmt,
                                        familyNamesMap[p.familyId] ?: stringResource(R.string.add_tr_scope_family_linked)
                                    )
                                } ?: stringResource(R.string.add_tr_scope_registered)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    displayName.ifBlank { stringResource(R.string.add_tr_patient_linked_default) },
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    buildList {
                                                        add(scopeLabel)
                                                        if (relLabel.isNotBlank()) add(relLabel)
                                                        if (age != null) add(context.resources.getQuantityString(R.plurals.add_tr_age_years, age, age))
                                                        if (!selectedPatientObj?.grupoSanguineo.isNullOrBlank()) {
                                                            add(context.getString(R.string.add_tr_blood_group, selectedPatientObj?.grupoSanguineo.orEmpty()))
                                                        }
                                                        if (selectedPatientObj?.archivado == true) add(context.getString(R.string.add_tr_archived_tag))
                                                    }.joinToString(" · "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (!selectedPatientObj?.alergias.isNullOrBlank()) {
                                            Text(
                                                stringResource(R.string.add_tr_allergies_fmt, selectedPatientObj?.alergias.orEmpty()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                        if (!selectedPatientObj?.condicionesMedicas.isNullOrBlank()) {
                                            Text(
                                                stringResource(R.string.add_tr_conditions_fmt, selectedPatientObj?.condicionesMedicas.orEmpty()),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (hasCrossFamilyPatientConflict) {
                                            Text(
                                                stringResource(R.string.add_tr_cross_family_err),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        } else if (isEditing && selectedPatientId != initialLinkedPatientId) {
                                            Text(
                                                stringResource(R.string.add_tr_relink_note),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            TextButton(
                                                onClick = { showPatientPicker = !showPatientPicker },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                ActionButtonLabel(
                                                    text = stringResource(if (showPatientPicker) R.string.add_tr_hide_list else R.string.add_tr_change_btn),
                                                    icon = Icons.Default.SwapHoriz,
                                                    iconSize = 15.dp,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    if (isEditing && initialLinkedPatientId.isNotBlank()) {
                                                        showUnlinkPatientDialog = true
                                                    } else {
                                                        if (manualPatientName.isBlank()) {
                                                            manualPatientName = displayName
                                                        }
                                                        selectedPatientId = ""
                                                        patientMode = PatientAssociationMode.MANUAL
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                ActionButtonLabel(
                                                    text = stringResource(R.string.add_tr_unlink_btn),
                                                    icon = Icons.Default.LinkOff,
                                                    iconSize = 15.dp,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (selectedPatientId.isBlank() || showPatientPicker) {
                                if (eligiblePatients.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                stringResource(R.string.add_tr_no_patients_scope),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            MedTextButton(
                                                text = stringResource(R.string.add_tr_enter_manual_btn),
                                                icon = Icons.Default.Edit,
                                                onClick = { patientMode = PatientAssociationMode.MANUAL }
                                            )
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = patientSearchQuery,
                                        onValueChange = { patientSearchQuery = it },
                                        placeholder = { Text(stringResource(R.string.add_tr_search_patient_ph)) },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            if (patientSearchQuery.isNotBlank()) {
                                                IconButton(onClick = { patientSearchQuery = "" }) {
                                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear_search), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    val visibleMatches = filteredPatients.take(8)
                                    if (visibleMatches.isEmpty()) {
                                        Text(
                                            stringResource(R.string.add_tr_no_patient_match, patientSearchQuery),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            visibleMatches.forEach { p ->
                                                val isSelected = selectedPatientId == p.patientId
                                                val rel = if (p.parentesco == "Otro" && p.parentescoOtro.isNotBlank()) p.parentescoOtro
                                                else patientRelationshipLabel(p.parentesco)
                                                val age = calculateAgeOrNull(p.fechaNacimiento)
                                                val scopeLbl = if (p.familyId.isBlank()) stringResource(R.string.add_tr_scope_personal)
                                                else familyNamesMap[p.familyId] ?: stringResource(R.string.add_tr_scope_family)
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surface
                                                    },
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            selectedPatientId = p.patientId
                                                            linkedPatientFallbackName = p.nombre
                                                            showPatientPicker = false
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isSelected) Icons.Default.VerifiedUser else Icons.Default.Person,
                                                            contentDescription = null,
                                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                        Column(Modifier.weight(1f)) {
                                                            Text(
                                                                p.nombre,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                buildList {
                                                                    add(scopeLbl)
                                                                    if (rel.isNotBlank()) add(rel)
                                                                    if (age != null) add(context.resources.getQuantityString(R.plurals.add_tr_age_years, age, age))
                                                                    if (p.grupoSanguineo.isNotBlank()) add(p.grupoSanguineo)
                                                                    if (p.archivado) add(context.getString(R.string.add_tr_archived_tag))
                                                                }.joinToString(" · "),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        if (isSelected) {
                                                            Icon(
                                                                Icons.Default.Check,
                                                                contentDescription = stringResource(R.string.add_tr_selected_cd),
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (filteredPatients.size > visibleMatches.size) {
                                                Text(
                                                    stringResource(R.string.add_tr_showing_n_of_m, visibleMatches.size, filteredPatients.size),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = manualPatientName,
                                onValueChange = { manualPatientName = it },
                                label = { Text(stringResource(R.string.add_tr_patient_name_req)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isEditing && initialLinkedPatientId.isNotBlank()) {
                                        R.string.add_tr_manual_unlink_note
                                    } else {
                                        R.string.add_tr_manual_no_record_note
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.add_tr_type_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                val treatmentTypeKeys = listOf(
                    "Dosis fija",
                    "Dosis progresiva",
                    "Dosis intermitente",
                    "Por fases",
                    "Calendario personalizado",
                    "Según necesidad (PRN)"
                )
                treatmentTypeKeys.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { typeKey ->
                            FilterChip(
                                selected = tipoTratamiento == typeKey,
                                onClick = { tipoTratamiento = typeKey },
                                label = { Text(stringResource(treatmentTypeLabelRes(typeKey)), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(treatmentTypeDescRes(tipoTratamiento)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                com.feliz.medfamilia.ui.components.MedDateSelectorField(
                    label = stringResource(R.string.add_tr_start_date_req),
                    isoDate = fechaInicio,
                    onDateSelected = { newStart ->
                        fechaInicio = newStart
                        if (fechaFin.isNotBlank() && fechaFin < newStart) {
                            fechaFin = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!existingFinalized) {
                    com.feliz.medfamilia.ui.components.MedDateSelectorField(
                        label = stringResource(R.string.add_tr_end_date_opt),
                        isoDate = fechaFin,
                        onDateSelected = { fechaFin = it },
                        minIsoDate = fechaInicio.takeIf { it.isNotBlank() },
                        allowClear = true,
                        placeholder = stringResource(R.string.add_tr_no_end_date_ph),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val parsedStart = com.feliz.medfamilia.util.TreatmentTimeCalculator.parseDate(fechaInicio)
                    if (parsedStart != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.add_tr_quick_duration_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(1, 3, 7, 14, 0).forEach { days ->
                                    val candidateEnd = if (days > 0) parsedStart.plusDays((days - 1).toLong()).toString() else ""
                                    val chipLabel = if (days > 0) pluralStringResource(R.plurals.add_tr_days_chip, days, days)
                                    else stringResource(R.string.add_tr_duration_continuous)
                                    FilterChip(
                                        selected = fechaFin.trim() == candidateEnd,
                                        onClick = { fechaFin = candidateEnd },
                                        modifier = Modifier.heightIn(min = 32.dp),
                                        label = {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.add_tr_end_date_progress_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = MedIcons.MedicalServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.add_tr_profs_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            val totalAssociatedProfessionals = selectedProfessionalIds.size + manualProfessionals.size
                            if (totalAssociatedProfessionals > 0) {
                                CircularCounterBadge(
                                    count = totalAssociatedProfessionals,
                                    tone = CounterBadgeTone.PRIMARY,
                                    size = CounterBadgeSize.COMPACT
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.add_tr_profs_section_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val effectivePrimaryKeyForDisplay = primaryProfessionalKey.ifBlank {
                            oldestRemainingProfessionalKey(selectedProfessionalIds, manualProfessionals, professionalAssociatedAtByKey)
                        }
                        val orderedEntries = remember(
                            resolvedProfessionals.found,
                            resolvedProfessionals.missingIds,
                            unresolvedFallbackNames,
                            manualProfessionals,
                            effectivePrimaryKeyForDisplay,
                            professionalAssociatedAtByKey,
                            existingTreatment?.professionalAssignments
                        ) {
                            data class ProfUiEntry(
                                val key: String,
                                val slotKey: String,
                                val displayName: String,
                                val associatedAt: Long,
                                val isPrimary: Boolean,
                                val doctor: DoctorContact? = null,
                                val isManual: Boolean = false
                            )
                            val missingSubtitleMap = mutableListOf<ProfUiEntry>()
                            resolvedProfessionals.found.forEach { doc ->
                                val k = TreatmentProfessionalHelper.assignmentKey(doc.doctorId, "")
                                missingSubtitleMap += ProfUiEntry(
                                    key = k,
                                    slotKey = "dir:${doc.doctorId}",
                                    displayName = doc.fullName,
                                    associatedAt = professionalAssociatedAtByKey[k] ?: 0L,
                                    isPrimary = k == effectivePrimaryKeyForDisplay,
                                    doctor = doc
                                )
                            }
                            resolvedProfessionals.missingIds.forEachIndexed { idx, missingId ->
                                val k = TreatmentProfessionalHelper.assignmentKey(missingId, "")
                                val existingSnapName = existingTreatment?.professionalAssignments
                                    ?.firstOrNull { it.active && it.doctorId == missingId }
                                    ?.displayName
                                val fallbackName = existingSnapName?.takeIf { it.isNotBlank() }
                                    ?: if (unresolvedFallbackNames.size == resolvedProfessionals.missingIds.size) {
                                        unresolvedFallbackNames[idx]
                                    } else {
                                        unresolvedFallbackNames.getOrNull(idx)
                                            ?: if (idx == 0 && unresolvedFallbackNames.isNotEmpty()) unresolvedFallbackNames.joinToString(", ")
                                            else context.getString(R.string.add_tr_prof_unavailable)
                                    }
                                missingSubtitleMap += ProfUiEntry(
                                    key = k,
                                    slotKey = "dir:$missingId",
                                    displayName = fallbackName,
                                    associatedAt = professionalAssociatedAtByKey[k] ?: 0L,
                                    isPrimary = k == effectivePrimaryKeyForDisplay
                                )
                            }
                            manualProfessionals.forEachIndexed { idx, manualName ->
                                val k = TreatmentProfessionalHelper.assignmentKey("", manualName)
                                missingSubtitleMap += ProfUiEntry(
                                    key = k,
                                    slotKey = "man:$idx",
                                    displayName = manualName,
                                    associatedAt = professionalAssociatedAtByKey[k] ?: 0L,
                                    isPrimary = k == effectivePrimaryKeyForDisplay,
                                    isManual = true
                                )
                            }
                            val finalEntries = if (missingSubtitleMap.isNotEmpty() && missingSubtitleMap.none { it.isPrimary }) {
                                val oldestIdx = missingSubtitleMap.withIndex()
                                    .minByOrNull { it.value.associatedAt.takeIf { ts -> ts > 0L } ?: Long.MAX_VALUE }
                                    ?.index ?: 0
                                missingSubtitleMap.mapIndexed { idx, item -> item.copy(isPrimary = idx == oldestIdx) }
                            } else missingSubtitleMap
                            finalEntries.sortedWith(
                                compareByDescending<ProfUiEntry> { it.isPrimary }
                                    .thenBy { it.associatedAt.takeIf { ts -> ts > 0L } ?: Long.MAX_VALUE }
                                    .thenBy { it.displayName.lowercase() }
                            )
                        }

                        orderedEntries.forEach { entry ->
                            val roleLabel = stringResource(if (entry.isPrimary) R.string.add_tr_role_primary else R.string.add_tr_role_collaborator)
                            val onSetPrimaryClick: (() -> Unit)? = if (!existingFinalized && !entry.isPrimary) {
                                {
                                    SoundManager.playClick(context)
                                    dialogChangeReason = professionalChangeReason
                                    pendingSetPrimaryProf = entry.key to entry.displayName
                                }
                            } else null
                            val onReplaceClick: (() -> Unit)? = if (!existingFinalized) {
                                {
                                    SoundManager.playClick(context)
                                    dialogChangeReason = professionalChangeReason
                                    replaceManualDraft = entry.displayName
                                    replaceUseDirectory = !entry.isManual && directoryDoctors.any {
                                        val dirId = entry.doctor?.doctorId ?: entry.slotKey.removePrefix("dir:")
                                        it.doctorId != dirId && it.doctorId !in selectedProfessionalIds
                                    }
                                    replaceTargetInfo = entry.slotKey to entry.displayName
                                }
                            } else null
                            val onRemoveClick: (() -> Unit)? = if (!existingFinalized) {
                                {
                                    SoundManager.playClick(context)
                                    dialogChangeReason = professionalChangeReason
                                    pendingRemoveProf = entry.slotKey to entry.displayName
                                }
                            } else null

                            if (entry.doctor != null) {
                                TreatmentProfessionalCard(
                                    doctor = entry.doctor,
                                    showContact = true,
                                    roleBadge = roleLabel,
                                    isPrimary = entry.isPrimary,
                                    associatedAtMillis = entry.associatedAt,
                                    onSetPrimary = onSetPrimaryClick,
                                    onReplace = onReplaceClick,
                                    onRemoveAssociation = onRemoveClick
                                )
                            } else {
                                UnavailableProfessionalCard(
                                    displayName = entry.displayName,
                                    subtitle = stringResource(
                                        if (entry.isManual) R.string.add_tr_prof_manual_sub
                                        else R.string.add_tr_prof_unavail_sub
                                    ),
                                    roleBadge = roleLabel,
                                    isPrimary = entry.isPrimary,
                                    associatedAtMillis = entry.associatedAt,
                                    onSetPrimary = onSetPrimaryClick,
                                    onReplace = onReplaceClick,
                                    onRemoveAssociation = onRemoveClick
                                )
                            }
                        }

                        if (existingTreatment != null && !existingFinalized) {
                            OutlinedTextField(
                                value = professionalChangeReason,
                                onValueChange = { professionalChangeReason = it },
                                label = { Text(stringResource(R.string.add_tr_prof_reason_label)) },
                                placeholder = { Text(stringResource(R.string.add_tr_prof_reason_ph)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        if (!doctorsLoading && directoryDoctors.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.add_tr_empty_dir_msg),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    MedOutlinedButton(
                                        text = stringResource(R.string.add_tr_open_dir_btn),
                                        icon = MedIcons.OpenExternal,
                                        enabled = !existingFinalized,
                                        onClick = {
                                            SoundManager.playClick(context)
                                            onOpenMedicalDirectory()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        } else {
                            MedOutlinedButton(
                                text = stringResource(
                                    if (selectedProfessionalIds.isEmpty()) R.string.add_tr_select_dir_btn
                                    else R.string.add_tr_manage_profs_btn
                                ),
                                icon = MedIcons.Search,
                                enabled = !existingFinalized,
                                isLoading = doctorsLoading,
                                onClick = {
                                    SoundManager.playClick(context)
                                    showProfessionalsSelector = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!showManualProfessionalField) {
                            MedTextButton(
                                text = stringResource(R.string.add_tr_add_prof_manual_btn),
                                icon = MedIcons.Edit,
                                enabled = !existingFinalized,
                                onClick = { showManualProfessionalField = true }
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = manualProfessionalInput,
                                    onValueChange = { manualProfessionalInput = it },
                                    placeholder = { Text(stringResource(R.string.add_tr_add_prof_manual_ph), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp, max = 56.dp),
                                    singleLine = true,
                                    maxLines = 1,
                                    enabled = !existingFinalized,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                FilledTonalButton(
                                    enabled = !existingFinalized && manualProfessionalInput.trim().isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    onClick = {
                                        val clean = manualProfessionalInput.trim()
                                        val lower = clean.lowercase()
                                        val dupDir = selectedProfessionalIds.any {
                                            doctorsById[it]?.fullName?.trim()?.lowercase() == lower
                                        }
                                        val dupMan = manualProfessionals.any { it.trim().lowercase() == lower }
                                        if (dupDir || dupMan) {
                                            Toast.makeText(context, context.getString(R.string.add_tr_prof_already_linked), Toast.LENGTH_SHORT).show()
                                        } else {
                                            val k = TreatmentProfessionalHelper.assignmentKey("", clean)
                                            val nextAssoc = professionalAssociatedAtByKey.toMutableMap()
                                            if (!nextAssoc.containsKey(k)) nextAssoc[k] = System.currentTimeMillis()
                                            professionalAssociatedAtByKey = nextAssoc
                                            manualProfessionals = manualProfessionals + clean
                                            if (primaryProfessionalKey.isBlank()) {
                                                applyPrimaryKey(k, manual = false)
                                            }
                                            manualProfessionalInput = ""
                                        }
                                    }
                                ) {
                                    ActionButtonLabel(stringResource(R.string.add_tr_add_btn), Icons.Default.Add, iconSize = 16.dp, spacing = 4.dp)
                                }
                            }
                        }
                    }
                }

                val currentEstado = existingTreatment?.estado?.ifBlank { "Activo" } ?: "Activo"
                val (statusTone, statusIcon) = com.feliz.medfamilia.ui.components.treatmentStatusBadgeSpec(currentEstado)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MedTheme.colors.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.add_tr_status_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            MedStatusBadge(
                                label = AppLocaleManager.localizedStatusLabel(context, currentEstado),
                                icon = statusIcon,
                                tone = statusTone
                            )
                        }
                        Text(
                            text = stringResource(R.string.add_tr_status_section_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = notas,
                    onValueChange = { notas = it },
                    label = { Text(stringResource(R.string.add_tr_notes_label)) },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    shape = RoundedCornerShape(12.dp)
                )

                if (hasFamily) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.add_tr_link_family_title), fontWeight = FontWeight.Medium)
                                    Text(
                                        stringResource(R.string.add_tr_link_family_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = shareWithFamily,
                                    onCheckedChange = { enabled ->
                                        if (enabled) {
                                            showFamilySelectorDialog = true
                                        } else {
                                            shareWithFamily = false
                                            shareNote = ""
                                            assignedUids = emptySet()
                                        }
                                    },
                                    enabled = existingTreatment == null
                                )
                            }
                            val selectedFamilyObj = eligibleFamilies.firstOrNull { it.familyId == selectedFamilyId }
                            if (shareWithFamily && selectedFamilyObj != null && existingTreatment == null) {
                                val shareDecision = TreatmentSharePolicy.evaluateShareEligibility(
                                    treatment = null,
                                    targetFamily = selectedFamilyObj,
                                    permCtx = familyPerms[selectedFamilyObj.familyId],
                                    uid = currentUserId,
                                    isNewDraft = true
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(Modifier.weight(1f)) {
                                            Text(selectedFamilyObj.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                stringResource(
                                                    if (shareDecision == TreatmentShareDecision.REQUIRES_APPROVAL) {
                                                        R.string.add_tr_share_req_approval
                                                    } else {
                                                        R.string.add_tr_share_auto_link
                                                    }
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { showFamilySelectorDialog = true }) {
                                            ActionButtonLabel(stringResource(R.string.add_tr_change_btn), Icons.Default.SwapHoriz, iconSize = 16.dp)
                                        }
                                    }
                                }
                            } else if (!shareWithFamily && existingTreatment == null) {
                                TextButton(onClick = { showFamilySelectorDialog = true }) {
                                    Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.add_tr_select_family_share))
                                }
                            }
                            if (shareWithFamily && canAssignInSelected && familyMembers.isNotEmpty()) {
                                Text(
                                    stringResource(R.string.add_tr_assign_members_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val defaultMemberLbl = stringResource(R.string.add_tr_member_default)
                                familyMembers.forEach { m ->
                                    val mName = familyMemberNames[m.uid] ?: defaultMemberLbl
                                    val selected = m.uid in assignedUids
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            assignedUids = if (selected) assignedUids - m.uid else assignedUids + m.uid
                                        },
                                        label = { Text(mName) }
                                    )
                                }
                            }
                        }
                    }
                    if (existingTreatment != null) {
                        Text(
                            stringResource(
                                if (existingTreatment.familyId.isNotBlank()) R.string.add_tr_existing_shared_hint
                                else R.string.add_tr_existing_personal_hint
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (existingFinalized) {
                    Text(
                        stringResource(R.string.add_tr_finalized_err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                MedPrimaryButton(
                    text = stringResource(R.string.add_tr_save_btn),
                    icon = MedIcons.Save,
                    enabled = !existingFinalized && nombre.isNotBlank() &&
                        canSavePatient && fechaInicio.isNotBlank(),
                    onClick = {
                        SoundManager.playClick(context)
                        scope.launch {
                            val selectedFamilyObj = if (shareWithFamily) eligibleFamilies.firstOrNull { it.familyId == selectedFamilyId } else null
                            val resolvedUid = currentUserId.ifBlank { repository.getCurrentUserId() ?: "" }
                            val shareDecision = selectedFamilyObj?.let { fam ->
                                TreatmentSharePolicy.evaluateShareEligibility(
                                    treatment = existingTreatment,
                                    targetFamily = fam,
                                    permCtx = familyPerms[fam.familyId],
                                    uid = resolvedUid,
                                    isNewDraft = existingTreatment == null
                                )
                            }
                            val directFamilyId = if (selectedFamilyObj != null && shareDecision == TreatmentShareDecision.AUTO_SHARE) {
                                selectedFamilyObj.familyId
                            } else {
                                existingTreatment?.familyId ?: ""
                            }
                            val normalizedProfIds = TreatmentProfessionalHelper.normalizeIds(selectedProfessionalIds)
                            val resolvedProfsForSave = TreatmentProfessionalHelper.resolveAssociations(
                                normalizedProfIds,
                                doctorsById
                            )
                            val fallbacksForSave = if (resolvedProfsForSave.missingIds.isEmpty()) {
                                emptyList()
                            } else {
                                TreatmentProfessionalHelper.extractUnresolvedFallbackNames(
                                    responsibleSummary = legacyLinkedProfessionalSummary,
                                    resolvedDoctors = resolvedProfsForSave.found,
                                    allKnownDoctors = directoryDoctors
                                )
                            }
                            val pendingManualTrimmed = manualProfessionalInput.trim()
                            val combinedManualList = (manualProfessionals + listOfNotNull(pendingManualTrimmed.takeIf { it.isNotBlank() }))
                                .distinctBy { it.lowercase() }
                            val dirNamesLower = resolvedProfsForSave.found.map { it.fullName.trim().lowercase() }.toSet()
                            val dedupManualList = combinedManualList.filterNot { it.trim().lowercase() in dirNamesLower }
                            val responsibleSummaryToSave = TreatmentProfessionalHelper.buildResponsibleSummary(
                                selectedDoctors = resolvedProfsForSave.found,
                                unresolvedFallbackNames = fallbacksForSave,
                                manualText = dedupManualList.joinToString(", ")
                            )
                            val effectivePrimaryKeyToSave = primaryProfessionalKey.ifBlank {
                                oldestRemainingProfessionalKey(normalizedProfIds, dedupManualList, professionalAssociatedAtByKey)
                            }
                            val directorySelections = normalizedProfIds.mapIndexed { idx, id ->
                                val doc = doctorsById[id]
                                val snap = existingTreatment?.professionalAssignments?.firstOrNull { it.doctorId == id && it.displayName.isNotBlank() }
                                val fallbackLabel = doc?.fullName
                                    ?: snap?.displayName
                                    ?: fallbacksForSave.getOrNull(idx)
                                    ?: context.getString(R.string.add_tr_prof_unavailable)
                                val k = TreatmentProfessionalHelper.assignmentKey(id, "")
                                val role = if (k == effectivePrimaryKeyToSave) {
                                    TreatmentProfessionalHelper.ROLE_RESPONSIBLE
                                } else {
                                    TreatmentProfessionalHelper.ROLE_COLLABORATOR
                                }
                                com.feliz.medfamilia.util.ProfessionalSelectionInput(
                                    doctorId = id,
                                    displayName = fallbackLabel,
                                    specialty = doc?.let { TreatmentProfessionalHelper.formatSpecialty(it) } ?: snap?.specialty.orEmpty(),
                                    role = role,
                                    associatedAt = professionalAssociatedAtByKey[k] ?: 0L
                                )
                            }
                            val manualSelections = dedupManualList.map { nm ->
                                val k = TreatmentProfessionalHelper.assignmentKey("", nm)
                                com.feliz.medfamilia.util.ProfessionalSelectionInput(
                                    doctorId = "",
                                    displayName = nm,
                                    role = if (k == effectivePrimaryKeyToSave) {
                                        TreatmentProfessionalHelper.ROLE_RESPONSIBLE
                                    } else {
                                        TreatmentProfessionalHelper.ROLE_COLLABORATOR
                                    },
                                    associatedAt = professionalAssociatedAtByKey[k] ?: 0L
                                )
                            }
                            val nextSelections = directorySelections + manualSelections
                            val existingHistory = existingTreatment?.let {
                                TreatmentProfessionalHelper.hydrateAssignments(it, doctorsById)
                            }.orEmpty()
                            val policyResult = TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
                                existingAssignments = existingHistory,
                                nextSelections = nextSelections,
                                actorUid = resolvedUid,
                                actorName = "",
                                reason = professionalChangeReason.trim(),
                                manualPrimaryOverride = primaryProfessionalManuallySet,
                                previousManualOverride = existingTreatment?.primaryProfessionalManuallySet ?: false
                            )
                            val updatedAssignments = policyResult.assignments
                            val projectedProfs = TreatmentProfessionalHelper.projectLegacyFields(updatedAssignments)
                            val assignedNamesList = assignedUids.mapNotNull { familyMemberNames[it] }
                            val treatment = (existingTreatment ?: Treatment(
                                treatmentId = UUID.randomUUID().toString()
                            )).copy(
                                familyId = directFamilyId,
                                // El creador conserva siempre el acceso privado y la propiedad.
                                userId = existingTreatment?.userId?.ifBlank { resolvedUid } ?: resolvedUid,
                                createdBy = existingTreatment?.createdBy ?: "",
                                ownerId = existingTreatment?.ownerId ?: "",
                                patientId = resolvedPatient.patientId,
                                patientName = resolvedPatient.patientName,
                                tipoTratamiento = tipoTratamiento,
                                nombre = nombre.trim(),
                                description = description.trim(),
                                assignedMemberUids = if (directFamilyId.isNotBlank()) assignedUids.toList() else emptyList(),
                                assignedMemberNames = if (directFamilyId.isNotBlank()) assignedNamesList else emptyList(),
                                fechaInicio = fechaInicio.trim(),
                                fechaFin = fechaFin.trim(),
                                responsibleProfessional = projectedProfs.responsibleSummary.ifBlank { responsibleSummaryToSave },
                                professionalIds = projectedProfs.activeDoctorIds,
                                primaryProfessionalId = projectedProfs.primaryDoctorId,
                                primaryProfessionalManuallySet = policyResult.primaryProfessionalManuallySet,
                                professionalAssignments = updatedAssignments,
                                estado = existingTreatment?.estado ?: "Activo",
                                notas = notas.trim()
                            )
                            val requestTargetFamily = if (
                                existingTreatment == null &&
                                selectedFamilyObj != null &&
                                shareDecision == TreatmentShareDecision.REQUIRES_APPROVAL
                            ) selectedFamilyObj else null
                            unsavedGuard.markSaved()
                            if (onSaveWithShare != null) {
                                onSaveWithShare(treatment, requestTargetFamily, shareNote)
                            } else {
                                onSave(treatment)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
