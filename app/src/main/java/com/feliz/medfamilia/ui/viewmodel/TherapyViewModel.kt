package com.feliz.medfamilia.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.feliz.medfamilia.data.model.DoctorContact
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.HealthFacilityContact
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionReversion
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyShareRequest
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.WorkLocationLink
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import com.feliz.medfamilia.R
import com.feliz.medfamilia.util.AppLocaleManager
import com.feliz.medfamilia.util.CatalogSortOption
import com.feliz.medfamilia.util.CatalogViewMode
import com.feliz.medfamilia.util.ExportFormat
import com.feliz.medfamilia.util.GeneratedReportResult
import com.feliz.medfamilia.util.IntegratedCalendarEvent
import com.feliz.medfamilia.util.ListOrganizationEngine
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.ReportDataAggregator
import com.feliz.medfamilia.util.ReportExporter
import com.feliz.medfamilia.util.ReportPeriodCalculator
import com.feliz.medfamilia.util.ReportShareHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.TherapyDisplayItem
import com.feliz.medfamilia.util.TherapyEngine
import com.feliz.medfamilia.util.TherapyFilterState
import com.feliz.medfamilia.util.TherapyFinancialSummary
import com.feliz.medfamilia.util.TherapyProgressSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class TherapyUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val currentUid: String = "",
    val currentUserName: String = "",
    val defaultFamilyId: String = "",
    val therapies: List<Therapy> = emptyList(),
    val archivedTherapies: List<Therapy> = emptyList(),
    val allTherapyDisplayItems: List<TherapyDisplayItem> = emptyList(),
    val filteredTherapies: List<TherapyDisplayItem> = emptyList(),
    val viewMode: CatalogViewMode = ListOrganizationEngine.parseViewMode(SettingsManager.getTherapyViewMode()),
    val sortOption: CatalogSortOption = ListOrganizationEngine.parseSortOption(SettingsManager.getTherapySortOption()),
    val filterState: TherapyFilterState = TherapyFilterState(),
    val visibleCount: Int = 30,
    val sessionsByTherapy: Map<String, List<TherapySession>> = emptyMap(),
    val paymentsByTherapy: Map<String, List<TherapyPayment>> = emptyMap(),
    val allSessions: List<TherapySession> = emptyList(),
    val appointments: List<MedicalAppointment> = emptyList(),
    val integratedCalendarEvents: List<IntegratedCalendarEvent> = emptyList(),
    val patients: List<Patient> = emptyList(),
    val families: List<Family> = emptyList(),
    val familyPermissionsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
    val directoryDoctors: List<DoctorContact> = emptyList(),
    val directoryFacilities: List<HealthFacilityContact> = emptyList(),
    val pendingShareRequests: List<TherapyShareRequest> = emptyList(),
    val currentTherapy: Therapy? = null,
    val currentSessions: List<TherapySession> = emptyList(),
    val currentPayments: List<TherapyPayment> = emptyList(),
    val currentReversions: List<TherapySessionReversion> = emptyList(),
    val currentProgress: TherapyProgressSummary? = null,
    val currentFinancials: TherapyFinancialSummary? = null,
    val currentReport: GeneratedReportResult? = null,
    val reportProgress: Float? = null,
    val reportProgressMsg: String = "",
    val completedTherapyCelebration: Therapy? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    private fun effectiveCtxForFamily(familyId: String): EffectiveFamilyPermissionContext? =
        if (familyId.isBlank()) null else familyPermissionsMap[familyId]

    fun effectiveCtxForTherapy(therapy: Therapy?): EffectiveFamilyPermissionContext? {
        if (therapy == null) return null
        if (therapy.familyId.isBlank() && therapy.sharedWithFamilyIds.isEmpty()) return null
        return familyPermissionsMap[therapy.familyId]
            ?: therapy.sharedWithFamilyIds.firstNotNullOfOrNull { familyPermissionsMap[it] }
    }

    private fun checkPerm(familyId: String, check: (FamilyPermissions) -> Boolean): Boolean {
        if (familyId.isBlank()) return true
        val ctx = effectiveCtxForFamily(familyId) ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && check(ctx.permissions))
    }

    private fun checkTherapyPerm(therapy: Therapy?, check: (FamilyPermissions) -> Boolean): Boolean {
        if (therapy == null) return false
        if (therapy.familyId.isBlank() && therapy.sharedWithFamilyIds.isEmpty()) return true
        val ctx = effectiveCtxForTherapy(therapy) ?: return false
        return ctx.isPrimaryAdmin || (!ctx.isSuspended && check(ctx.permissions))
    }

    fun canCreateInFamily(familyId: String): Boolean = checkPerm(familyId) { it.therapyCreate }
    fun canEdit(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyEdit }
    fun canDelete(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyDelete }
    fun canSchedule(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyScheduleSessions }
    fun canMarkCompleted(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyMarkCompleted }
    fun canMarkNotCompleted(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyMarkNotCompleted }
    fun canRevertSession(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyRevertSession }
    fun canViewCosts(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyViewCosts }
    fun canManagePayments(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyManagePayments }
    fun canGenerateReports(therapy: Therapy?): Boolean = checkTherapyPerm(therapy) { it.therapyGenerateReports }
}

