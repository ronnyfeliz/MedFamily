package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.model.DailyReportStat
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.MedicalAppointment
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportDataModule
import com.feliz.medfamilia.data.model.ReportDateRange
import com.feliz.medfamilia.data.model.ReportGapPeriod
import com.feliz.medfamilia.data.model.ReportHistoryScope
import com.feliz.medfamilia.data.model.ReportMedicationSummary
import com.feliz.medfamilia.data.model.ReportPeriodModality
import com.feliz.medfamilia.data.model.ReportReversionEvent
import com.feliz.medfamilia.data.model.ReportTherapySummary
import com.feliz.medfamilia.data.model.ReportTreatmentSummary
import com.feliz.medfamilia.data.model.ShoppingListItem
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionReversion
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedReportResult(
    val title: String,
    val module: ReportDataModule,
    val range: ReportDateRange,
    val cumplimientoGeneral: Int,
    val totalDosis: Int,
    val dosisTomadas: Int,
    val dosisOmitidas: Int,
    val dosisPendientes: Int,
    val dosisFueraDeHorario: Int,
    val dosisOmitidasAuto: Int = 0,
    val dosisOmitidasManual: Int = 0,
    val medicamentoMasOlvidado: String,
    val diaMasIncumplimiento: String,
    val horarioMasAfectado: String,
    val tendencia: String,
    val recomendacion: String,
    val scope: String,
    val filters: String,
    val completionSummary: String,
    val generatedBy: String,
    val generatedAt: String,
    val isEmptyData: Boolean,
    val dailyBreakdown: List<DailyReportStat>,
    val rows: List<ReportExportRow>,
    val isFullHistory: Boolean = false,
    val reportSubtitle: String = "",
    val patientSummaryName: String = "",
    val treatmentSummaryName: String = "",
    val treatmentStartDate: String = "",
    val treatmentEndDateOrStatus: String = "",
    val totalDurationLabel: String = "",
    val reversionsCount: Int = 0,
    val modificationsCount: Int = 0,
    val reversionsAndModifications: List<ReportReversionEvent> = emptyList(),
    val medicationSummaries: List<ReportMedicationSummary> = emptyList(),
    val therapySummaries: List<ReportTherapySummary> = emptyList(),
    val treatmentSummaries: List<ReportTreatmentSummary> = emptyList(),
    val gapPeriods: List<ReportGapPeriod> = emptyList(),
    val executiveConclusions: List<String> = emptyList(),
    val validationWarnings: List<String> = emptyList()
) {
    fun toExportData(): ReportExportData {
        val combinedNotes = buildString {
            if (completionSummary.isNotBlank()) appendLine(completionSummary)
            if (executiveConclusions.isNotEmpty()) {
                executiveConclusions.forEach { appendLine("• $it") }
            } else {
                append(recomendacion)
            }
        }.trim()
        return ReportExportData(
            title = title,
            period = range.displayLabel,
            generatedAt = generatedAt,
            scope = scope,
            filters = filters,
            totalScheduled = totalDosis,
            completed = dosisTomadas,
            pending = dosisPendientes,
            missed = dosisOmitidas,
            outOfSchedule = dosisFueraDeHorario,
            missedAuto = dosisOmitidasAuto,
            missedManual = dosisOmitidasManual,
            compliancePercent = cumplimientoGeneral,
            notes = combinedNotes,
            rows = rows,
            startDate = range.startDate,
            endDate = range.endDate,
            periodModality = range.modality.label,
            module = module.label,
            dailyBreakdown = dailyBreakdown,
            generatedBy = generatedBy,
            isFullHistory = isFullHistory,
            reportSubtitle = reportSubtitle,
            patientSummaryName = patientSummaryName,
            treatmentSummaryName = treatmentSummaryName,
            treatmentStartDate = treatmentStartDate,
            treatmentEndDateOrStatus = treatmentEndDateOrStatus,
            totalDurationLabel = totalDurationLabel,
            reversionsCount = reversionsCount,
            modificationsCount = modificationsCount,
            reversionsAndModifications = reversionsAndModifications,
            medicationSummaries = medicationSummaries,
            therapySummaries = therapySummaries,
            treatmentSummaries = treatmentSummaries,
            gapPeriods = gapPeriods,
            conclusions = executiveConclusions,
            validationWarnings = validationWarnings
        )
    }
}

object ReportDataAggregator {

