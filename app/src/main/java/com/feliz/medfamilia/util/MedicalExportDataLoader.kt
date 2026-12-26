package com.feliz.medfamilia.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.AuditLog
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import com.feliz.medfamilia.data.repository.FirebaseRepository
import com.feliz.medfamilia.data.repository.TherapyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Carga y construye de forma segura e íntegra los documentos de exportación de
 * Tratamientos e Historial Médico desde los datos reales en Firebase, aplicando permisos
 * multifamiliares y conservando trazabilidad sin alterar ningún registro.
 */
object MedicalExportDataLoader {

    private fun resolveAppVersion(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: "1.0.1"
        }.getOrDefault("1.0.1")
    }

    suspend fun loadTreatmentExportDocument(
        context: Context,
        repository: FirebaseRepository,
        scope: TreatmentExportScope,
        targetTreatmentId: String = "",
        targetPatientId: String = "",
        selectedTreatmentIds: Set<String> = emptySet(),
        options: TreatmentExportOptions = TreatmentExportOptions()
    ): Result<TreatmentExportDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = repository.getCurrentUserId()
                ?: throw IllegalStateException("Debes iniciar sesión para exportar tratamientos.")
            val appVersion = resolveAppVersion(context)
            val permsMap = loadPermissionsMap(repository, uid)
            val familiesMap = runCatching { repository.getUserFamilies() }
                .getOrDefault(emptyList())
                .associateBy { it.familyId }
            val authorizedPatients = ExportPermissionGuard.filterAuthorizedPatients(
                patients = repository.getAuthorizedPatientsForUser(includeArchived = true),
                permsMap = permsMap,
                currentUid = uid
            )
            val patientsById = authorizedPatients.associateBy { it.patientId }

            val candidateTreatments = when (scope) {
                TreatmentExportScope.SINGLE_TREATMENT -> {
                    require(targetTreatmentId.isNotBlank()) { "Selecciona un tratamiento para exportar." }
                    val single = repository.getTreatment(targetTreatmentId)
                        ?: throw IllegalStateException("No se encontró el tratamiento solicitado.")
                    if (!ExportPermissionGuard.canExportTreatment(single, permsMap, uid)) {
                        throw SecurityException("No cuentas con permisos para exportar este tratamiento.")
                    }
                    listOf(single)
                }
                TreatmentExportScope.MULTIPLE_TREATMENTS -> {
                    require(selectedTreatmentIds.isNotEmpty()) { "Selecciona al menos un tratamiento para exportar." }
                    val accessible = loadAllAccessibleTreatments(repository, uid, permsMap, includeArchived = true)
                        .associateBy { it.treatmentId }
                    val picked = selectedTreatmentIds.map { tid ->
                        accessible[tid] ?: run {
                            val direct = repository.getTreatment(tid)
                            if (direct == null || !ExportPermissionGuard.canExportTreatment(direct, permsMap, uid)) {
                                throw SecurityException("Uno o más tratamientos seleccionados exceden tus permisos autorizados.")
                            }
                            direct
                        }
                    }
                    picked.distinctBy { it.treatmentId }
                }
                TreatmentExportScope.BY_PATIENT -> {
                    val patient = authorizedPatients.firstOrNull { it.patientId == targetPatientId }
                        ?: throw SecurityException("No cuentas con acceso al paciente seleccionado.")
                    val allForPat = loadAllAccessibleTreatments(repository, uid, permsMap, includeArchived = true)
                        .filter { tr ->
                            (patient.patientId.isNotBlank() && tr.patientId == patient.patientId) ||
                                (tr.patientId.isBlank() && tr.patientName.equals(patient.nombre, ignoreCase = true))
                        }
                    allForPat
                }
                TreatmentExportScope.ALL_ACCESSIBLE -> {
                    loadAllAccessibleTreatments(repository, uid, permsMap, includeArchived = true)
                }
            }.distinctBy { it.treatmentId }

            if (candidateTreatments.isEmpty()) {
                throw IllegalStateException("No hay tratamientos disponibles dentro del alcance seleccionado.")
            }

            // Cargar planes completos (incluyendo familiares) + medicamentos (incluyendo archivados/eliminados)
            val treatmentIdsSet = candidateTreatments.map { it.treatmentId }.toSet()
            val famIds = candidateTreatments.mapNotNull { it.familyId.takeIf { f -> f.isNotBlank() } }.distinct()
            val personalTids = candidateTreatments.filter { it.familyId.isBlank() }.map { it.treatmentId }

            val needHistory = !options.summaryOnly && options.includeAdministrationHistory
            val needEvolution = !options.summaryOnly && (options.includeReversions || options.includeAdministrationHistory)

            val (plansByTreatment, medLogs, adminLogs, stockMovements, auditLogs) = coroutineScope {
                val plansDef = candidateTreatments.map { tr ->
                    async {
                        tr.treatmentId to runCatching {
                            repository.getAdministrationPlans(
                                treatmentId = tr.treatmentId,
                                treatmentFamilyId = tr.familyId
                            )
                        }.getOrDefault(emptyList())
                    }
                }
                val medLogsDef = if (needHistory || needEvolution) {
                    candidateTreatments.map { tr ->
                        async {
                            if (!ExportPermissionGuard.canViewFamilyHistoryLogs(tr.familyId, permsMap)) {
                                emptyList<MedicationLog>()
                            } else {
                                runCatching {
                                    repository.getMedicationLogsForPeriodOptimized(
                                        treatmentId = tr.treatmentId,
                                        familyId = tr.familyId,
                                        startDate = "",
                                        endDate = ""
                                    )
                                }.getOrDefault(emptyList())
                            }
                        }
                    }
                } else emptyList()
                val adminLogsDef = if (needHistory || needEvolution) {
                    candidateTreatments.map { tr ->
                        async {
                            if (!ExportPermissionGuard.canViewFamilyHistoryLogs(tr.familyId, permsMap)) {
                                emptyList<AdministrationLog>()
                            } else {
                                runCatching {
                                    repository.getAdministrationLogs(
                                        treatmentId = tr.treatmentId,
                                        treatmentFamilyId = tr.familyId
                                    )
                                }.getOrDefault(emptyList())
                            }
                        }
                    }
                } else emptyList()
                val movementsDef = if (needEvolution) {
                    async<List<StockMovement>> {
                        runCatching {
                            repository.getStockMovementsForReportPaged(famIds, personalTids)
                                .filter { it.treatmentId in treatmentIdsSet }
                        }.getOrDefault(emptyList())
                    }
                } else null
                val auditDef = if (needEvolution) {
                    async<List<AuditLog>> {
                        runCatching {
                            repository.getAuditLogsPaged(famIds)
                        }.getOrDefault(emptyList())
                    }
                } else null

                TreatmentHistoryFetchBundle(
                    plansByTreatment = plansDef.awaitAll().toMap(),
                    medLogs = medLogsDef.awaitAll().flatten().distinctBy { it.logId.ifBlank { "${it.treatmentId}|${it.medicationId}|${it.fecha}|${it.horaProgramada}" } },
                    adminLogs = adminLogsDef.awaitAll().flatten().distinctBy { it.logId },
                    stockMovements = movementsDef?.await().orEmpty(),
                    auditLogs = auditDef?.await().orEmpty()
                )
            }

            // Resolver todos los UIDs reales a nombres visibles (nunca exponer UID crudo como nombre)
            val allActorUids = buildSet {
                add(uid)
                candidateTreatments.forEach { tr ->
                    if (tr.userId.isNotBlank()) add(tr.userId)
                    if (tr.ownerId.isNotBlank()) add(tr.ownerId)
                    if (tr.createdBy.isNotBlank()) add(tr.createdBy)
                    if (tr.finalizedBy.isNotBlank()) add(tr.finalizedBy)
                    if (tr.reopenedBy.isNotBlank()) add(tr.reopenedBy)
                    if (tr.completedByUid.isNotBlank()) add(tr.completedByUid)
                }
                plansByTreatment.values.flatten().forEach { p ->
                    if (p.createdByUid.isNotBlank()) add(p.createdByUid)
                }
                medLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
                adminLogs.forEach {
                    if (it.recordedByUid.isNotBlank()) add(it.recordedByUid)
                    if (it.userId.isNotBlank()) add(it.userId)
                }
                stockMovements.forEach { if (it.userId.isNotBlank()) add(it.userId) }
                auditLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
            }.toList()
            val userNames = if (allActorUids.isNotEmpty()) {
                runCatching { repository.getUserNames(allActorUids) }.getOrDefault(emptyMap())
            } else emptyMap()

            val enrichedTreatments = enrichTreatments(
                repository = repository,
                treatments = candidateTreatments,
                plansOverrideByTreatment = plansByTreatment,
                medLogsForBackfill = medLogs,
                adminLogsForBackfill = adminLogs,
                patientsById = patientsById,
                familiesMap = familiesMap,
                permsMap = permsMap,
                currentUid = uid,
                userNames = userNames,
                options = options
            )

            val treatmentMap = enrichedTreatments.associateBy { it.treatmentId }
            val medSpecMap = enrichedTreatments
                .flatMap { tr -> tr.medications.map { m -> m.medicationId to m } }
                .toMap()

            val administrations = if (needHistory) {
                buildChronologicalAdministrations(
                    medLogs = medLogs,
                    adminLogs = if (options.includeReversions) adminLogs else adminLogs.filter { it.correctsLogId.isNullOrBlank() },
                    treatmentMap = treatmentMap,
                    medSpecMap = medSpecMap,
                    userNames = userNames,
                    patientsById = patientsById
                ).map { adm ->
                    val cleaned = if (!options.includeObservations) {
                        adm.copy(observaciones = "", motivoORazon = "")
                    } else adm
                    val safeResp = UserDisplayNameResolver.resolveDisplayName(
                        candidateName = cleaned.responsibleName,
                        knownUid = cleaned.responsibleUid,
                        resolvedProfiles = userNames
                    )
                    cleaned.copy(
                        responsibleName = if (cleaned.responsibleUid.isBlank() && cleaned.responsibleName.isBlank()) "Sin registrar"
                        else if (safeResp == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else safeResp
                    )
                }
            } else emptyList()

            val evolutionEvents = if (needEvolution) {
                buildTreatmentEvolutionTimeline(
                    treatments = candidateTreatments,
                    enrichedMap = treatmentMap,
                    plansByTreatment = plansByTreatment,
                    adminLogs = adminLogs,
                    stockMovements = stockMovements,
                    auditLogs = auditLogs,
                    medSpecMap = medSpecMap,
                    userNames = userNames,
                    options = options
                )
            } else emptyList()

            val financialNote = if (options.includeFinancialInfo) {
                "Los tratamientos farmacológicos de MedFamily no almacenan precios o facturas propias; los costos financieros están disponibles en el módulo de Terapias cuando el usuario tiene permiso para ver costos."
            } else ""

            val nowMs = System.currentTimeMillis()
            val generatedDisplay = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(nowMs))
            val generatedIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(nowMs))

            val filterSummary = when (scope) {
                TreatmentExportScope.SINGLE_TREATMENT -> candidateTreatments.first().let {
                    "Tratamiento: ${it.nombre} · Paciente: ${it.patientName.ifBlank { patientsById[it.patientId]?.nombre ?: "—" }}"
                }
                TreatmentExportScope.MULTIPLE_TREATMENTS ->
                    "${enrichedTreatments.size} tratamiento(s) seleccionado(s)"
                TreatmentExportScope.BY_PATIENT -> {
                    val p = patientsById[targetPatientId]
                    "Paciente: ${p?.nombre ?: targetPatientId}"
                }
                TreatmentExportScope.ALL_ACCESSIBLE -> "Cuenta actual (${enrichedTreatments.size} tratamiento(s) autorizados)"
            }

            val resolvedGeneratorName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = userNames[uid],
                knownUid = uid,
                resolvedProfiles = userNames
            ).let { if (it == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario autenticado" else it }

            TreatmentExportDocument(
                documentId = UUID.randomUUID().toString(),
                title = when (scope) {
                    TreatmentExportScope.SINGLE_TREATMENT -> "Tratamiento: ${enrichedTreatments.first().nombre}"
                    TreatmentExportScope.MULTIPLE_TREATMENTS -> "Tratamientos seleccionados (${enrichedTreatments.size})"
                    TreatmentExportScope.BY_PATIENT -> "Tratamientos de ${patientsById[targetPatientId]?.nombre ?: "Paciente"}"
                    TreatmentExportScope.ALL_ACCESSIBLE -> "Tratamientos médicos registrados"
                },
                subtitle = if (options.summaryOnly) "Resumen ejecutivo de tratamientos" else "Plan terapéutico completo, dosificación, horarios y evolución",
                scope = scope,
                scopeLabel = scope.label,
                patientFilterSummary = filterSummary,
                generatedAtDisplay = generatedDisplay,
                generatedAtIso = generatedIso,
                generatedByName = resolvedGeneratorName,
                generatedByUid = uid,
                appVersion = appVersion,
                treatments = enrichedTreatments,
                options = options,
                administrations = administrations,
                reversionsAndEvolution = evolutionEvents,
                financialNote = financialNote
            )
        }
    }

    suspend fun loadMedicalHistoryExportDocument(
        context: Context,
        repository: FirebaseRepository,
        therapyRepo: TherapyRepository,
        scope: MedicalHistoryExportScope,
        primaryPatientId: String,
        selectedPatientIds: Set<String> = emptySet(),
        targetTreatmentId: String = "",
        startDateIso: String = "",
        endDateIso: String = ""
    ): Result<MedicalHistoryExportDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = repository.getCurrentUserId()
                ?: throw IllegalStateException("Debes iniciar sesión para exportar el historial médico.")
            val appVersion = resolveAppVersion(context)
            val permsMap = loadPermissionsMap(repository, uid)

            val allAuthorizedPatients = ExportPermissionGuard.filterAuthorizedPatients(
                patients = repository.getAuthorizedPatientsForUser(includeArchived = false),
                permsMap = permsMap,
                currentUid = uid
            )
            if (allAuthorizedPatients.isEmpty()) {
                throw SecurityException("No existen pacientes con permisos autorizados para exportar.")
            }
            val authPatMap = allAuthorizedPatients.associateBy { it.patientId }

            val targetPatients: List<Patient> = when (scope) {
                MedicalHistoryExportScope.MULTIPLE_PATIENTS -> {
                    val pickedIds = selectedPatientIds.filter { it in authPatMap }.distinct()
                    if (pickedIds.size != selectedPatientIds.size) {
                        throw SecurityException("Uno o más pacientes seleccionados exceden tus permisos autorizados.")
                    }
                    if (pickedIds.isEmpty()) {
                        throw IllegalStateException("Selecciona al menos un paciente autorizado para exportar.")
                    }
                    pickedIds.mapNotNull { authPatMap[it] }
                }
                else -> {
                    val p = authPatMap[primaryPatientId]
                        ?: throw SecurityException("No cuentas con permisos para exportar el historial de este paciente.")
                    listOf(p)
                }
            }

            if (scope == MedicalHistoryExportScope.BY_DATE_RANGE) {
                require(startDateIso.isNotBlank() && endDateIso.isNotBlank()) {
                    "Selecciona ambas fechas (Desde y Hasta) para exportar por período."
                }
                require(startDateIso <= endDateIso) {
                    "La fecha inicial no puede ser posterior a la fecha final."
                }
            }

            val allAuthorizedTreatments = loadAllAccessibleTreatments(repository, uid, permsMap, includeArchived = true)
            val targetPatientIdsSet = targetPatients.map { it.patientId }.toSet()
            val targetPatientNamesSet = targetPatients.map { it.nombre.trim().lowercase(Locale.ROOT) }.toSet()

            var matchedTreatments = allAuthorizedTreatments.filter { tr ->
                (tr.patientId.isNotBlank() && tr.patientId in targetPatientIdsSet) ||
                    (tr.patientId.isBlank() && tr.patientName.trim().lowercase(Locale.ROOT) in targetPatientNamesSet)
            }

            if (scope == MedicalHistoryExportScope.SPECIFIC_TREATMENT) {
                require(targetTreatmentId.isNotBlank()) { "Selecciona un tratamiento específico para exportar su historial." }
                matchedTreatments = matchedTreatments.filter { it.treatmentId == targetTreatmentId }
                if (matchedTreatments.isEmpty()) {
                    val direct = repository.getTreatment(targetTreatmentId)
                    if (direct == null || !ExportPermissionGuard.canExportTreatment(direct, permsMap, uid)) {
                        throw SecurityException("No cuentas con permisos para exportar el historial de ese tratamiento.")
                    }
                    matchedTreatments = listOf(direct)
                }
            }

            val enrichedTreatments = if (matchedTreatments.isNotEmpty()) {
                enrichTreatments(repository, matchedTreatments)
            } else emptyList()

            val rangeStart = if (scope == MedicalHistoryExportScope.BY_DATE_RANGE) startDateIso else ""
            val rangeEnd = if (scope == MedicalHistoryExportScope.BY_DATE_RANGE) endDateIso else ""

            val (medLogs, adminLogs, stockMovements) = coroutineScope {
                val medLogsDef = matchedTreatments.map { tr ->
                    async {
                        if (!ExportPermissionGuard.canViewFamilyHistoryLogs(tr.familyId, permsMap)) {
                            emptyList<MedicationLog>()
                        } else {
                            runCatching {
                                repository.getMedicationLogsForPeriodOptimized(
                                    treatmentId = tr.treatmentId,
                                    familyId = tr.familyId,
                                    startDate = rangeStart,
                                    endDate = rangeEnd
                                )
                            }.getOrDefault(emptyList())
                        }
                    }
                }
                val adminLogsDef = async {
                    runCatching {
                        repository.getAdministrationLogsForReportPaged()
                    }.getOrDefault(emptyList())
                }
                val famIds = (matchedTreatments.mapNotNull { it.familyId.takeIf { f -> f.isNotBlank() } } +
                    targetPatients.mapNotNull { it.familyId.takeIf { f -> f.isNotBlank() } }).distinct()
                val personalTids = matchedTreatments.filter { it.familyId.isBlank() }.map { it.treatmentId }
                val movementsDef = async {
                    runCatching {
                        repository.getStockMovementsForReportPaged(famIds, personalTids)
                    }.getOrDefault(emptyList())
                }

                Triple(
                    medLogsDef.awaitAll().flatten().distinctBy { it.logId },
                    adminLogsDef.await(),
                    movementsDef.await()
                )
            }

            val treatmentIdsSet = matchedTreatments.map { it.treatmentId }.toSet()
            val treatmentMap = enrichedTreatments.associateBy { it.treatmentId }
            val medSpecMap = enrichedTreatments
                .flatMap { tr -> tr.medications.map { m -> m.medicationId to m } }
                .toMap()

            val filteredAdminLogs = adminLogs.filter { al ->
                val matchesScope = when (scope) {
                    MedicalHistoryExportScope.SPECIFIC_TREATMENT -> al.treatmentId == targetTreatmentId
                    else -> al.treatmentId in treatmentIdsSet || al.patientId in targetPatientIdsSet
                }
                val inPeriod = if (rangeStart.isNotBlank() && rangeEnd.isNotBlank()) {
                    al.scheduledDate in rangeStart..rangeEnd
                } else true
                matchesScope && inPeriod
            }

            val actorUids = buildSet {
                add(uid)
                medLogs.forEach { if (it.userId.isNotBlank()) add(it.userId) }
                filteredAdminLogs.forEach {
                    if (it.recordedByUid.isNotBlank()) add(it.recordedByUid)
                    if (it.userId.isNotBlank()) add(it.userId)
                }
            }.toList()
            val userNames = if (actorUids.isNotEmpty()) {
                runCatching { repository.getUserNames(actorUids) }.getOrDefault(emptyMap())
            } else emptyMap()

            val combinedAdmins = buildChronologicalAdministrations(
                medLogs = medLogs,
                adminLogs = filteredAdminLogs,
                treatmentMap = treatmentMap,
                medSpecMap = medSpecMap,
                userNames = userNames,
                patientsById = authPatMap
            )

            val matchedMovements = stockMovements.filter { mv ->
                val trOk = mv.treatmentId in treatmentIdsSet
                val patOk = if (rangeStart.isNotBlank() && rangeEnd.isNotBlank()) {
                    mv.fecha.isNotBlank() && mv.fecha in rangeStart..rangeEnd
                } else true
                val isRevOrMod = mv.accion.contains("reversion", ignoreCase = true) ||
                    mv.accion.contains("revert", ignoreCase = true) ||
                    mv.observaciones.contains("reversion", ignoreCase = true) ||
                    mv.observaciones.contains("correcc", ignoreCase = true) ||
                    mv.accion.contains("modif", ignoreCase = true)
                trOk && patOk && isRevOrMod
            }

            val corrections = buildCorrectionsList(
                adminLogs = filteredAdminLogs,
                stockMovements = matchedMovements,
                medSpecMap = medSpecMap,
                userNames = userNames
            )

            val therapySummaries = if (scope == MedicalHistoryExportScope.MEDICATION_ADMINISTRATIONS ||
                scope == MedicalHistoryExportScope.SPECIFIC_TREATMENT
            ) {
                emptyList()
            } else {
                loadAuthorizedTherapySummaries(therapyRepo, targetPatients, permsMap, rangeStart, rangeEnd)
            }

            val exportedPatients = targetPatients.map { p ->
                val completedMerged = if (scope == MedicalHistoryExportScope.BY_DATE_RANGE) {
                    p.completedTreatments.filter { ct ->
                        val d = ct.completedDate.ifBlank { ct.startDate }
                        d.isBlank() || (d in rangeStart..rangeEnd)
                    }
                } else p.completedTreatments
                ExportedPatientRecord(
                    patientId = p.patientId,
                    familyId = p.familyId,
                    userId = p.userId,
                    nombre = p.nombre,
                    fechaNacimiento = p.fechaNacimiento,
                    sexo = p.sexo,
                    parentesco = p.parentesco,
                    grupoSanguineo = p.grupoSanguineo,
                    telefono = p.telefono,
                    email = p.email,
                    alergias = p.alergias,
                    condicionesMedicas = p.condicionesMedicas,
                    observaciones = p.observaciones,
                    completedTreatments = completedMerged
                )
            }

            val nowMs = System.currentTimeMillis()
            val generatedDisplay = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(nowMs))
            val generatedIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(nowMs))

            val periodDesc = when {
                rangeStart.isNotBlank() && rangeEnd.isNotBlank() ->
                    "Del ${DateTimeUtils.formatDateDisplay(rangeStart)} al ${DateTimeUtils.formatDateDisplay(rangeEnd)}"
                scope == MedicalHistoryExportScope.SPECIFIC_TREATMENT ->
                    "Tratamiento: ${enrichedTreatments.firstOrNull()?.nombre ?: targetTreatmentId}"
                else -> "Historial completo registrado"
            }

            val title = when (scope) {
                MedicalHistoryExportScope.MULTIPLE_PATIENTS ->
                    "Historial médico multifamiliar (${exportedPatients.size} pacientes)"
                MedicalHistoryExportScope.SPECIFIC_TREATMENT ->
                    "Historial de tratamiento: ${enrichedTreatments.firstOrNull()?.nombre ?: "Tratamiento"}"
                MedicalHistoryExportScope.MEDICATION_ADMINISTRATIONS ->
                    "Historial de administraciones: ${targetPatients.first().nombre}"
                MedicalHistoryExportScope.BY_DATE_RANGE ->
                    "Historial médico (${targetPatients.first().nombre})"
                MedicalHistoryExportScope.FULL_PATIENT ->
                    "Historial médico completo: ${targetPatients.first().nombre}"
            }

            MedicalHistoryExportDocument(
                documentId = UUID.randomUUID().toString(),
                title = title,
                subtitle = "Trazabilidad clínica, tratamientos y registro cronológico",
                scope = scope,
                scopeLabel = scope.label,
                periodLabel = periodDesc,
                startDateIso = rangeStart,
                endDateIso = rangeEnd,
                generatedAtDisplay = generatedDisplay,
                generatedAtIso = generatedIso,
                generatedByName = userNames[uid].orEmpty().ifBlank { "Usuario autenticado" },
                generatedByUid = uid,
                appVersion = appVersion,
                patients = exportedPatients,
                treatments = enrichedTreatments,
                administrations = combinedAdmins,
                corrections = corrections,
                therapies = therapySummaries
            )
        }
    }

    private suspend fun loadPermissionsMap(
        repository: FirebaseRepository,
        uid: String
    ): Map<String, EffectiveFamilyPermissionContext> {
        val permsMap = runCatching { repository.getAllMyFamilyPermissions() }.getOrDefault(emptyMap()).toMutableMap()
        val primaryFid = runCatching { repository.getUserFamilyId() }.getOrDefault("")
        if (primaryFid.isNotBlank() && primaryFid !in permsMap) {
            runCatching { repository.getEffectiveFamilyPermissions(primaryFid, uid) }.getOrNull()?.let {
                permsMap[primaryFid] = it
            }
        }
        return permsMap
    }

    private suspend fun loadAllAccessibleTreatments(
        repository: FirebaseRepository,
        uid: String,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        includeArchived: Boolean
    ): List<Treatment> {
        val active = runCatching { repository.getAllTreatments() }.getOrDefault(emptyList())
        val extra = if (includeArchived) {
            val allFamIds = permsMap.keys.filter { it.isNotBlank() }.distinct()
            runCatching { repository.getAllArchivedTreatmentsForUser(uid, allFamIds) }.getOrDefault(emptyList())
        } else emptyList()
        return ExportPermissionGuard.filterAuthorizedTreatments(
            treatments = (active + extra).distinctBy { it.treatmentId },
            permsMap = permsMap,
            currentUid = uid
        )
    }

    private data class TreatmentHistoryFetchBundle(
        val plansByTreatment: Map<String, List<AdministrationPlan>>,
        val medLogs: List<MedicationLog>,
        val adminLogs: List<AdministrationLog>,
        val stockMovements: List<StockMovement>,
        val auditLogs: List<AuditLog>
    )

    private suspend fun enrichTreatments(
        repository: FirebaseRepository,
        treatments: List<Treatment>,
        plansOverrideByTreatment: Map<String, List<AdministrationPlan>>? = null,
        medLogsForBackfill: List<MedicationLog> = emptyList(),
        adminLogsForBackfill: List<AdministrationLog> = emptyList(),
        patientsById: Map<String, Patient> = emptyMap(),
        familiesMap: Map<String, Family> = emptyMap(),
        permsMap: Map<String, EffectiveFamilyPermissionContext> = emptyMap(),
        currentUid: String = "",
        userNames: Map<String, String> = emptyMap(),
        options: TreatmentExportOptions = TreatmentExportOptions(),
        today: LocalDate = LocalDate.now()
    ): List<ExportedTreatmentRecord> = coroutineScope {
        val medsByTreatmentDeferred = treatments.associate { tr ->
            tr.treatmentId to async {
                runCatching { repository.getTreatmentMedicationsIncludingArchived(tr.treatmentId, tr.familyId) }
                    .getOrDefault(emptyList())
            }
        }
        val fallbackPlans = if (plansOverrideByTreatment == null) {
            runCatching { repository.getAdministrationPlansForReportPaged() }.getOrDefault(emptyList())
        } else emptyList()
        val medsByTreatment = medsByTreatmentDeferred.mapValues { it.value.await() }
        val allMedIds = medsByTreatment.values.flatten().map { it.medicationId }.filter { it.isNotBlank() }.distinct()
        val familyByMedId = medsByTreatment.values.flatten()
            .filter { it.medicationId.isNotBlank() }
            .associate { it.medicationId to it.familyId }
        val schedulesByMed = if (allMedIds.isNotEmpty()) {
            runCatching { repository.getSchedulesForMedications(allMedIds, familyIdByMedId = familyByMedId) }.getOrDefault(emptyMap())
        } else emptyMap()

        val logsByTr = medLogsForBackfill.groupBy { it.treatmentId }
        val adminLogsByTr = adminLogsForBackfill.groupBy { it.treatmentId }
        val dateTimeFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

        treatments.map { tr ->
            val meds = medsByTreatment[tr.treatmentId].orEmpty()
            val trPlans = plansOverrideByTreatment?.get(tr.treatmentId)
                ?: fallbackPlans.filter { it.treatmentId == tr.treatmentId }
            val exportedMeds = meds.map { med ->
                buildExportedMedication(
                    med = med,
                    schedules = schedulesByMed[med.medicationId].orEmpty(),
                    plans = trPlans.filter { it.medicationId == med.medicationId },
                    treatment = tr,
                    options = options
                )
            }.toMutableList()

            // Conservar medicamentos eliminados físicamente si todavía existen en el historial de tomas
            val knownMedIds = exportedMeds.map { it.medicationId }.toSet()
            val orphanMedLogs = logsByTr[tr.treatmentId].orEmpty()
                .filter { it.medicationId.isNotBlank() && it.medicationId !in knownMedIds }
                .groupBy { it.medicationId }
            orphanMedLogs.forEach { (missingMedId, mLogs) ->
                val sample = mLogs.firstOrNull()
                val restoredName = sample?.medicationName?.takeIf { it.isNotBlank() } ?: "Medicamento eliminado (con historial)"
                val restoredTipo = sample?.medicationType?.takeIf { it.isNotBlank() } ?: "otros"
                val earliestDate = mLogs.mapNotNull { it.fecha.takeIf { d -> d.isNotBlank() } }.minOrNull().orEmpty()
                val latestDate = mLogs.mapNotNull { it.fecha.takeIf { d -> d.isNotBlank() } }.maxOrNull().orEmpty()
                exportedMeds.add(
                    ExportedTreatmentMedication(
                        medicationId = missingMedId,
                        nombre = restoredName,
                        tipo = restoredTipo,
                        presentacion = MedicationIconCatalog.formDisplayName(restoredTipo),
                        unidadMedida = restoredTipo,
                        dosisPrescrita = 0.0,
                        cantidadPorToma = 0.0,
                        frecuencia = "Registro histórico",
                        stockActual = 0.0,
                        stockMinimo = 0.0,
                        archived = true,
                        modalityCode = "HISTORICAL",
                        modalityLabel = "Histórico (eliminado del catálogo)",
                        planVersion = 1,
                        effectiveFromDate = earliestDate,
                        effectiveUntilDate = latestDate.takeIf { it.isNotBlank() },
                        daysOfWeekLabels = emptyList(),
                        schedules = emptyList(),
                        phases = emptyList(),
                        customEntries = emptyList(),
                        prnDetails = null,
                        planVersions = emptyList(),
                        concentracion = "",
                        viaAdministracion = MedicationDetailFormatter.inferRouteFromMetadata(restoredTipo, ""),
                        fechaInicio = earliestDate,
                        fechaFin = latestDate,
                        indicaciones = "",
                        observaciones = if (options.includeObservations) "Medicamento eliminado posteriormente; se conservan todos sus registros históricos." else "",
                        estadoMedicamento = "Eliminado (con historial)"
                    )
                )
            }
            adminLogsByTr[tr.treatmentId].orEmpty()
                .filter { it.medicationId.isNotBlank() && it.medicationId !in exportedMeds.map { m -> m.medicationId }.toSet() }
                .groupBy { it.medicationId }
                .forEach { (missingMedId, aLogs) ->
                    val sample = aLogs.first()
                    val unitLbl = ExportPermissionGuard.unitDisplay(sample.unit, sample.customUnit)
                    val earliestDate = aLogs.mapNotNull { it.scheduledDate.takeIf { d -> d.isNotBlank() } }.minOrNull().orEmpty()
                    val latestDate = aLogs.mapNotNull { it.scheduledDate.takeIf { d -> d.isNotBlank() } }.maxOrNull().orEmpty()
                    exportedMeds.add(
                        ExportedTreatmentMedication(
                            medicationId = missingMedId,
                            nombre = "Medicamento eliminado (con historial)",
                            tipo = "otros",
                            presentacion = unitLbl,
                            unidadMedida = unitLbl,
                            dosisPrescrita = sample.prescribedQuantity,
                            cantidadPorToma = sample.prescribedQuantity,
                            frecuencia = "Registro histórico",
                            stockActual = 0.0,
                            stockMinimo = 0.0,
                            archived = true,
                            modalityCode = "HISTORICAL",
                            modalityLabel = "Histórico (eliminado del catálogo)",
                            planVersion = sample.planVersion,
                            effectiveFromDate = earliestDate,
                            effectiveUntilDate = latestDate.takeIf { it.isNotBlank() },
                            daysOfWeekLabels = emptyList(),
                            schedules = emptyList(),
                            phases = emptyList(),
                            customEntries = emptyList(),
                            prnDetails = null,
                            planVersions = emptyList(),
                            concentracion = "",
                            viaAdministracion = "",
                            fechaInicio = earliestDate,
                            fechaFin = latestDate,
                            indicaciones = "",
                            observaciones = if (options.includeObservations) "Medicamento eliminado posteriormente; registros de dosis preservados." else "",
                            estadoMedicamento = "Eliminado (con historial)"
                        )
                    )
                }

            val patientObj = patientsById[tr.patientId]
            val birthDateIfAllowed = if (ExportPermissionGuard.canViewPatientBirthDate(patientObj, permsMap, currentUid)) {
                patientObj?.fechaNacimiento.orEmpty()
            } else ""

            val creatorUid = tr.createdBy.ifBlank { tr.ownerId.ifBlank { tr.userId } }
            val resolvedCreator = UserDisplayNameResolver.resolveDisplayName(
                candidateName = null,
                knownUid = creatorUid,
                resolvedProfiles = userNames
            ).let { if (it == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else it }

            val resolvedFinalizer = if (tr.finalizedBy.isNotBlank()) {
                UserDisplayNameResolver.resolveDisplayName(null, tr.finalizedBy, userNames)
                    .let { if (it == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else it }
            } else ""

            val resolvedReopener = if (tr.reopenedBy.isNotBlank()) {
                UserDisplayNameResolver.resolveDisplayName(null, tr.reopenedBy, userNames)
                    .let { if (it == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else it }
            } else ""

            val familyLabel = if (tr.familyId.isNotBlank()) {
                familiesMap[tr.familyId]?.name?.takeIf { it.isNotBlank() } ?: "Familia vinculada"
            } else "Personal (privado)"

            val startLocal = TreatmentTimeCalculator.parseDate(tr.fechaInicio)
            val endLocal = TreatmentTimeCalculator.effectiveEndDate(tr, today)
            val totalCalendarDays = if (startLocal != null && !endLocal.isBefore(startLocal)) {
                ChronoUnit.DAYS.between(startLocal, endLocal).coerceAtLeast(0L)
            } else 0L
            val effDays = if (startLocal != null && !endLocal.isBefore(startLocal)) {
                TreatmentTimeCalculator.effectiveDays(startLocal, endLocal, tr.suspensions)
            } else 0L
            val suspDays = (totalCalendarDays - effDays).coerceAtLeast(0L)

            val createdDisplay = if (tr.createdAt > 0L) {
                runCatching {
                    Instant.ofEpochMilli(tr.createdAt)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDateTime()
                        .format(dateTimeFmt)
                }.getOrDefault("")
            } else ""

            val assignedSafe = tr.assignedMemberNames.filterNot { UserDisplayNameResolver.isLikelyRawUid(it) }

            ExportedTreatmentRecord(
                treatmentId = tr.treatmentId,
                familyId = tr.familyId,
                userId = tr.userId,
                ownerId = tr.ownerId,
                patientId = tr.patientId,
                patientName = tr.patientName.ifBlank { patientObj?.nombre.orEmpty() },
                nombre = tr.nombre,
                tipoTratamiento = tr.tipoTratamiento,
                description = if (options.includeObservations) tr.description else "",
                estado = tr.estado,
                fechaInicio = tr.fechaInicio,
                fechaFin = tr.fechaFin,
                completedDate = tr.completedDate,
                completedTime = tr.completedTime,
                completionDurationText = tr.completionDurationText,
                completionPercentage = tr.completionPercentage,
                responsibleProfessional = if (options.includeProfessionalInfo) tr.responsibleProfessional else "",
                assignedMemberNames = assignedSafe,
                notas = if (options.includeObservations) tr.notas else "",
                suspendReason = if (options.includeObservations) tr.suspendReason else "",
                archived = tr.archived,
                medications = exportedMeds,
                patientBirthDate = birthDateIfAllowed,
                familyName = familyLabel,
                creatorName = resolvedCreator,
                createdAtMillis = tr.createdAt,
                createdAtDisplay = createdDisplay,
                duracionCalendario = if (startLocal != null && !endLocal.isBefore(startLocal)) TreatmentTimeCalculator.calendarText(tr, today) else "",
                duracionEfectiva = if (startLocal != null && !endLocal.isBefore(startLocal)) TreatmentTimeCalculator.formatTotalDays(effDays) else "",
                tiempoSuspensionAcumulado = if (suspDays > 0L) TreatmentTimeCalculator.formatTotalDays(suspDays) else "0 días",
                suspensionsCount = tr.suspensions.size,
                finalizedAt = tr.finalizedAt,
                finalizedByName = resolvedFinalizer,
                finalizationReason = if (options.includeObservations) tr.finalizationReason else "",
                reopenedAt = tr.reopenedAt,
                reopenedByName = resolvedReopener,
                financialSummary = if (options.includeFinancialInfo) "No aplica (sin costos registrados en tratamientos)" else ""
            )
        }
    }

    internal fun buildTreatmentEvolutionTimeline(
        treatments: List<Treatment>,
        enrichedMap: Map<String, ExportedTreatmentRecord>,
        plansByTreatment: Map<String, List<AdministrationPlan>>,
        adminLogs: List<AdministrationLog>,
        stockMovements: List<StockMovement>,
        auditLogs: List<AuditLog>,
        medSpecMap: Map<String, ExportedTreatmentMedication>,
        userNames: Map<String, String>,
        options: TreatmentExportOptions
    ): List<ExportedTreatmentEvolutionEvent> {
        val events = mutableListOf<ExportedTreatmentEvolutionEvent>()
        val zone = ZoneId.systemDefault()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

        fun fmtDate(millis: Long): String = if (millis > 0L) {
            runCatching { Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString() }.getOrDefault("")
        } else ""

        fun fmtTime(millis: Long): String = if (millis > 0L) {
            runCatching { Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().format(timeFmt) }.getOrDefault("")
        } else ""

        fun safeName(candidate: String?, uid: String): String =
            UserDisplayNameResolver.resolveDisplayName(candidate, uid, userNames)
                .let { if (it == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else it }

        treatments.forEach { tr ->
            val enr = enrichedMap[tr.treatmentId]
            val trName = tr.nombre.ifBlank { "Tratamiento" }
            if (tr.createdAt > 0L || tr.fechaInicio.isNotBlank()) {
                events.add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "tr_create_${tr.treatmentId}",
                        treatmentId = tr.treatmentId,
                        treatmentName = trName,
                        date = fmtDate(tr.createdAt).ifBlank { tr.fechaInicio },
                        time = fmtTime(tr.createdAt),
                        category = "Creación",
                        entityName = trName,
                        previousState = "—",
                        newState = "Creado (inicio: ${tr.fechaInicio.ifBlank { "sin fecha" }})",
                        reason = if (options.includeObservations) tr.description else "",
                        responsibleName = enr?.creatorName ?: safeName(null, tr.createdBy.ifBlank { tr.ownerId.ifBlank { tr.userId } }),
                        source = "treatments"
                    )
                )
            }
            tr.suspensions.forEachIndexed { idx, s ->
                if (s.fromDate.isNotBlank()) {
                    events.add(
                        ExportedTreatmentEvolutionEvent(
                            eventId = "tr_susp_${tr.treatmentId}_$idx",
                            treatmentId = tr.treatmentId,
                            treatmentName = trName,
                            date = s.fromDate,
                            time = "",
                            category = "Suspensión",
                            entityName = trName,
                            previousState = "Activo",
                            newState = if (s.indefinite) "Suspendido (indefinido)" else "Suspendido hasta ${s.toDate.ifBlank { "sin fecha" }}",
                            reason = if (options.includeObservations) s.reason else "",
                            responsibleName = enr?.creatorName ?: "Sistema",
                            source = "treatments"
                        )
                    )
                }
                if (!s.indefinite && s.toDate.isNotBlank()) {
                    events.add(
                        ExportedTreatmentEvolutionEvent(
                            eventId = "tr_react_${tr.treatmentId}_$idx",
                            treatmentId = tr.treatmentId,
                            treatmentName = trName,
                            date = s.toDate,
                            time = "",
                            category = "Reactivación prevista",
                            entityName = trName,
                            previousState = "Suspendido",
                            newState = "Reanudación",
                            reason = if (options.includeObservations) s.reason else "",
                            responsibleName = enr?.creatorName ?: "Sistema",
                            source = "treatments"
                        )
                    )
                }
            }
            if (tr.finalizedAt.isNotBlank()) {
                events.add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "tr_fin_${tr.treatmentId}",
                        treatmentId = tr.treatmentId,
                        treatmentName = trName,
                        date = tr.finalizedAt.take(10),
                        time = "",
                        category = "Finalización",
                        entityName = trName,
                        previousState = "En curso",
                        newState = tr.estado,
                        reason = if (options.includeObservations) tr.finalizationReason else "",
                        responsibleName = enr?.finalizedByName?.ifBlank { "Usuario registrado" } ?: safeName(null, tr.finalizedBy),
                        source = "treatments"
                    )
                )
            }
            if (tr.completedDate.isNotBlank() && tr.completedDate != tr.finalizedAt.take(10)) {
                events.add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "tr_comp_${tr.treatmentId}",
                        treatmentId = tr.treatmentId,
                        treatmentName = trName,
                        date = tr.completedDate,
                        time = tr.completedTime,
                        category = "Finalización (Completado)",
                        entityName = trName,
                        previousState = "En curso",
                        newState = "Completado (${tr.completionPercentage}%)",
                        reason = "",
                        responsibleName = safeName(tr.completedByName, tr.completedByUid),
                        source = "treatments"
                    )
                )
            }
            if (tr.reopenedAt.isNotBlank()) {
                events.add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "tr_reopen_${tr.treatmentId}",
                        treatmentId = tr.treatmentId,
                        treatmentName = trName,
                        date = tr.reopenedAt.take(10),
                        time = "",
                        category = "Reactivación / Reapertura",
                        entityName = trName,
                        previousState = "Finalizado",
                        newState = "Activo",
                        reason = "",
                        responsibleName = enr?.reopenedByName?.ifBlank { "Propietario" } ?: safeName(null, tr.reopenedBy),
                        source = "treatments"
                    )
                )
            }
            // Cambios de plan de dosificación y horarios
            plansByTreatment[tr.treatmentId].orEmpty()
                .filter { it.version > 1 || it.changeReason.isNotBlank() }
                .forEach { pv ->
                    val medName = medSpecMap[pv.medicationId]?.nombre ?: "Medicamento"
                    events.add(
                        ExportedTreatmentEvolutionEvent(
                            eventId = "plan_${pv.planId}",
                            treatmentId = tr.treatmentId,
                            treatmentName = trName,
                            date = pv.effectiveFromDate.ifBlank { fmtDate(pv.createdAt) },
                            time = fmtTime(pv.createdAt),
                            category = "Cambio de horarios / dosis",
                            entityName = medName,
                            previousState = if (pv.version > 1) "Plan v${pv.version - 1}" else "Inicial",
                            newState = "Plan v${pv.version} (${ExportPermissionGuard.modalityLabel(pv.modality)})",
                            reason = if (options.includeObservations) pv.changeReason else "",
                            responsibleName = safeName(null, pv.createdByUid),
                            source = "administration_plans"
                        )
                    )
                }
        }

        if (options.includeReversions) {
            adminLogs.filter { !it.correctsLogId.isNullOrBlank() }.forEach { al ->
                val trName = enrichedMap[al.treatmentId]?.nombre ?: "Tratamiento"
                val medName = medSpecMap[al.medicationId]?.nombre ?: "Medicamento"
                events.add(
                    ExportedTreatmentEvolutionEvent(
                        eventId = "rev_adm_${al.logId}",
                        treatmentId = al.treatmentId,
                        treatmentName = trName,
                        date = fmtDate(al.createdAt).ifBlank { al.scheduledDate },
                        time = fmtTime(al.createdAt).ifBlank { al.scheduledTime },
                        category = "Reversión / Corrección",
                        entityName = medName,
                        previousState = "Registro anterior corregido",
                        newState = "${al.status.name} (${ExportPermissionGuard.formatQuantity(al.administeredQuantity)} ${ExportPermissionGuard.unitDisplay(al.unit, al.customUnit)})",
                        reason = if (options.includeObservations) listOf(al.deviationReason, al.notes).filter { it.isNotBlank() }.joinToString(" · ") else "",
                        responsibleName = safeName(null, al.recordedByUid.ifBlank { al.userId }),
                        source = "administration_logs"
                    )
                )
            }
            stockMovements.forEach { mv ->
                val isRev = mv.accion.contains("reversion", true) || mv.accion.contains("revert", true) || mv.tipoMovimiento.contains("REVERSION", true)
                val isMod = mv.accion.contains("modif", true) || mv.accion.contains("archiv", true) || mv.accion.contains("elimin", true) || mv.observaciones.contains("correcc", true)
                if (isRev || isMod) {
                    val trName = enrichedMap[mv.treatmentId]?.nombre ?: "Tratamiento"
                    events.add(
                        ExportedTreatmentEvolutionEvent(
                            eventId = "mv_${mv.movementId}",
                            treatmentId = mv.treatmentId,
                            treatmentName = trName,
                            date = mv.fecha,
                            time = mv.hora,
                            category = if (isRev) "Reversión" else StockMovementPolicy.actionDisplayTitle(mv),
                            entityName = mv.medicationName.ifBlank { medSpecMap[mv.medicationId]?.nombre ?: "Medicamento" },
                            previousState = mv.estadoAnterior.ifBlank { "—" },
                            newState = mv.estadoNuevo.ifBlank { "—" },
                            reason = if (options.includeObservations) mv.observaciones else "",
                            responsibleName = safeName(mv.usuarioResponsable, mv.userId),
                            source = "stock_movements"
                        )
                    )
                }
            }
        }

        val trIds = enrichedMap.keys
        val medIds = medSpecMap.keys
        auditLogs.filter { al ->
            al.entityId in trIds || al.entityId in medIds
        }.forEach { al ->
            if (!options.includeReversions && al.action.contains("revert", true)) return@forEach
            val trId = if (al.entityId in trIds) al.entityId else ""
            val trName = enrichedMap[trId]?.nombre ?: al.entityName.ifBlank { "Tratamiento" }
            events.add(
                ExportedTreatmentEvolutionEvent(
                    eventId = "audit_${al.auditId}",
                    treatmentId = trId,
                    treatmentName = trName,
                    date = fmtDate(al.timestamp),
                    time = fmtTime(al.timestamp),
                    category = al.action.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }.ifBlank { "Modificación" },
                    entityName = al.entityName.ifBlank { trName },
                    previousState = al.beforeState.ifBlank { "—" },
                    newState = al.afterState.ifBlank { "—" },
                    reason = if (options.includeObservations) listOf(al.reason, al.details).filter { it.isNotBlank() }.joinToString(" · ") else "",
                    responsibleName = safeName(al.userName, al.userId),
                    source = "audit_logs"
                )
            )
        }

        return events
            .distinctBy { it.eventId }
            .sortedWith(compareBy({ it.date }, { it.time }, { it.eventId }))
    }

    internal fun buildExportedMedication(
        med: TreatmentMedication,
        schedules: List<MedicationSchedule>,
        plans: List<AdministrationPlan>,
        treatment: Treatment? = null,
        options: TreatmentExportOptions = TreatmentExportOptions()
    ): ExportedTreatmentMedication {
        val sortedPlans = plans.sortedBy { it.version }
        val activePlan = sortedPlans.lastOrNull()
        val catalogPres = MedicationCatalog.byForm(med.tipo)
        val unitLabel = when {
            activePlan != null -> ExportPermissionGuard.unitDisplay(activePlan.unit, activePlan.customUnit)
            med.dosisUnidad.isNotBlank() -> med.dosisUnidad
            med.dispenseUnit.isNotBlank() -> med.dispenseUnit
            else -> catalogPres.dispenseUnit
        }
        val presentationLabel = buildString {
            append(MedicationIconCatalog.formDisplayName(med.tipo))
            if (activePlan?.presentation?.isNotBlank() == true &&
                !activePlan.presentation.equals(med.tipo, ignoreCase = true)
            ) {
                append(" (${activePlan.presentation})")
            }
        }

        val modalityCode = activePlan?.modality?.name ?: when {
            schedules.any { !it.diasSemana.contains("diario") && it.diasSemana.isNotEmpty() } -> DosingModality.INTERMITTENT.name
            else -> DosingModality.FIXED.name
        }
        val modalityLabel = activePlan?.let { ExportPermissionGuard.modalityLabel(it.modality) }
            ?: if (modalityCode == DosingModality.INTERMITTENT.name) "Dosis intermitente (horario clásico)"
            else "Dosis fija"

        val scheduleSlots = if (activePlan != null && activePlan.schedules.isNotEmpty() && schedules.isEmpty()) {
            activePlan.schedules.mapIndexed { idx, hhmm ->
                ExportedScheduleSlot(
                    scheduleId = "plan_${activePlan.planId}_$idx",
                    hora = hhmm,
                    ventanaFin = "",
                    dosis = activePlan.defaultQuantity ?: med.cantidadPorToma,
                    diasSemana = ExportPermissionGuard.isoDayNumbersToLabels(activePlan.daysOfWeek)
                )
            }
        } else {
            schedules.map { s ->
                ExportedScheduleSlot(
                    scheduleId = s.scheduleId,
                    hora = s.horaProgramada,
                    ventanaFin = s.ventanaFin,
                    dosis = s.dosis,
                    diasSemana = s.diasSemana
                )
            }
        }

        val phases = activePlan?.phases.orEmpty().map { ph ->
            ExportedDosePhase(
                phaseId = ph.phaseId,
                name = ph.name,
                startDate = ph.startDate,
                endDate = ph.endDate,
                quantity = ph.quantity,
                unitLabel = ExportPermissionGuard.unitDisplay(ph.unit, ph.customUnit),
                schedules = ph.schedules,
                daysOfWeekLabels = ExportPermissionGuard.isoDayNumbersToLabels(ph.daysOfWeek)
            )
        }

        val customEntries = activePlan?.customEntries.orEmpty()
            .sortedWith(compareBy({ it.date }, { it.time }))
            .map { ce ->
                ExportedCustomCalendarEntry(
                    entryId = ce.entryId,
                    date = ce.date,
                    time = ce.time,
                    quantity = ce.quantity,
                    unitLabel = ExportPermissionGuard.unitDisplay(ce.unit, ce.customUnit),
                    notes = ce.notes
                )
            }

        val prn = activePlan?.prnConfig?.let {
            ExportedPrnDetails(
                indication = it.indication,
                minIntervalMinutes = it.minIntervalMinutes,
                maxDailyQuantity = it.maxDailyQuantity
            )
        }

        val planVersions = sortedPlans.map { pv ->
            ExportedPlanVersion(
                planId = pv.planId,
                version = pv.version,
                modalityCode = pv.modality.name,
                modalityLabel = ExportPermissionGuard.modalityLabel(pv.modality),
                effectiveFromDate = pv.effectiveFromDate,
                effectiveUntilDate = pv.effectiveUntilDate,
                unitLabel = ExportPermissionGuard.unitDisplay(pv.unit, pv.customUnit),
                defaultQuantity = pv.defaultQuantity,
                changeReason = pv.changeReason,
                createdByUid = pv.createdByUid,
                createdAt = pv.createdAt,
                needsReview = pv.needsReview
            )
        }

        val concentracion = med.concentracion.trim().ifBlank {
            if (med.dosis > 0.0 && med.dosisUnidad.isBlank()) {
                "${ExportPermissionGuard.formatQuantity(med.dosis)} (registrada)"
            } else ""
        }
        val via = med.viaAdministracion.trim().ifBlank {
            MedicationDetailFormatter.inferRouteFromMetadata(med.tipo, activePlan?.presentation.orEmpty())
        }
        val medStartDate = activePlan?.effectiveFromDate?.takeIf { it.isNotBlank() }
            ?: treatment?.fechaInicio.orEmpty()
        val medEndDate = activePlan?.effectiveUntilDate?.takeIf { it.isNotBlank() }
            ?: treatment?.fechaFin.orEmpty()
        val indicParts = buildList {
            if (med.motivoUso.isNotBlank()) add("Motivo: ${med.motivoUso.trim()}")
            if (med.restriccionesUso.isNotBlank()) add("Restricciones: ${med.restriccionesUso.trim()}")
            activePlan?.prnConfig?.indication?.takeIf { it.isNotBlank() }?.let { add(it.trim()) }
            if (activePlan?.needsReview == true) add("Dosis pendiente de revisión manual")
        }
        val obsParts = if (options.includeObservations) {
            buildList {
                if (med.instruccionesEspeciales.isNotBlank()) add(med.instruccionesEspeciales.trim())
                activePlan?.changeReason?.takeIf { it.isNotBlank() }?.let { add("Prescripción: ${it.trim()}") }
                activePlan?.customEntries.orEmpty().mapNotNull { it.notes.trim().takeIf { n -> n.isNotBlank() } }.distinct().forEach { add(it) }
            }
        } else emptyList()
        val statusLabel = when {
            med.deletedAt != null -> "Eliminado (con historial)"
            med.archived || med.archivedByTreatment -> "Archivado"
            else -> "Activo"
        }

        return ExportedTreatmentMedication(
            medicationId = med.medicationId,
            nombre = med.nombre,
            tipo = med.tipo,
            presentacion = presentationLabel,
            unidadMedida = unitLabel,
            dosisPrescrita = activePlan?.defaultQuantity ?: med.dosis.takeIf { it > 0.0 } ?: med.cantidadPorToma,
            cantidadPorToma = med.cantidadPorToma,
            frecuencia = med.frecuencia,
            stockActual = med.stockActual,
            stockMinimo = med.stockMinimo,
            archived = med.archived || med.deletedAt != null,
            modalityCode = modalityCode,
            modalityLabel = modalityLabel,
            planVersion = activePlan?.version ?: 1,
            effectiveFromDate = activePlan?.effectiveFromDate.orEmpty(),
            effectiveUntilDate = activePlan?.effectiveUntilDate,
            daysOfWeekLabels = activePlan?.let { ExportPermissionGuard.isoDayNumbersToLabels(it.daysOfWeek) }
                ?: schedules.flatMap { it.diasSemana }.distinct(),
            schedules = scheduleSlots,
            phases = phases,
            customEntries = customEntries,
            prnDetails = prn,
            planVersions = planVersions,
            concentracion = concentracion,
            viaAdministracion = via,
            fechaInicio = medStartDate,
            fechaFin = medEndDate,
            indicaciones = indicParts.joinToString(" · "),
            observaciones = obsParts.joinToString(" · "),
            estadoMedicamento = statusLabel,
            deletedAtMillis = med.deletedAt
        )
    }

    private fun buildChronologicalAdministrations(
        medLogs: List<MedicationLog>,
        adminLogs: List<AdministrationLog>,
        treatmentMap: Map<String, ExportedTreatmentRecord>,
        medSpecMap: Map<String, ExportedTreatmentMedication>,
        userNames: Map<String, String>,
        patientsById: Map<String, Patient>
    ): List<ExportedAdministrationRecord> {
        val result = mutableListOf<ExportedAdministrationRecord>()
        val coveredKeys = mutableSetOf<String>()

        // 1. Primero preservar todos los registros de AdministrationLog (dosis exacta, PRN, desviaciones y cadena de correcciones)
        adminLogs.forEach { al ->
            val tr = treatmentMap[al.treatmentId]
            val medSpec = medSpecMap[al.medicationId]
            val patName = al.pacienteNombre.ifBlank {
                tr?.patientName ?: patientsById[al.patientId]?.nombre ?: "Paciente"
            }
            val unitLbl = ExportPermissionGuard.unitDisplay(al.unit, al.customUnit)
            val actualTime = if (al.administeredAt > 0L) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(al.administeredAt))
            } else al.scheduledTime
            val estadoLbl = when (al.status) {
                AdministrationStatus.TAKEN_AS_PRESCRIBED -> "Tomado según lo indicado"
                AdministrationStatus.TAKEN_DIFFERENT_DOSE -> "Tomado con dosis diferente"
                AdministrationStatus.NOT_TAKEN -> "No tomado"
                AdministrationStatus.PENDING -> "Pendiente"
                AdministrationStatus.CANCELLED -> "Cancelado"
            }
            val diffDose = al.status == AdministrationStatus.TAKEN_DIFFERENT_DOSE ||
                (al.prescribedQuantity > 0.0 && al.administeredQuantity > 0.0 &&
                    kotlin.math.abs(al.prescribedQuantity - al.administeredQuantity) > 0.0001)
            val reason = listOf(al.deviationReason, al.prnReason)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            val respName = userNames[al.recordedByUid].orEmpty()
                .ifBlank { userNames[al.userId].orEmpty() }

            coveredKeys.add("${al.treatmentId}|${al.medicationId}|${al.scheduledDate}|${al.scheduledTime}")
            result.add(
                ExportedAdministrationRecord(
                    logId = al.logId,
                    sourceSystem = "administration_log",
                    treatmentId = al.treatmentId,
                    treatmentName = tr?.nombre ?: al.treatmentId,
                    patientId = al.patientId.ifBlank { tr?.patientId.orEmpty() },
                    patientName = patName,
                    medicationId = al.medicationId,
                    medicationName = medSpec?.nombre ?: al.medicationId,
                    scheduledDate = al.scheduledDate,
                    scheduledTime = al.scheduledTime,
                    actualTime = actualTime,
                    administeredAtMillis = al.administeredAt,
                    estado = estadoLbl,
                    prescribedQuantity = al.prescribedQuantity,
                    administeredQuantity = al.administeredQuantity,
                    unitLabel = unitLbl,
                    isDifferentDose = diffDose,
                    isNotTaken = al.status == AdministrationStatus.NOT_TAKEN,
                    fueraDeHorario = false,
                    motivoORazon = reason,
                    observaciones = al.notes,
                    responsibleName = respName,
                    responsibleUid = al.recordedByUid.ifBlank { al.userId },
                    planId = al.planId,
                    planVersion = al.planVersion,
                    correctsLogId = al.correctsLogId,
                    supersededByLogId = al.supersededByLogId,
                    missedSource = if (al.status == AdministrationStatus.NOT_TAKEN) DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL else "",
                    isAutoMissed = false
                )
            )
        }

        // 2. Complementar con MedicationLog evitando duplicar exactamente el mismo slot salvo si aporta estado distinto/fuera de horario
        medLogs.forEach { ml ->
            val key = "${ml.treatmentId}|${ml.medicationId}|${ml.fecha}|${ml.horaProgramada}"
            if (key in coveredKeys) return@forEach
            val tr = treatmentMap[ml.treatmentId]
            val medSpec = medSpecMap[ml.medicationId]
            val slotMatch = medSpec?.schedules?.firstOrNull { it.scheduleId == ml.scheduleId || it.hora == ml.horaProgramada }
            val prescribedQty = slotMatch?.dosis ?: medSpec?.dosisPrescrita ?: 1.0
            val isMissedLog = ml.estado.equals("olvidado", true) || ml.estado.equals("no_tomado", true)
            val autoMissed = isMissedLog && DoseAutoClosurePolicy.isAutoMissed(ml)
            val estadoLbl = when (ml.estado.lowercase(Locale.ROOT)) {
                "tomado" -> "Tomado"
                "olvidado", "no_tomado" -> if (autoMissed) "No tomado (automático 24 h)" else "No tomado (manual)"
                "pendiente" -> "Pendiente"
                else -> ml.estado.replaceFirstChar { it.uppercase() }
            }
            val administeredQty = if (ml.estado.equals("tomado", ignoreCase = true)) prescribedQty else 0.0
            result.add(
                ExportedAdministrationRecord(
                    logId = ml.logId,
                    sourceSystem = "medication_log",
                    treatmentId = ml.treatmentId,
                    treatmentName = tr?.nombre ?: "Tratamiento",
                    patientId = tr?.patientId.orEmpty(),
                    patientName = tr?.patientName ?: "Paciente",
                    medicationId = ml.medicationId,
                    medicationName = ml.medicationName.ifBlank { medSpec?.nombre ?: "Medicamento" },
                    scheduledDate = ml.fecha,
                    scheduledTime = ml.horaProgramada,
                    actualTime = ml.horaReal.orEmpty().ifBlank { ml.horaProgramada },
                    administeredAtMillis = 0L,
                    estado = estadoLbl,
                    prescribedQuantity = prescribedQty,
                    administeredQuantity = administeredQty,
                    unitLabel = medSpec?.unidadMedida ?: "",
                    isDifferentDose = false,
                    isNotTaken = isMissedLog,
                    fueraDeHorario = ml.fueraDeHorario,
                    motivoORazon = ml.razon.orEmpty().ifBlank {
                        if (autoMissed) DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED else ""
                    },
                    observaciones = "",
                    responsibleName = if (autoMissed) "Automático (24 h)" else userNames[ml.userId].orEmpty(),
                    responsibleUid = if (autoMissed) DoseAutoClosurePolicy.AUTO_CLOSED_BY_CLIENT else ml.userId,
                    planId = "",
                    planVersion = null,
                    correctsLogId = null,
                    supersededByLogId = null,
                    missedSource = when {
                        autoMissed -> DoseAutoClosurePolicy.MISSED_SOURCE_AUTO_24H
                        isMissedLog -> DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL
                        else -> ""
                    },
                    isAutoMissed = autoMissed
                )
            )
        }

        return result.sortedWith(
            compareBy<ExportedAdministrationRecord>(
                { it.scheduledDate },
                { it.scheduledTime },
                { it.actualTime },
                { it.logId }
            )
        )
    }

    private fun buildCorrectionsList(
        adminLogs: List<AdministrationLog>,
        stockMovements: List<com.feliz.medfamilia.data.model.StockMovement>,
        medSpecMap: Map<String, ExportedTreatmentMedication>,
        userNames: Map<String, String>
    ): List<ExportedCorrectionRecord> {
        val out = mutableListOf<ExportedCorrectionRecord>()
        adminLogs.filter { !it.correctsLogId.isNullOrBlank() }.forEach { al ->
            val timeStr = if (al.createdAt > 0L) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(al.createdAt))
            } else al.scheduledTime
            val dateStr = if (al.createdAt > 0L) {
                DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(al.createdAt))
            } else al.scheduledDate
            out.add(
                ExportedCorrectionRecord(
                    recordId = al.logId,
                    date = dateStr,
                    time = timeStr,
                    category = "Corrección de administración",
                    entityName = medSpecMap[al.medicationId]?.nombre ?: al.medicationId,
                    previousState = "Registro ${al.correctsLogId}",
                    newState = "${al.status.name} (${ExportPermissionGuard.formatQuantity(al.administeredQuantity)} ${ExportPermissionGuard.unitDisplay(al.unit, al.customUnit)})",
                    reason = listOf(al.deviationReason, al.notes).filter { it.isNotBlank() }.joinToString(" · "),
                    responsibleName = userNames[al.recordedByUid].orEmpty().ifBlank { userNames[al.userId].orEmpty() },
                    source = "administration_logs"
                )
            )
        }
        stockMovements.forEach { mv ->
            out.add(
                ExportedCorrectionRecord(
                    recordId = mv.movementId,
                    date = mv.fecha,
                    time = mv.hora,
                    category = StockMovementPolicy.actionDisplayTitle(mv),
                    entityName = mv.medicationName.ifBlank { mv.medicationId },
                    previousState = mv.estadoAnterior.ifBlank { "—" },
                    newState = mv.estadoNuevo.ifBlank { "—" },
                    reason = mv.observaciones,
                    responsibleName = mv.usuarioResponsable,
                    source = "stock_movements"
                )
            )
        }
        return out.sortedWith(compareBy({ it.date }, { it.time }))
    }

    private suspend fun loadAuthorizedTherapySummaries(
        therapyRepo: TherapyRepository,
        patients: List<Patient>,
        permsMap: Map<String, EffectiveFamilyPermissionContext>,
        rangeStart: String,
        rangeEnd: String
    ): List<ExportedTherapySummaryItem> {
        val accessible = runCatching { therapyRepo.getAccessibleTherapies(includeArchived = true) }.getOrDefault(emptyList())
        if (accessible.isEmpty()) return emptyList()
        val sessions = runCatching { therapyRepo.getAllAccessibleSessionsPaged(accessible) }.getOrDefault(emptyList())
        val payments = runCatching { therapyRepo.getPaymentsForTherapiesPaged(accessible) }.getOrDefault(emptyList())
        val sessByTh = sessions.groupBy { it.therapyId }
        val payByTh = payments.groupBy { it.therapyId }

        return patients.flatMap { pat ->
            val bundle = PatientTherapyConsolidationEngine.buildPatientPanelAndStats(
                patientId = pat.patientId,
                patientName = pat.nombre,
                therapies = accessible,
                sessionsByTherapy = sessByTh,
                paymentsByTherapy = payByTh,
                canViewCostFor = { th ->
                    if (th.familyId.isBlank() && th.sharedWithFamilyIds.isEmpty()) true
                    else {
                        val ctx = permsMap[th.familyId]
                            ?: th.sharedWithFamilyIds.firstNotNullOfOrNull { permsMap[it] }
                        ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyViewCosts))
                    }
                }
            )
            bundle.cards.filter { card ->
                if (rangeStart.isNotBlank() && rangeEnd.isNotBlank()) {
                    val s = card.therapy.startDate
                    val e = card.therapy.estimatedEndDate.ifBlank { "9999-12-31" }
                    s.isBlank() || (s <= rangeEnd && e >= rangeStart)
                } else true
            }.map { card ->
                ExportedTherapySummaryItem(
                    therapyId = card.therapy.therapyId,
                    patientId = pat.patientId,
                    patientName = pat.nombre,
                    name = card.therapyName,
                    type = card.therapy.specialty.ifBlank { card.therapy.therapyType },
                    statusLabel = card.statusLabel,
                    startDate = card.therapy.startDate,
                    endDateOrStatus = card.therapy.estimatedEndDate.ifBlank { card.statusLabel },
                    professional = card.professionalDisplay,
                    progressPercent = card.progressPercent,
                    completedSessions = card.completedCount,
                    plannedSessions = card.plannedTotal,
                    objectives = card.therapy.objectives
                )
            }
        }.distinctBy { "${it.patientId}|${it.therapyId}" }
    }
}