class TherapyViewModel(private val appContext: Context) : ViewModel() {

    private val coreRepo = FirebaseRepository()
    private val therapyRepo = TherapyRepository(coreRepo)

    private val _uiState = MutableStateFlow(TherapyUiState())
    val uiState: StateFlow<TherapyUiState> = _uiState

    private fun lctx(): Context = AppLocaleManager.localizedContext(appContext)
    private fun str(id: Int, vararg args: Any): String = lctx().getString(id, *args)

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun setViewMode(mode: CatalogViewMode) {
        SettingsManager.setTherapyViewMode(mode.name)
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setSortOption(option: CatalogSortOption) {
        SettingsManager.setTherapySortOption(option.name)
        _uiState.update { state ->
            state.copy(
                sortOption = option,
                filteredTherapies = ListOrganizationEngine.filterAndSortTherapies(
                    state.allTherapyDisplayItems,
                    state.filterState,
                    option
                )
            )
        }
    }

    fun updateFilter(filter: TherapyFilterState) {
        _uiState.update { state ->
            state.copy(
                filterState = filter,
                visibleCount = 30,
                filteredTherapies = ListOrganizationEngine.filterAndSortTherapies(
                    state.allTherapyDisplayItems,
                    filter,
                    state.sortOption
                )
            )
        }
    }

    fun clearFilters() {
        updateFilter(TherapyFilterState())
    }

    fun loadMoreTherapies(step: Int = 30) {
        _uiState.update { state ->
            state.copy(visibleCount = (state.visibleCount + step).coerceAtMost(state.filteredTherapies.size.coerceAtLeast(step)))
        }
    }

    fun dismissCompletionCelebration() {
        _uiState.update { it.copy(completedTherapyCelebration = null) }
    }

    fun loadOverview() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val payload = withContext(Dispatchers.IO) {
                    withTimeout(30_000L) {
                        val uid = coreRepo.getCurrentUserId()
                            ?: throw IllegalStateException(str(R.string.vm_err_unauthenticated))
                        val user = coreRepo.getUser(uid)
                        val userName = coreRepo.getUserName(uid).ifBlank { user?.nombre ?: str(R.string.vm_user_fallback) }
                        val defaultFamId = user?.familyId.orEmpty()
                        val permsMap = coreRepo.getAllMyFamilyPermissions()
                        val families = runCatching { coreRepo.getUserFamilies() }.getOrDefault(emptyList())
                        val patients = runCatching { coreRepo.getPatients().filter { !it.archivado } }
                            .getOrDefault(emptyList())
                        val doctors = runCatching { coreRepo.getDoctors() }.getOrDefault(emptyList())
                        val facilities = runCatching { coreRepo.getFacilities() }.getOrDefault(emptyList())
                        val allTherapies = therapyRepo.getAccessibleTherapies(includeArchived = true)
                        val activeList = allTherapies.filter { !it.archived }
                        val archivedList = allTherapies.filter { it.archived }
                        val sessions = therapyRepo.getAllAccessibleSessionsPaged(allTherapies)
                        val payments = therapyRepo.getPaymentsForTherapiesPaged(allTherapies)
                        val appointments = runCatching { coreRepo.getAppointments() }.getOrDefault(emptyList())
                        val adminFamilyIds = families.mapNotNull { f ->
                            val ctx = permsMap[f.familyId]
                            if (ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && (ctx.permissions.therapyCreate || ctx.permissions.familyManagePermissions)))) {
                                f.familyId
                            } else null
                        }
                        val shareRequests = therapyRepo.getPendingShareRequestsForFamilies(adminFamilyIds)
                        val byTherapy = sessions.groupBy { it.therapyId }
                        val payByTherapy = payments.groupBy { it.therapyId }
                        val patNamesById = patients.associate { it.patientId to it.nombre }
                        val therapiesById = activeList.associateBy { it.therapyId }
                        val calendarEvents = TherapyEngine.buildIntegratedCalendarEvents(
                            sessions = sessions,
                            appointments = appointments,
                            therapiesById = therapiesById,
                            patientsById = patNamesById
                        )

                        runCatching {
                            NotificationHelper.syncTherapyReminders(appContext, activeList, sessions)
                        }

                        OverviewBundle(
                            uid = uid,
                            userName = userName,
                            defaultFamilyId = defaultFamId,
                            therapies = activeList,
                            archivedTherapies = archivedList,
                            sessionsByTherapy = byTherapy,
                            paymentsByTherapy = payByTherapy,
                            allSessions = sessions,
                            appointments = appointments,
                            calendarEvents = calendarEvents,
                            patients = patients,
                            families = families,
                            permsMap = permsMap,
                            doctors = doctors,
                            facilities = facilities,
                            shareRequests = shareRequests
                        )
                    }
                }
                _uiState.update { state ->
                    val combinedDisplayItems = (payload.therapies + payload.archivedTherapies).map { th ->
                        val thSessions = payload.sessionsByTherapy[th.therapyId].orEmpty()
                        val thPayments = payload.paymentsByTherapy[th.therapyId].orEmpty()
                        val progress = TherapyEngine.calculateProgress(th, thSessions)
                        val financials = TherapyEngine.calculateFinancials(th, thSessions, thPayments)
                        val canCosts = state.copy(familyPermissionsMap = payload.permsMap).canViewCosts(th)
                        val nextSess = progress.nextSession
                        val nextKey = nextSess?.let { "${it.scheduledDate} ${it.startTime}" }.orEmpty()
                        val nextLbl = nextSess?.let { str(R.string.vm_th_next_fmt, com.feliz.medfamilia.util.DateTimeUtils.formatDateDisplay(it.scheduledDate), it.startTime) }.orEmpty()
                        val lastSess = thSessions
                            .filter { TherapyEngine.parseSessionStatus(it.status) !in setOf(TherapySessionStatus.PENDING, TherapySessionStatus.RESCHEDULED) }
                            .maxWithOrNull(compareBy({ it.completedDate.ifBlank { it.scheduledDate } }, { it.completedTime.ifBlank { it.startTime } }))
                        val lastKey = lastSess?.let { "${it.completedDate.ifBlank { it.scheduledDate }} ${it.completedTime.ifBlank { it.startTime }}" }
                            ?: th.startDate

                        TherapyDisplayItem(
                            therapy = th,
                            progress = progress,
                            financials = financials,
                            sessions = thSessions,
                            canViewCosts = canCosts,
                            nextActivitySortKey = nextKey,
                            nextActivityLabel = nextLbl,
                            lastActivitySortKey = lastKey
                        )
                    }
                    state.copy(
                        isLoading = false,
                        currentUid = payload.uid,
                        currentUserName = payload.userName,
                        defaultFamilyId = payload.defaultFamilyId,
                        therapies = payload.therapies,
                        archivedTherapies = payload.archivedTherapies,
                        allTherapyDisplayItems = combinedDisplayItems,
                        filteredTherapies = ListOrganizationEngine.filterAndSortTherapies(
                            combinedDisplayItems,
                            state.filterState,
                            state.sortOption
                        ),
                        sessionsByTherapy = payload.sessionsByTherapy,
                        paymentsByTherapy = payload.paymentsByTherapy,
                        allSessions = payload.allSessions,
                        appointments = payload.appointments,
                        integratedCalendarEvents = payload.calendarEvents,
                        patients = payload.patients,
                        families = payload.families,
                        familyPermissionsMap = payload.permsMap,
                        directoryDoctors = payload.doctors,
                        directoryFacilities = payload.facilities,
                        pendingShareRequests = payload.shareRequests
                    )
                }
            } catch (e: Exception) {
                Log.e("TherapyVM", "loadOverview failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = str(R.string.vm_th_load_err_fmt, e.message ?: str(R.string.vm_th_conn_err))
                    )
                }
            }
        }
    }

    fun loadTherapyDetail(therapyId: String) {
        if (therapyId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val detail = withContext(Dispatchers.IO) {
                    withTimeout(30_000L) {
                        val uid = coreRepo.getCurrentUserId().orEmpty()
                        val permsMap = coreRepo.getAllMyFamilyPermissions()
                        val families = runCatching { coreRepo.getUserFamilies() }.getOrDefault(emptyList())
                        val patients = runCatching { coreRepo.getPatients().filter { !it.archivado } }
                            .getOrDefault(emptyList())
                        val therapy = therapyRepo.getTherapy(therapyId)
                            ?: throw IllegalStateException(str(R.string.vm_th_not_found))
                        val sessions = therapyRepo.getSessionsForTherapyPaged(therapyId)
                        val payments = therapyRepo.getPaymentsForTherapyPaged(therapyId)
                        val reversions = therapyRepo.getReversionsForTherapyPaged(therapyId)
                        val progress = TherapyEngine.calculateProgress(therapy, sessions)
                        val financials = TherapyEngine.calculateFinancials(therapy, sessions, payments)

                        runCatching {
                            NotificationHelper.syncTherapyReminders(appContext, listOf(therapy), sessions)
                        }

                        DetailBundle(
                            uid = uid,
                            permsMap = permsMap,
                            families = families,
                            patients = patients,
                            therapy = therapy,
                            sessions = sessions,
                            payments = payments,
                            reversions = reversions,
                            progress = progress,
                            financials = financials
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        currentUid = detail.uid.ifBlank { state.currentUid },
                        familyPermissionsMap = detail.permsMap,
                        families = detail.families,
                        patients = detail.patients,
                        currentTherapy = detail.therapy,
                        currentSessions = detail.sessions,
                        currentPayments = detail.payments,
                        currentReversions = detail.reversions,
                        currentProgress = detail.progress,
                        currentFinancials = detail.financials,
                        sessionsByTherapy = state.sessionsByTherapy + (therapyId to detail.sessions),
                        paymentsByTherapy = state.paymentsByTherapy + (therapyId to detail.payments)
                    )
                }
            } catch (e: Exception) {
                Log.e("TherapyVM", "loadTherapyDetail failed", e)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = str(R.string.vm_th_detail_err_fmt, e.message ?: str(R.string.vm_th_conn_err))
                    )
                }
            }
        }
    }

    fun loadFormDependencies(therapyId: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val bundle = withContext(Dispatchers.IO) {
                    val uid = coreRepo.getCurrentUserId().orEmpty()
                    val user = if (uid.isNotBlank()) coreRepo.getUser(uid) else null
                    val permsMap = coreRepo.getAllMyFamilyPermissions()
                    val families = runCatching { coreRepo.getUserFamilies() }.getOrDefault(emptyList())
                    val patients = runCatching { coreRepo.getPatients().filter { !it.archivado } }
                        .getOrDefault(emptyList())
                    val doctors = runCatching { coreRepo.getDoctors() }.getOrDefault(emptyList())
                    val facilities = runCatching { coreRepo.getFacilities() }.getOrDefault(emptyList())
                    val editing = if (!therapyId.isNullOrBlank()) therapyRepo.getTherapy(therapyId) else null
                    val accessibleTherapies = runCatching { therapyRepo.getAccessibleTherapies() }.getOrDefault(emptyList())
                    val accessibleSessions = if (accessibleTherapies.isNotEmpty()) {
                        runCatching { therapyRepo.getAllAccessibleSessionsPaged(accessibleTherapies) }.getOrDefault(emptyList())
                    } else emptyList()
                    FormBundle(uid, user?.familyId.orEmpty(), permsMap, families, patients, doctors, facilities, editing, accessibleTherapies, accessibleSessions)
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        currentUid = bundle.uid,
                        defaultFamilyId = bundle.defaultFamilyId,
                        familyPermissionsMap = bundle.permsMap,
                        families = bundle.families,
                        patients = bundle.patients,
                        directoryDoctors = bundle.doctors,
                        directoryFacilities = bundle.facilities,
                        currentTherapy = bundle.editing,
                        therapies = bundle.therapies,
                        allSessions = bundle.allSessions
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = str(R.string.vm_th_form_err_fmt, e.message ?: str(R.string.vm_th_conn_err)))
                }
            }
        }
    }

    fun saveTherapy(
        therapy: Therapy,
        regeneratePendingSessions: Boolean,
        onSaved: (String) -> Unit
    ) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            val result = withContext(Dispatchers.IO) {
                therapyRepo.saveTherapy(therapy, regeneratePendingSessions)
            }
            result.fold(
                onSuccess = { saved ->
                    withContext(Dispatchers.IO) {
                        val sessions = therapyRepo.getSessionsForTherapyPaged(saved.therapyId)
                        runCatching { NotificationHelper.syncTherapyReminders(appContext, listOf(saved), sessions) }
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            currentTherapy = saved,
                            statusMessage = str(R.string.vm_th_saved_fmt, saved.nombre)
                        )
                    }
                    onSaved(saved.therapyId)
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = ex.message ?: str(R.string.vm_th_save_err)
                        )
                    }
                }
            )
        }
    }

    fun createDoctorInline(
        fullName: String,
        specialty: String,
        phone: String,
        email: String,
        address: String,
        facilityName: String,
        onCreated: (DoctorContact) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                val doc = DoctorContact(
                    fullName = fullName.trim(),
                    specialty = specialty.trim(),
                    primaryPhone = phone.trim(),
                    email = email.trim(),
                    professionalAddress = address.trim(),
                    workplaces = if (facilityName.isNotBlank()) {
                        listOf(WorkLocationLink(facilityName = facilityName.trim(), isExternal = true))
                    } else emptyList()
                )
                coreRepo.saveDoctor(doc).map { id -> doc.copy(doctorId = id) }
            }
            result.fold(
                onSuccess = { created ->
                    val refreshed = withContext(Dispatchers.IO) {
                        runCatching { coreRepo.getDoctors() }.getOrDefault(_uiState.value.directoryDoctors)
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            directoryDoctors = refreshed,
                            statusMessage = str(R.string.vm_th_doc_added_fmt, created.fullName)
                        )
                    }
                    onCreated(created)
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = ex.message ?: str(R.string.vm_th_doc_add_err)
                        )
                    }
                }
            )
        }
    }

    fun generateMoreUnlimitedSessions(therapyId: String, extraWeeks: Int = 12) {
        val therapy = _uiState.value.currentTherapy ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.generateMoreUnlimitedSessions(therapy, extraWeeks)
            }
            res.fold(
                onSuccess = { added ->
                    loadTherapyDetail(therapyId)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = str(R.string.vm_th_gen_sessions_fmt, added, extraWeeks)
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_gen_sessions_err))
                    }
                }
            )
        }
    }

    fun changeTherapyStatus(therapyId: String, newStatus: TherapyStatus, reason: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.updateTherapyStatus(therapyId, newStatus, reason)
            }
            res.fold(
                onSuccess = {
                    loadTherapyDetail(therapyId)
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = str(R.string.vm_th_status_updated_fmt, AppLocaleManager.localizedStatusLabel(lctx(), newStatus.label)))
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_status_err))
                    }
                }
            )
        }
    }

    fun deleteTherapy(therapyId: String, reason: String = "", onDeleted: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val sessionsToCancel = _uiState.value.currentSessions
            val res = withContext(Dispatchers.IO) {
                therapyRepo.softDeleteTherapy(therapyId, reason)
            }
            res.fold(
                onSuccess = {
                    sessionsToCancel.forEach { s ->
                        runCatching { NotificationHelper.cancelTherapySessionAlarms(appContext, s.sessionId) }
                    }
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = str(R.string.vm_th_archived))
                    }
                    onDeleted()
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_archive_err))
                    }
                }
            )
        }
    }

    fun saveIndividualSession(session: TherapySession, notifyChange: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.saveIndividualSession(session, notifyChange)
            }
            res.fold(
                onSuccess = { saved ->
                    if (_uiState.value.currentTherapy?.therapyId == saved.therapyId) {
                        loadTherapyDetail(saved.therapyId)
                    } else {
                        loadOverview()
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = str(R.string.vm_th_sess_saved_fmt, saved.sessionNumber, saved.scheduledDate, saved.startTime)
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_sess_save_err))
                    }
                }
            )
        }
    }

    fun markSessionAttendance(
        sessionId: String,
        targetStatus: TherapySessionStatus,
        actualDurationMinutes: Int? = null,
        notCompletedReason: String = "",
        notCompletedNotes: String = "",
        activitiesPerformed: String = "",
        therapistObservations: String = "",
        evolutionObserved: String = "",
        recommendations: String = "",
        incidents: String = "",
        objectivesWorked: String = "",
        nextActivities: String = ""
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val beforeStatus = TherapyEngine.parseTherapyStatus(_uiState.value.currentTherapy?.status.orEmpty())
            val res = withContext(Dispatchers.IO) {
                therapyRepo.markSessionAttendance(
                    sessionId = sessionId,
                    targetStatus = targetStatus,
                    actualDurationMinutes = actualDurationMinutes,
                    notCompletedReason = notCompletedReason,
                    notCompletedNotes = notCompletedNotes,
                    activitiesPerformed = activitiesPerformed,
                    therapistObservations = therapistObservations,
                    evolutionObserved = evolutionObserved,
                    recommendations = recommendations,
                    incidents = incidents,
                    objectivesWorked = objectivesWorked,
                    nextActivities = nextActivities
                )
            }
            res.fold(
                onSuccess = { updated ->
                    runCatching { NotificationHelper.cancelTherapySessionAlarms(appContext, updated.sessionId) }
                    val refreshedTherapy = withContext(Dispatchers.IO) {
                        therapyRepo.getTherapy(updated.therapyId)
                    }
                    val celebrated = if (
                        targetStatus == TherapySessionStatus.COMPLETED &&
                        beforeStatus != TherapyStatus.FINISHED &&
                        refreshedTherapy != null &&
                        TherapyEngine.parseTherapyStatus(refreshedTherapy.status) == TherapyStatus.FINISHED
                    ) refreshedTherapy else null

                    loadTherapyDetail(updated.therapyId)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            completedTherapyCelebration = celebrated,
                            statusMessage = str(R.string.vm_th_sess_marked_fmt, updated.sessionNumber, AppLocaleManager.localizedStatusLabel(lctx(), targetStatus.label))
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_sess_mark_err))
                    }
                }
            )
        }
    }

    fun updateSessionClinicalNotes(session: TherapySession) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.updateSessionClinicalNotes(session)
            }
            res.fold(
                onSuccess = { saved ->
                    loadTherapyDetail(saved.therapyId)
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = str(R.string.vm_th_notes_saved_fmt, saved.sessionNumber))
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_notes_err))
                    }
                }
            )
        }
    }

    fun revertSession(sessionId: String, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.revertSessionStatus(sessionId, reason)
            }
            res.fold(
                onSuccess = { reverted ->
                    loadTherapyDetail(reverted.therapyId)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = str(
                                R.string.vm_th_reverted_fmt,
                                reverted.sessionNumber,
                                AppLocaleManager.localizedStatusLabel(lctx(), TherapyEngine.parseSessionStatus(reverted.status).label)
                            )
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_revert_err))
                    }
                }
            )
        }
    }

    fun registerPayment(payment: TherapyPayment) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.registerTherapyPayment(payment)
            }
            res.fold(
                onSuccess = { saved ->
                    loadTherapyDetail(saved.therapyId)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = str(R.string.vm_th_pay_saved_fmt, saved.paymentMethod)
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_pay_err))
                    }
                }
            )
        }
    }

    fun shareTherapyWithFamily(therapyId: String, targetFamily: Family, note: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.shareTherapyWithFamily(therapyId, targetFamily, note)
            }
            res.fold(
                onSuccess = { msg ->
                    loadTherapyDetail(therapyId)
                    _uiState.update { it.copy(isBusy = false, statusMessage = msg) }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_share_err))
                    }
                }
            )
        }
    }

    fun respondShareRequest(request: TherapyShareRequest, approve: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val res = withContext(Dispatchers.IO) {
                therapyRepo.respondToShareRequest(request, approve)
            }
            res.fold(
                onSuccess = {
                    loadOverview()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = if (approve) {
                                str(R.string.vm_th_share_approved_fmt, request.therapyName, request.targetFamilyName)
                            } else {
                                str(R.string.vm_th_share_rejected)
                            }
                        )
                    }
                },
                onFailure = { ex ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = ex.message ?: str(R.string.vm_th_share_req_err))
                    }
                }
            )
        }
    }

    fun generateTherapyReport(
        therapyId: String,
        range: ReportDateRange = ReportPeriodCalculator.fullHistoryUnboundedRange(),
        statusFilter: String = "todos"
    ) {
        val therapy = _uiState.value.currentTherapy
        if (therapy != null && !_uiState.value.canGenerateReports(therapy)) {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_th_rep_no_perm)) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    reportProgress = 0.05f,
                    reportProgressMsg = str(R.string.vm_th_rep_loading),
                    errorMessage = null
                )
            }
            try {
                val report = withContext(Dispatchers.IO) {
                    ReportDataAggregator.generate(
                        repository = coreRepo,
                        module = ReportDataModule.THERAPIES,
                        range = range,
                        therapyId = therapyId,
                        patientFilterId = therapy?.patientId.orEmpty(),
                        statusFilter = statusFilter,
                        scopeType = if (therapyId.isNotBlank()) ReportHistoryScope.THERAPY else ReportHistoryScope.ALL,
                        familyIdFilter = therapy?.familyId.orEmpty()
                    ) { frac, msg ->
                        _uiState.update { st -> st.copy(reportProgress = frac, reportProgressMsg = msg) }
                    }
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        reportProgress = null,
                        reportProgressMsg = "",
                        currentReport = report,
                        statusMessage = if (report.isEmptyData) {
                            str(R.string.vm_th_rep_empty)
                        } else {
                            str(R.string.vm_th_rep_done_fmt, report.rows.size, report.cumplimientoGeneral)
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        reportProgress = null,
                        reportProgressMsg = "",
                        errorMessage = str(R.string.vm_th_rep_err_fmt, e.message ?: str(R.string.vm_th_conn_err))
                    )
                }
            }
        }
    }

    fun exportTherapyReport(format: ExportFormat) {
        val report = _uiState.value.currentReport ?: run {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_th_rep_need_first_exp)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, reportProgress = 0.1f, reportProgressMsg = str(R.string.vm_th_rep_exporting_fmt, format.label), errorMessage = null) }
            try {
                val res = withContext(Dispatchers.IO) {
                    ReportExporter.exportDetailed(appContext, report.toExportData(), format) { frac ->
                        _uiState.update { it.copy(reportProgress = frac, reportProgressMsg = str(R.string.vm_th_rep_generating_pct_fmt, format.label, (frac * 100).toInt())) }
                    }.getOrThrow()
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        reportProgress = null,
                        reportProgressMsg = "",
                        statusMessage = res.message
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        reportProgress = null,
                        reportProgressMsg = "",
                        errorMessage = str(R.string.vm_th_rep_export_err_fmt, format.label, e.message ?: str(R.string.vm_rep_write_err))
                    )
                }
            }
        }
    }

    fun shareTherapyReportWhatsApp(activityContext: Context, format: ExportFormat) {
        shareTherapyReportViaChannel(activityContext, format, channel = "whatsapp")
    }

    fun shareTherapyReportTelegram(activityContext: Context, format: ExportFormat) {
        shareTherapyReportViaChannel(activityContext, format, channel = "telegram")
    }

    fun shareTherapyReportSystemChooser(activityContext: Context, format: ExportFormat) {
        shareTherapyReportViaChannel(activityContext, format, channel = "system")
    }

    private fun shareTherapyReportViaChannel(activityContext: Context, format: ExportFormat, channel: String) {
        val channelLabel = when (channel) {
            "telegram" -> "Telegram"
            "whatsapp" -> "WhatsApp"
            else -> str(R.string.vm_channel_system)
        }
        val report = _uiState.value.currentReport ?: run {
            _uiState.update { it.copy(errorMessage = str(R.string.vm_th_rep_need_first_share)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            try {
                val res = withContext(Dispatchers.IO) {
                    val data = report.toExportData()
                    when (channel) {
                        "telegram" -> ReportShareHelper.shareViaTelegram(activityContext, data, format)
                        "whatsapp" -> ReportShareHelper.shareViaWhatsApp(activityContext, data, format)
                        else -> ReportShareHelper.shareViaSystemChooser(activityContext, data, format)
                    }.getOrThrow()
                }
                _uiState.update { it.copy(isBusy = false, statusMessage = res.message) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = str(R.string.vm_th_rep_share_err_fmt, channelLabel, e.message ?: str(R.string.vm_rep_prep_err)))
                }
            }
        }
    }

    private data class OverviewBundle(
        val uid: String,
        val userName: String,
        val defaultFamilyId: String,
        val therapies: List<Therapy>,
        val archivedTherapies: List<Therapy>,
        val sessionsByTherapy: Map<String, List<TherapySession>>,
        val paymentsByTherapy: Map<String, List<TherapyPayment>>,
        val allSessions: List<TherapySession>,
        val appointments: List<MedicalAppointment>,
        val calendarEvents: List<IntegratedCalendarEvent>,
        val patients: List<Patient>,
        val families: List<Family>,
        val permsMap: Map<String, EffectiveFamilyPermissionContext>,
        val doctors: List<DoctorContact>,
        val facilities: List<HealthFacilityContact>,
        val shareRequests: List<TherapyShareRequest>
    )

    private data class DetailBundle(
        val uid: String,
        val permsMap: Map<String, EffectiveFamilyPermissionContext>,
        val families: List<Family>,
        val patients: List<Patient>,
        val therapy: Therapy,
        val sessions: List<TherapySession>,
        val payments: List<TherapyPayment>,
        val reversions: List<TherapySessionReversion>,
        val progress: TherapyProgressSummary,
        val financials: TherapyFinancialSummary
    )

    private data class FormBundle(
        val uid: String,
        val defaultFamilyId: String,
        val permsMap: Map<String, EffectiveFamilyPermissionContext>,
        val families: List<Family>,
        val patients: List<Patient>,
        val doctors: List<DoctorContact>,
        val facilities: List<HealthFacilityContact>,
        val editing: Therapy?,
        val therapies: List<Therapy> = emptyList(),
        val allSessions: List<TherapySession> = emptyList()
    )
}

class TherapyViewModelFactory(private val appContext: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TherapyViewModel::class.java)) {
            return TherapyViewModel(appContext.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