    suspend fun generate(
        repository: FirebaseRepository,
        module: ReportDataModule,
        range: ReportDateRange,
        treatmentId: String = "",
        patientFilterId: String = "",
        statusFilter: String = "todos",
        authorizedTreatments: List<Treatment>? = null,
        scopeType: ReportHistoryScope = ReportHistoryScope.ALL,
        medicationIdFilter: String = "",
        memberUidFilter: String = "",
        familyIdFilter: String = "",
        therapyId: String = "",
        therapistFilter: String = "",
        therapyTypeFilter: String = "",
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): GeneratedReportResult {
        val uid = repository.getCurrentUserId()
            ?: throw IllegalStateException("Usuario no autenticado.")
        onProgress(0.05f, "Verificando usuario y permisos...")
        val currentUserName = repository.getUserName(uid).ifBlank { "Usuario" }
        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())

        val user = repository.getUser(uid)
        val permsMap = repository.getAllMyFamilyPermissions()
        val families = runCatching { repository.getUserFamilies() }.getOrDefault(emptyList())
        val authorizedFamilyIds = (permsMap.keys + listOfNotNull(user?.familyId?.takeIf { it.isNotBlank() }))
            .distinct()
            .filter { fid ->
                permsMap[fid]?.let { it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView) } ?: true
            }
        val queryFamilyIds = if (familyIdFilter.isNotBlank()) {
            listOf(familyIdFilter).filter { it in authorizedFamilyIds }
        } else {
            authorizedFamilyIds
        }
        val familyName = if (familyIdFilter.isNotBlank()) {
            families.firstOrNull { it.familyId == familyIdFilter }?.name.orEmpty()
        } else {
            families.firstOrNull { it.familyId == user?.familyId }?.name.orEmpty()
        }

        onProgress(0.12f, "Cargando tratamientos y pacientes...")
        val allAuthorizedTreatments: List<Treatment> = if (authorizedTreatments != null && familyIdFilter.isBlank()) {
            authorizedTreatments
        } else {
            val personal = repository.getPersonalTreatments(uid)
            val familyTreatments = queryFamilyIds.flatMap { fid ->
                runCatching { repository.getTreatments(fid) }.getOrDefault(emptyList())
            }
            val archivedPersonal = runCatching { repository.getArchivedTreatments(uid, "") }.getOrDefault(emptyList())
            val archivedFamily = queryFamilyIds.flatMap { fid ->
                runCatching { repository.getArchivedTreatments(uid, fid) }.getOrDefault(emptyList())
            }
            (personal + familyTreatments + archivedPersonal + archivedFamily)
                .filter { t ->
                    val statusOk = t.estado.equals("Activo", ignoreCase = true) ||
                        t.estado.equals("Completado", ignoreCase = true) ||
                        t.estado.equals("Finalizado", ignoreCase = true) ||
                        t.estado.equals("Suspendido", ignoreCase = true) ||
                        t.archived
                    val permOk = t.familyId.isBlank() || permsMap[t.familyId]?.let {
                        it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView)
                    } == true
                    statusOk && permOk
                }
                .distinctBy { it.treatmentId }
        }

        val targetTreatments = allAuthorizedTreatments.filter { t ->
            (familyIdFilter.isBlank() || t.familyId == familyIdFilter) &&
                (treatmentId.isBlank() || t.treatmentId == treatmentId) &&
                (patientFilterId.isBlank() || t.patientId == patientFilterId)
        }

        val patients: List<Patient> = runCatching {
            repository.getPatients().filter { !it.archivado }
        }.getOrDefault(emptyList())

        val familyMembers: List<FamilyMember> = queryFamilyIds.flatMap { fid ->
            runCatching { repository.getFamilyMembers(fid) }.getOrDefault(emptyList())
        }.distinctBy { it.uid }

        // Load medications catalog (treatment + standalone)
        onProgress(0.22f, "Cargando catálogo de medicamentos y programación...")
        val treatmentMeds = mutableListOf<TreatmentMedication>()
        val needTreatmentsData = module in setOf(
            ReportDataModule.TREATMENTS,
            ReportDataModule.MEDICATIONS,
            ReportDataModule.INVENTORY,
            ReportDataModule.ACTIVITIES,
            ReportDataModule.GENERAL
        )
        if (needTreatmentsData) {
            for (t in targetTreatments) {
                treatmentMeds += runCatching {
                    repository.getTreatmentMedicationsIncludingArchived(t.treatmentId)
                }.getOrDefault(emptyList())
            }
        }

        val standaloneMeds: List<Medication> = if (module in setOf(ReportDataModule.MEDICATIONS, ReportDataModule.INVENTORY, ReportDataModule.GENERAL) && treatmentId.isBlank()) {
            val patIds = if (patientFilterId.isNotBlank()) listOf(patientFilterId) else patients.map { it.patientId }
            runCatching { repository.getMedicationsForReport(patIds, queryFamilyIds) }.getOrDefault(emptyList())
        } else emptyList()

        val allMedIds = (treatmentMeds.map { it.medicationId } + standaloneMeds.map { it.medicationId })
            .filter { it.isNotBlank() }
            .distinct()
        val schedulesByMed: Map<String, List<MedicationSchedule>> = if (allMedIds.isNotEmpty()) {
            runCatching { repository.getSchedulesForMedications(allMedIds) }.getOrDefault(emptyMap())
        } else emptyMap()

        // Paginated historical queries
        val isUnbounded = range.modality == ReportPeriodModality.FULL_HISTORY
        val queryStartDate = if (isUnbounded) "" else range.startDate
        val queryEndDate = if (isUnbounded) "" else range.endDate
        val todayIso = DateTimeUtils.getTodayString()
        val rangeIncludesToday = isUnbounded || (todayIso >= range.startDate && todayIso <= range.endDate)

        val treatmentLogs = mutableListOf<MedicationLog>()
        val needMedLogs = module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.GENERAL) && therapyId.isBlank()
        if (needMedLogs) {
            val trCount = targetTreatments.size.coerceAtLeast(1)
            targetTreatments.forEachIndexed { idx, t ->
                val baseFraction = 0.25f + 0.30f * (idx.toFloat() / trCount.toFloat())
                onProgress(baseFraction, "Consultando tratamiento ${idx + 1}/$trCount (${t.nombre})...")
                if (rangeIncludesToday && t.estado.equals("Activo", ignoreCase = true)) {
                    runCatching { repository.getOrCreateDailyTreatmentLogs(t.treatmentId, t.familyId) }
                }
                val logsPage = repository.getMedicationLogsForPeriodOptimized(
                    treatmentId = t.treatmentId,
                    familyId = t.familyId,
                    startDate = queryStartDate,
                    endDate = queryEndDate
                ) { fetchedCount ->
                    onProgress(
                        (baseFraction + 0.02f).coerceAtMost(0.55f),
                        "Cargando registros de ${t.nombre}: $fetchedCount..."
                    )
                }
                treatmentLogs += logsPage
            }
        }

        val standaloneLogs: List<MedicationLog> = if (module in setOf(ReportDataModule.MEDICATIONS, ReportDataModule.GENERAL) && treatmentId.isBlank()) {
            onProgress(0.58f, "Consultando historial de medicamentos independientes...")
            runCatching {
                repository.getStandaloneMedicationLogsPaged(
                    familyIds = queryFamilyIds,
                    startDate = queryStartDate,
                    endDate = queryEndDate
                ) { cnt ->
                    onProgress(0.60f, "Consultando medicamentos independientes: $cnt registros...")
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val combinedMedLogs = (treatmentLogs + standaloneLogs)
            .distinctBy { it.logId.ifBlank { "${it.treatmentId}_${it.medicationId}_${it.fecha}_${it.horaProgramada}" } }

        onProgress(0.65f, "Consultando planes de dosificación y correcciones...")
        val adminPlans: List<AdministrationPlan> = if (needMedLogs || module == ReportDataModule.ACTIVITIES) {
            runCatching {
                repository.getAdministrationPlansForReportPaged(
                    treatmentId = treatmentId
                ) { cnt ->
                    onProgress(0.68f, "Cargando cambios de programación: $cnt...")
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val adminLogs: List<AdministrationLog> = if (needMedLogs) {
            runCatching {
                repository.getAdministrationLogsForReportPaged(
                    treatmentId = treatmentId,
                    patientId = patientFilterId
                ) { cnt ->
                    onProgress(0.72f, "Cargando registros detallados de dosificación: $cnt...")
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        onProgress(0.76f, "Consultando citas médicas, inventario y reversiones...")
        val appointments: List<MedicalAppointment> = if (module in setOf(ReportDataModule.APPOINTMENTS, ReportDataModule.GENERAL) && therapyId.isBlank()) {
            runCatching { repository.getAppointments(patientId = patientFilterId.takeIf { it.isNotBlank() }) }
                .getOrDefault(emptyList())
        } else emptyList()

        val needTherapies = module in setOf(ReportDataModule.THERAPIES, ReportDataModule.GENERAL) || therapyId.isNotBlank()
        if (module == ReportDataModule.THERAPIES && familyIdFilter.isNotBlank()) {
            val famCtx = permsMap[familyIdFilter]
            if (famCtx != null && !famCtx.isPrimaryAdmin &&
                (famCtx.isSuspended || !famCtx.permissions.reportsView || !famCtx.permissions.therapyView || !famCtx.permissions.therapyGenerateReports)
            ) {
                throw SecurityException("No cuentas con permisos autorizados para generar reportes de terapias en esta familia.")
            }
        }
        val therapyRepo = TherapyRepository(repository)
        val allTherapies: List<Therapy> = if (needTherapies) {
            onProgress(0.78f, "Consultando terapias...")
            runCatching { therapyRepo.getAccessibleTherapies(includeArchived = true) }.getOrDefault(emptyList())
                .filter { th ->
                    th.familyId.isBlank() || permsMap[th.familyId]?.let {
                        it.isPrimaryAdmin || (!it.isSuspended && it.permissions.reportsView && it.permissions.therapyView && it.permissions.therapyGenerateReports)
                    } == true
                }
        } else emptyList()

        val selectedPatientNameForScope = patients.firstOrNull { it.patientId == patientFilterId }?.nombre.orEmpty()
        val targetTherapies = allTherapies.filter { th ->
            (familyIdFilter.isBlank() || th.familyId == familyIdFilter) &&
                (therapyId.isBlank() || th.therapyId == therapyId) &&
                (patientFilterId.isBlank() || PatientTherapyConsolidationEngine.matchesPatient(
                    th.patientId, th.patientName, patientFilterId, selectedPatientNameForScope
                )) &&
                (therapistFilter.isBlank() || PatientTherapyConsolidationEngine.allTherapistNames(th).any {
                    it.equals(therapistFilter, ignoreCase = true)
                }) &&
                (therapyTypeFilter.isBlank() || th.therapyType.equals(therapyTypeFilter, ignoreCase = true))
        }

        val therapySessions: List<TherapySession> = if (needTherapies && targetTherapies.isNotEmpty()) {
            if (therapyId.isNotBlank()) {
                runCatching {
                    therapyRepo.getSessionsForTherapyPaged(therapyId) { cnt ->
                        onProgress(0.80f, "Cargando sesiones de terapia: $cnt...")
                    }
                }.getOrDefault(emptyList())
            } else {
                runCatching {
                    therapyRepo.getAllAccessibleSessionsPaged(targetTherapies) { cnt ->
                        onProgress(0.80f, "Cargando sesiones de terapias: $cnt...")
                    }
                }.getOrDefault(emptyList())
            }
        } else emptyList()

        val allowedCostTherapyIds = targetTherapies
            .filter { th ->
                th.familyId.isBlank() || permsMap[th.familyId]?.let {
                    it.isPrimaryAdmin || (!it.isSuspended && it.permissions.therapyViewCosts)
                } == true
            }
            .map { it.therapyId }
            .toSet()

        val therapyPayments: List<TherapyPayment> = if (needTherapies && targetTherapies.isNotEmpty()) {
            runCatching { therapyRepo.getPaymentsForTherapiesPaged(targetTherapies) }.getOrDefault(emptyList())
                .filter { it.therapyId in allowedCostTherapyIds }
        } else emptyList()

        val therapyReversions: List<TherapySessionReversion> = if (needTherapies && targetTherapies.isNotEmpty()) {
            runCatching { therapyRepo.getReversionsForTherapiesPaged(targetTherapies) }.getOrDefault(emptyList())
        } else emptyList()

        val canViewTherapyCosts = allowedCostTherapyIds.isNotEmpty() || targetTherapies.isEmpty()

        val stockMovements: List<StockMovement> = if (module in setOf(ReportDataModule.TREATMENTS, ReportDataModule.MEDICATIONS, ReportDataModule.INVENTORY, ReportDataModule.GENERAL, ReportDataModule.ACTIVITIES)) {
            val personalTrIds = targetTreatments.filter { it.familyId.isBlank() }.map { it.treatmentId }
            runCatching {
                repository.getStockMovementsForReportPaged(
                    familyIds = queryFamilyIds,
                    personalTreatmentIds = personalTrIds
                ) { cnt ->
                    onProgress(0.80f, "Consultando movimientos y reversiones de stock: $cnt...")
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        val shoppingItems: List<ShoppingListItem> = if (module in setOf(ReportDataModule.INVENTORY, ReportDataModule.GENERAL)) {
            val lists = mutableListOf<ShoppingListItem>()
            if (queryFamilyIds.isEmpty()) {
                lists += runCatching { repository.getShoppingList("") }.getOrDefault(emptyList())
            } else {
                queryFamilyIds.forEach { fid ->
                    lists += runCatching { repository.getShoppingList(fid) }.getOrDefault(emptyList())
                }
            }
            lists.distinctBy { it.itemId }
        } else emptyList()

        val auditLogs: List<AuditLog> = if (module != ReportDataModule.APPOINTMENTS) {
            onProgress(0.85f, "Consultando historial de auditoría y modificaciones...")
            runCatching {
                repository.getAuditLogsPaged(queryFamilyIds) { cnt ->
                    onProgress(0.88f, "Cargando auditoría histórica: $cnt eventos...")
                }
            }.getOrDefault(emptyList())
        } else emptyList()

        // Resolve all actor UIDs cleanly
        onProgress(0.92f, "Resolviendo responsables y consolidando cronología...")
        val allUserIds = buildSet {
            add(uid)
            combinedMedLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            adminLogs.forEach {
                if (it.recordedByUid.isNotBlank()) add(it.recordedByUid)
                if (it.userId.isNotBlank()) add(it.userId)
            }
            adminPlans.forEach {
                if (it.createdByUid.isNotBlank()) add(it.createdByUid)
                if (it.userId.isNotBlank()) add(it.userId)
            }
            auditLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            shoppingItems.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            familyMembers.forEach { if (it.uid.isNotBlank()) add(it.uid) }
            allTherapies.forEach { if (it.createdBy.isNotBlank()) add(it.createdBy) }
            therapySessions.forEach { if (it.recordedByUid.isNotBlank()) add(it.recordedByUid) }
            therapyPayments.forEach { if (it.recordedByUid.isNotBlank()) add(it.recordedByUid) }
            therapyReversions.forEach { if (it.revertedByUid.isNotBlank()) add(it.revertedByUid) }
        }.toList()
        val userNames = if (allUserIds.isNotEmpty()) {
            runCatching { repository.getUserNames(allUserIds) }.getOrDefault(emptyMap())
        } else emptyMap()

        onProgress(0.96f, "Construyendo resumen estadístico y línea de tiempo...")
        val result = ReportHistoryBuilder.build(
            ReportHistorySourceBundle(
                module = module,
                scopeType = scopeType,
                requestedRange = range,
                treatmentIdFilter = treatmentId,
                therapyIdFilter = therapyId,
                therapistFilter = therapistFilter,
                therapyTypeFilter = therapyTypeFilter,
                medicationIdFilter = medicationIdFilter,
                patientFilterId = patientFilterId,
                memberUidFilter = memberUidFilter,
                familyIdFilter = familyIdFilter,
                statusFilter = statusFilter,
                currentUserUid = uid,
                currentUserName = currentUserName,
                treatments = allAuthorizedTreatments,
                therapies = allTherapies,
                therapySessions = therapySessions,
                therapyPayments = therapyPayments,
                therapyReversions = therapyReversions,
                canViewTherapyCosts = canViewTherapyCosts,
                allowedCostTherapyIds = allowedCostTherapyIds,
                treatmentMedications = treatmentMeds,
                standaloneMedications = standaloneMeds,
                schedulesByMedication = schedulesByMed,
                administrationPlans = adminPlans,
                medicationLogs = combinedMedLogs,
                administrationLogs = adminLogs,
                appointments = appointments,
                stockMovements = stockMovements,
                shoppingItems = shoppingItems,
                auditLogs = auditLogs,
                patients = patients,
                familyMembers = familyMembers,
                userNames = userNames,
                familyName = familyName,
                generatedAtDisplay = generatedAt
            )
        )
        onProgress(1.0f, "Reporte consolidado.")
        return result
    }
}
