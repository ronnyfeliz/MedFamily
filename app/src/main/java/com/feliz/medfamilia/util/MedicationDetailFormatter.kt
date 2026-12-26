package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationLog
import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.AdministrationStatus
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationLog
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.StockMovement
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class MedicationHistoryEntry(
    val id: String,
    val fecha: String,
    val horaProgramada: String,
    val horaReal: String,
    val estado: String,
    val detalleDosis: String = "",
    val responsable: String = "",
    val observaciones: String = "",
    val isReversion: Boolean = false,
    val estadoAnterior: String = "",
    val estadoNuevo: String = "",
    val isAutoMissed: Boolean = false,
    val isManualMissed: Boolean = false
)

data class MedicationTreatmentSummary(
    val nombre: String,
    val paciente: String,
    val fechaInicio: String,
    val fechaFin: String,
    val estado: String,
    val duracionCalendario: String,
    val tiempoTranscurrido: String,
    val tiempoEfectivo: String,
    val tiempoSuspension: String,
    val motivoSuspension: String = "",
    val porcentajeProgreso: Int? = null
)

data class MedicationQuickInfo(
    val medicationId: String,
    val medicationName: String,
    val medicationTipo: String,
    val indicaciones: List<String>,
    val dosisYCantidad: String,
    val horariosProgramados: List<String>,
    val frecuencia: String,
    val duracionTratamiento: String?,
    val tratamientoNombre: String?,
    val detallesAdicionales: List<Pair<String, String>>,
    val statusBadge: String = "Activo",
    val statusTone: String = "ACTIVE",
    val concentracion: String = "",
    val formaFarmaceutica: String = "",
    val descripcion: String = "",
    val observaciones: List<String> = emptyList(),
    val viaAdministracion: String = "",
    val unidadMedida: String = "",
    val duracionPrevista: String = "",
    val proximaAdministracion: String = "",
    val treatmentSummary: MedicationTreatmentSummary? = null,
    val administrationHistory: List<MedicationHistoryEntry> = emptyList(),
    val profesionalResponsable: String = "",
    val fechaRegistro: String = "",
    val ultimaModificacion: String = "",
    val isArchivedOrDeleted: Boolean = false,
    val isHistoryRestricted: Boolean = false,
    val isHistoryLoading: Boolean = false
)

object MedicationDetailFormatter {

    private val timestampDisplayFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    fun fromTreatmentMedication(
        medicationId: String,
        treatment: Treatment?,
        medication: TreatmentMedication?,
        schedules: List<MedicationSchedule> = emptyList(),
        plans: List<AdministrationPlan> = emptyList(),
        progress: TreatmentProgress? = null,
        log: MedicationLog? = null,
        fallbackName: String? = null,
        fallbackTipo: String? = null,
        fallbackDoseAmount: Double? = null,
        fallbackStock: Double? = null,
        inventoryPrivate: Boolean = false,
        historyLogs: List<MedicationLog> = emptyList(),
        administrationLogs: List<AdministrationLog> = emptyList(),
        stockMovements: List<StockMovement> = emptyList(),
        userNames: Map<String, String> = emptyMap(),
        canViewHistory: Boolean = true,
        isHistoryLoading: Boolean = false,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now()
    ): MedicationQuickInfo {
        val resolvedName = MedicationDisplay.name(log?.medicationName, medication?.nombre ?: fallbackName)
        val resolvedTipo = medication?.tipo?.takeIf { it.isNotBlank() }
            ?: fallbackTipo?.takeIf { it.isNotBlank() }
            ?: log?.medicationType?.takeIf { it.isNotBlank() }
            ?: "pastilla"

        val activeSchedules = schedules.filter { !it.archived && !it.archivedByMedication && it.deletedAt == null }
        val activePlan = selectActivePlan(plans)

        val unitLabel = when {
            activePlan != null -> resolveUnitLabel(activePlan, medication?.dispenseUnit.orEmpty(), resolvedTipo)
            !medication?.dosisUnidad.isNullOrBlank() -> medication!!.dosisUnidad.trim().lowercase(Locale.ROOT)
            else -> resolveUnitLabel(null, medication?.dispenseUnit.orEmpty(), resolvedTipo)
        }

        val concentracion = medication?.concentracion?.trim()?.takeIf { it.isNotBlank() }
            ?: if (medication?.dosisUnidad.isNullOrBlank()) {
                resolveConcentration(medication?.dosis ?: 0.0, activePlan, resolvedTipo)
            } else ""
        val formaFarmaceutica = formatTipoDisplay(resolvedTipo)
        val viaAdministracion = medication?.viaAdministracion?.trim()?.takeIf { it.isNotBlank() }
            ?: inferRouteFromMetadata(resolvedTipo, activePlan?.presentation.orEmpty())

        val dosisYCantidad = if (activePlan == null && medication != null && medication.dosisUnidad.isNotBlank()) {
            val doseValue = medication.dosis.takeIf { it > 0.0 }
                ?: activeSchedules.firstOrNull { it.dosis > 0.0 }?.dosis
                ?: fallbackDoseAmount
            buildStructuredDoseSummary(
                doseValue = doseValue,
                doseUnit = medication.dosisUnidad,
                consumeAmount = medication.cantidadPorToma,
                consumeUnit = medication.dispenseUnit.ifBlank { medication.dosisUnidad },
                specialInstructions = medication.instruccionesEspeciales
            )
        } else {
            buildDoseSummary(
                activePlan = activePlan,
                cantidadPorToma = medication?.cantidadPorToma ?: fallbackDoseAmount,
                dosisConcentracion = medication?.dosis ?: 0.0,
                unitLabel = unitLabel,
                schedules = activeSchedules
            )
        }

        val horarios = buildSchedulesSummary(
            schedules = activeSchedules,
            activePlan = activePlan,
            fallbackLog = log
        )

        val frecuencia = buildFrequencySummary(
            activePlan = activePlan,
            rawFrecuencia = medication?.frecuencia.orEmpty(),
            schedules = activeSchedules
        )

        val indicaciones = buildList {
            if (!medication?.motivoUso.isNullOrBlank()) add("Motivo de uso: ${medication!!.motivoUso.trim()}")
            if (!medication?.restriccionesUso.isNullOrBlank()) add("Restricciones: ${medication!!.restriccionesUso.trim()}")
            if (!medication?.instruccionesEspeciales.isNullOrBlank()) add(medication!!.instruccionesEspeciales.trim())
            addAll(
                buildIndications(
                    treatment = treatment,
                    activePlan = activePlan,
                    tipo = resolvedTipo
                )
            )
        }.distinct()

        val observaciones = buildObservations(
            treatment = treatment,
            activePlan = activePlan,
            currentLog = log
        )

        val duracion = buildTreatmentDuration(treatment, progress)
        val duracionPrevista = buildPlannedDuration(treatment, activePlan)
        val treatmentSummary = buildTreatmentSummary(treatment, progress, today)

        val isDeleted = medication?.deletedAt != null
        val isArchived = medication?.archived == true || medication?.archivedByTreatment == true
        val (statusBadge, statusTone) = resolveMedicationStatus(
            isDeleted = isDeleted,
            isArchived = isArchived,
            treatment = treatment,
            currentLog = log
        )

        val allMedLogs = buildList {
            if (log != null) add(log)
            addAll(historyLogs)
        }.filter { it.medicationId.isBlank() || it.medicationId == medicationId }
            .distinctBy { it.logId.ifBlank { "${it.treatmentId}|${it.medicationId}|${it.fecha}|${it.horaProgramada}" } }

        val nextAdmin = if (isDeleted || isArchived || (treatment != null && !TreatmentPolicies.isActive(treatment))) {
            when {
                isDeleted || isArchived -> "No programada (medicamento archivado)"
                treatment != null && TreatmentPolicies.isSuspended(treatment) -> "Pausada (tratamiento suspendido)"
                treatment != null && TreatmentPolicies.isFinalized(treatment) -> "No aplica (tratamiento finalizado)"
                else -> "Sin próxima toma programada"
            }
        } else {
            computeNextAdministration(
                schedules = activeSchedules,
                activePlan = activePlan,
                todayLogs = allMedLogs.filter { it.fecha == today.toString() },
                today = today,
                nowTime = nowTime
            )
        }

        val historyEntries = if (canViewHistory) {
            buildAdministrationHistory(
                medicationId = medicationId,
                unitLabel = unitLabel,
                medLogs = allMedLogs,
                adminLogs = administrationLogs.filter { it.medicationId.isBlank() || it.medicationId == medicationId },
                stockMovements = stockMovements.filter { it.medicationId.isBlank() || it.medicationId == medicationId },
                userNames = userNames
            )
        } else {
            emptyList()
        }

        val createdAtMillis = medication?.createdAt?.takeIf { it > 0L }
            ?: treatment?.createdAt?.takeIf { it > 0L }
            ?: 0L
        val lastModifiedMillis = listOfNotNull(
            medication?.deletedAt?.takeIf { it > 0L },
            plans.maxOfOrNull { it.createdAt }?.takeIf { it > 0L },
            administrationLogs.maxOfOrNull { it.createdAt }?.takeIf { it > 0L },
            stockMovements.maxOfOrNull { it.timestampMillis }?.takeIf { it > 0L }
        ).maxOrNull() ?: 0L

        val extras = mutableListOf<Pair<String, String>>()
        extras += "Forma farmacéutica" to formaFarmaceutica
        if (treatment != null) {
            if (treatment.nombre.isNotBlank()) {
                extras += "Tratamiento" to "${treatment.nombre} (${treatment.estado})"
            }
            if (treatment.tipoTratamiento.isNotBlank() && activePlan == null) {
                extras += "Modalidad" to treatment.tipoTratamiento
            } else if (activePlan != null) {
                extras += "Modalidad" to modalityLabel(activePlan.modality)
            }
            val patientLabel = treatment.patientName.ifBlank {
                treatment.assignedMemberNames.joinToString(", ")
            }
            if (patientLabel.isNotBlank()) {
                extras += "Paciente" to patientLabel
            }
            if (treatment.responsibleProfessional.isNotBlank()) {
                extras += "Profesional responsable" to treatment.responsibleProfessional
            }
            if (treatment.estado.equals("Suspendido", ignoreCase = true) && treatment.suspendReason.isNotBlank()) {
                extras += "Motivo de suspensión" to treatment.suspendReason
            }
        } else if (activePlan != null) {
            if (activePlan.pacienteNombre.isNotBlank()) {
                extras += "Paciente" to activePlan.pacienteNombre
            }
            extras += "Modalidad" to modalityLabel(activePlan.modality)
        }

        if (inventoryPrivate) {
            extras += "Inventario disponible" to "Inventario privado (stock gestionado por su propietario)"
        } else {
            val currentStock = medication?.stockActual ?: fallbackStock
            if (currentStock != null) {
                val stockLabel = MedicationFormSpec.formatStockWithUnit(
                    amount = currentStock,
                    inventoryUnit = medication?.inventoryUnit.orEmpty(),
                    fallbackFormKey = resolvedTipo
                )
                val minStock = medication?.stockMinimo
                val statusSuffix = when {
                    currentStock <= 0.0 -> " — Agotado"
                    minStock != null && currentStock <= minStock -> " — Stock bajo"
                    else -> ""
                }
                val minText = if (minStock != null) " · mín. ${formatNumber(minStock)}" else ""
                extras += "Inventario disponible" to "$stockLabel$minText$statusSuffix"
            }
        }

        if (log != null) {
            extras += "Estado de esta toma" to formatLogStatus(log)
            if (log.estado == "tomado") {
                val stockNote = when (log.stockUpdateStatus) {
                    DoseStockPolicy.STOCK_STATUS_DEDUCTED -> {
                        val qty = log.stockDeducted?.let { formatNumber(it) } ?: "0"
                        "Stock descontado (-$qty)"
                    }
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE ->
                        "No descontado (inventario privado)"
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK ->
                        "No descontado (sin existencias disponibles)"
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED ->
                        "No descontado (control de stock desactivado)"
                    else -> {
                        val d = log.stockDeducted
                        if (d != null && d > 1e-6) "Stock descontado (-${formatNumber(d)})" else null
                    }
                }
                if (stockNote != null) {
                    extras += "Actualización de inventario" to stockNote
                }
            }
            if (!log.razon.isNullOrBlank()) {
                extras += "Motivo registrado" to log.razon
            }
        }
        if (isDeleted) {
            extras += "Estado en catálogo" to "Eliminado (historial preservado)"
        } else if (isArchived) {
            extras += "Estado en catálogo" to "Archivado (historial preservado)"
        }

        return MedicationQuickInfo(
            medicationId = medicationId,
            medicationName = resolvedName,
            medicationTipo = resolvedTipo,
            indicaciones = indicaciones,
            dosisYCantidad = dosisYCantidad,
            horariosProgramados = horarios,
            frecuencia = frecuencia,
            duracionTratamiento = duracion,
            tratamientoNombre = treatment?.nombre?.takeIf { it.isNotBlank() },
            detallesAdicionales = extras,
            statusBadge = statusBadge,
            statusTone = statusTone,
            concentracion = concentracion,
            formaFarmaceutica = formaFarmaceutica,
            descripcion = treatment?.description?.trim().orEmpty(),
            observaciones = observaciones,
            viaAdministracion = viaAdministracion,
            unidadMedida = unitLabel.replaceFirstChar { it.uppercaseChar() },
            duracionPrevista = duracionPrevista,
            proximaAdministracion = nextAdmin,
            treatmentSummary = treatmentSummary,
            administrationHistory = historyEntries,
            profesionalResponsable = treatment?.responsibleProfessional?.trim().orEmpty(),
            fechaRegistro = formatMillisDisplay(createdAtMillis),
            ultimaModificacion = formatMillisDisplay(lastModifiedMillis),
            isArchivedOrDeleted = isArchived || isDeleted,
            isHistoryRestricted = !canViewHistory,
            isHistoryLoading = isHistoryLoading
        )
    }

    fun fromStandaloneMedication(
        medicationId: String,
        medication: Medication?,
        schedules: List<MedicationSchedule> = emptyList(),
        patientName: String? = null,
        log: MedicationLog? = null,
        fallbackName: String? = null,
        fallbackTipo: String? = null,
        fallbackStock: Double? = null,
        historyLogs: List<MedicationLog> = emptyList(),
        stockMovements: List<StockMovement> = emptyList(),
        userNames: Map<String, String> = emptyMap(),
        canViewHistory: Boolean = true,
        isHistoryLoading: Boolean = false,
        today: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now()
    ): MedicationQuickInfo {
        val resolvedName = MedicationDisplay.name(log?.medicationName, medication?.nombre ?: fallbackName)
        val resolvedTipo = medication?.tipo?.takeIf { it.isNotBlank() }
            ?: fallbackTipo?.takeIf { it.isNotBlank() }
            ?: log?.medicationType?.takeIf { it.isNotBlank() }
            ?: "pastilla"

        val activeSchedules = schedules.filter { !it.archived && !it.archivedByMedication && it.deletedAt == null }
        val unitLabel = medication?.dosisUnidad?.trim()?.takeIf { it.isNotBlank() }?.lowercase(Locale.ROOT)
            ?: medication?.dispenseUnit?.ifBlank { resolvedTipo }?.lowercase(Locale.ROOT)
            ?: MedicationFormSpec.profileFor(resolvedTipo).defaultDoseUnit
        val formaFarmaceutica = formatTipoDisplay(resolvedTipo)

        val dosisYCantidad = if (medication != null && medication.dosisUnidad.isNotBlank()) {
            val doseValue = medication.dosisPorToma.takeIf { it > 0.0 }
                ?: activeSchedules.firstOrNull { it.dosis > 0.0 }?.dosis
            buildStructuredDoseSummary(
                doseValue = doseValue,
                doseUnit = medication.dosisUnidad,
                consumeAmount = medication.cantidadPorToma,
                consumeUnit = medication.dispenseUnit.ifBlank { medication.dosisUnidad },
                specialInstructions = medication.instruccionesEspeciales
            )
        } else {
            buildDoseSummary(
                activePlan = null,
                cantidadPorToma = medication?.dosisPorToma?.takeIf { it > 0.0 }
                    ?: activeSchedules.firstOrNull { it.dosis > 0.0 }?.dosis,
                dosisConcentracion = 0.0,
                unitLabel = unitLabel,
                schedules = activeSchedules
            )
        }

        val horarios = buildSchedulesSummary(
            schedules = activeSchedules,
            activePlan = null,
            fallbackLog = log
        )

        val frecuencia = buildFrequencySummary(
            activePlan = null,
            rawFrecuencia = medication?.frecuencia.orEmpty(),
            schedules = activeSchedules
        )

        val indicaciones = buildList {
            if (!medication?.motivoUso.isNullOrBlank()) add("Motivo de uso: ${medication!!.motivoUso.trim()}")
            if (!medication?.restriccionesUso.isNullOrBlank()) add("Restricciones: ${medication!!.restriccionesUso.trim()}")
            if (!medication?.instruccionesEspeciales.isNullOrBlank()) add(medication!!.instruccionesEspeciales.trim())
        }

        val isDeleted = medication?.deletedAt != null
        val isArchived = medication != null && !medication.activo
        val (statusBadge, statusTone) = resolveMedicationStatus(
            isDeleted = isDeleted,
            isArchived = isArchived,
            treatment = null,
            currentLog = log
        )

        val allMedLogs = buildList {
            if (log != null) add(log)
            addAll(historyLogs)
        }.filter { it.medicationId.isBlank() || it.medicationId == medicationId }
            .distinctBy { it.logId.ifBlank { "${it.treatmentId}|${it.medicationId}|${it.fecha}|${it.horaProgramada}" } }

        val nextAdmin = if (isDeleted || isArchived) {
            "No programada (medicamento archivado)"
        } else {
            computeNextAdministration(
                schedules = activeSchedules,
                activePlan = null,
                todayLogs = allMedLogs.filter { it.fecha == today.toString() },
                today = today,
                nowTime = nowTime
            )
        }

        val historyEntries = if (canViewHistory) {
            buildAdministrationHistory(
                medicationId = medicationId,
                unitLabel = unitLabel,
                medLogs = allMedLogs,
                adminLogs = emptyList(),
                stockMovements = stockMovements.filter { it.medicationId.isBlank() || it.medicationId == medicationId },
                userNames = userNames
            )
        } else {
            emptyList()
        }

        val observaciones = buildList {
            if (log != null && !log.razon.isNullOrBlank()) add("Motivo de la toma seleccionada: ${log.razon.trim()}")
        }

        val createdAtMillis = medication?.createdAt?.takeIf { it > 0L } ?: 0L
        val lastModifiedMillis = listOfNotNull(
            medication?.deletedAt?.takeIf { it > 0L },
            stockMovements.maxOfOrNull { it.timestampMillis }?.takeIf { it > 0L }
        ).maxOrNull() ?: 0L

        val extras = mutableListOf<Pair<String, String>>()
        extras += "Forma farmacéutica" to formaFarmaceutica
        if (!patientName.isNullOrBlank()) {
            extras += "Paciente" to patientName
        }

        val currentStock = medication?.stockCantidad ?: fallbackStock
        if (currentStock != null) {
            val stockLabel = MedicationFormSpec.formatStockWithUnit(
                amount = currentStock,
                inventoryUnit = medication?.inventoryUnit.orEmpty(),
                fallbackFormKey = resolvedTipo
            )
            val minStock = medication?.stockMinimo
            val statusSuffix = when {
                currentStock <= 0.0 -> " — Agotado"
                minStock != null && currentStock <= minStock -> " — Stock bajo"
                else -> ""
            }
            val minText = if (minStock != null) " · mín. ${formatNumber(minStock)}" else ""
            extras += "Inventario disponible" to "$stockLabel$minText$statusSuffix"
        }

        if (log != null) {
            extras += "Estado de esta toma" to formatLogStatus(log)
            if (log.estado == "tomado") {
                val stockNote = when (log.stockUpdateStatus) {
                    DoseStockPolicy.STOCK_STATUS_DEDUCTED -> {
                        val qty = log.stockDeducted?.let { formatNumber(it) } ?: "0"
                        "Stock descontado (-$qty)"
                    }
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE ->
                        "No descontado (inventario privado)"
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK ->
                        "No descontado (sin existencias disponibles)"
                    DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED ->
                        "No descontado (control de stock desactivado)"
                    else -> {
                        val d = log.stockDeducted
                        if (d != null && d > 1e-6) "Stock descontado (-${formatNumber(d)})" else null
                    }
                }
                if (stockNote != null) {
                    extras += "Actualización de inventario" to stockNote
                }
            }
            if (!log.razon.isNullOrBlank()) {
                extras += "Motivo registrado" to log.razon
            }
        }
        if (isDeleted) {
            extras += "Estado en catálogo" to "Eliminado (historial preservado)"
        } else if (isArchived) {
            extras += "Estado en catálogo" to "Archivado (historial preservado)"
        }

        return MedicationQuickInfo(
            medicationId = medicationId,
            medicationName = resolvedName,
            medicationTipo = resolvedTipo,
            indicaciones = indicaciones,
            dosisYCantidad = dosisYCantidad,
            horariosProgramados = horarios,
            frecuencia = frecuencia,
            duracionTratamiento = null,
            tratamientoNombre = null,
            detallesAdicionales = extras,
            statusBadge = statusBadge,
            statusTone = statusTone,
            concentracion = medication?.concentracion?.trim().orEmpty(),
            formaFarmaceutica = formaFarmaceutica,
            descripcion = "",
            observaciones = observaciones,
            viaAdministracion = medication?.viaAdministracion?.trim()?.takeIf { it.isNotBlank() }
                ?: inferRouteFromMetadata(resolvedTipo, ""),
            unidadMedida = unitLabel.replaceFirstChar { it.uppercaseChar() },
            duracionPrevista = "",
            proximaAdministracion = nextAdmin,
            treatmentSummary = null,
            administrationHistory = historyEntries,
            profesionalResponsable = "",
            fechaRegistro = formatMillisDisplay(createdAtMillis),
            ultimaModificacion = formatMillisDisplay(lastModifiedMillis),
            isArchivedOrDeleted = isArchived || isDeleted,
            isHistoryRestricted = !canViewHistory,
            isHistoryLoading = isHistoryLoading
        )
    }

    private fun resolveMedicationStatus(
        isDeleted: Boolean,
        isArchived: Boolean,
        treatment: Treatment?,
        currentLog: MedicationLog?
    ): Pair<String, String> = when {
        isDeleted -> "Eliminado" to "MUTED"
        isArchived -> "Archivado" to "MUTED"
        treatment != null && TreatmentPolicies.isSuspended(treatment) -> "Suspendido" to "WARNING"
        treatment != null && TreatmentPolicies.isCompleted(treatment) -> "Completado" to "SUCCESS"
        treatment != null && TreatmentPolicies.isFinalized(treatment) -> "Finalizado" to "MUTED"
        currentLog?.estado.equals("tomado", ignoreCase = true) -> "Activo · Tomado" to "SUCCESS"
        currentLog?.estado.equals("olvidado", ignoreCase = true) -> "Activo · No tomado" to "ERROR"
        else -> "Activo" to "ACTIVE"
    }

    private fun buildTreatmentSummary(
        treatment: Treatment?,
        progress: TreatmentProgress?,
        today: LocalDate
    ): MedicationTreatmentSummary? {
        if (treatment == null) return null
        val startDate = TreatmentTimeCalculator.parseDate(treatment.fechaInicio)
        val endDatePlanned = TreatmentTimeCalculator.parseDate(treatment.fechaFin)
        val effectiveEnd = TreatmentTimeCalculator.effectiveEndDate(treatment, today)

        val calendarDur = if (startDate != null && !effectiveEnd.isBefore(startDate)) {
            TreatmentTimeCalculator.calendarText(treatment, today)
        } else ""

        val effectiveDays = if (startDate != null && !effectiveEnd.isBefore(startDate)) {
            TreatmentTimeCalculator.effectiveDays(startDate, effectiveEnd, treatment.suspensions)
        } else 0L
        val totalDays = if (startDate != null && !effectiveEnd.isBefore(startDate)) {
            ChronoUnit.DAYS.between(startDate, effectiveEnd).coerceAtLeast(0L)
        } else 0L
        val suspendedDays = (totalDays - effectiveDays).coerceAtLeast(0L)

        val plannedRangeText = when {
            startDate != null && endDatePlanned != null -> {
                val days = (ChronoUnit.DAYS.between(startDate, endDatePlanned) + 1L).coerceAtLeast(1L)
                TreatmentTimeCalculator.formatTotalDays(days)
            }
            treatment.completionDurationText.isNotBlank() -> treatment.completionDurationText
            progress?.durationText?.isNotBlank() == true -> progress.durationText
            else -> calendarDur
        }

        val effectiveText = if (startDate != null && !effectiveEnd.isBefore(startDate)) {
            TreatmentTimeCalculator.formatTotalDays(effectiveDays)
        } else ""

        val suspendedText = if (suspendedDays > 0L) {
            TreatmentTimeCalculator.formatTotalDays(suspendedDays)
        } else "0 días"

        val startDisplay = if (treatment.fechaInicio.isNotBlank()) {
            DateTimeUtils.formatDateDisplay(treatment.fechaInicio)
        } else "No registrada"

        val endDisplay = when {
            treatment.estado.equals("Completado", ignoreCase = true) && treatment.completedDate.isNotBlank() ->
                DateTimeUtils.formatDateDisplay(treatment.completedDate)
            treatment.fechaFin.isNotBlank() ->
                DateTimeUtils.formatDateDisplay(treatment.fechaFin)
            else -> "Sin fecha de finalización"
        }

        val patientLabel = treatment.patientName.ifBlank {
            treatment.assignedMemberNames.joinToString(", ")
        }.ifBlank { "No asignado" }

        val pct = progress?.percentage ?: treatment.completionPercentage.takeIf { it > 0 }

        return MedicationTreatmentSummary(
            nombre = treatment.nombre.ifBlank { "Tratamiento" },
            paciente = patientLabel,
            fechaInicio = startDisplay,
            fechaFin = endDisplay,
            estado = treatment.estado.ifBlank { "Activo" },
            duracionCalendario = plannedRangeText.ifBlank { "Por definir" },
            tiempoTranscurrido = calendarDur.ifBlank { "Sin fecha de inicio" },
            tiempoEfectivo = effectiveText.ifBlank { "Sin fecha de inicio" },
            tiempoSuspension = suspendedText,
            motivoSuspension = treatment.suspendReason.trim(),
            porcentajeProgreso = pct
        )
    }

    private fun resolveConcentration(
        dosis: Double,
        activePlan: AdministrationPlan?,
        tipo: String
    ): String {
        if (dosis <= 0.0) return ""
        val hint = when (tipo.trim().lowercase(Locale.ROOT)) {
            "jarabe", "ml", "suspension", "suspensión" -> "mg/mL o dosis registrada"
            "gotas", "gota" -> "concentración registrada"
            else -> "mg/unidad registrada"
        }
        val base = formatNumber(dosis)
        val unitNote = activePlan?.presentation?.takeIf { it.isNotBlank() && !it.equals(tipo, ignoreCase = true) }
        return if (unitNote != null) "$base ($unitNote)" else "$base ($hint)"
    }

    internal fun inferRouteFromMetadata(tipo: String, presentation: String): String {
        val text = "$tipo $presentation".lowercase(Locale.ROOT)
        return when {
            text.contains("oral") -> "Oral"
            text.contains("pastilla") || text.contains("tableta") || text.contains("capsula") ||
                text.contains("cápsula") || text.contains("jarabe") || text.contains("sobre") ||
                text.contains("polvo") -> "Oral (sugerida por presentación)"
            text.contains("inyeccion") || text.contains("inyección") || text.contains("inyectable") -> "Parenteral / Inyectable"
            text.contains("crema") || text.contains("ungüento") || text.contains("unguento") ||
                text.contains("gel") || text.contains("pomada") -> "Tópica"
            text.contains("inhalador") || text.contains("aerosol") || text.contains("nebuliz") -> "Inhalatoria"
            text.contains("oftálmic") || text.contains("oftalmic") -> "Oftálmica"
            text.contains("ótic") || text.contains("otic") -> "Ótica"
            text.contains("nasal") -> "Nasal"
            else -> ""
        }
    }

    private fun buildPlannedDuration(treatment: Treatment?, activePlan: AdministrationPlan?): String {
        if (treatment != null && treatment.fechaInicio.isNotBlank() && treatment.fechaFin.isNotBlank()) {
            val start = TreatmentTimeCalculator.parseDate(treatment.fechaInicio)
            val end = TreatmentTimeCalculator.parseDate(treatment.fechaFin)
            if (start != null && end != null && !end.isBefore(start)) {
                val days = ChronoUnit.DAYS.between(start, end) + 1L
                return "${TreatmentTimeCalculator.formatTotalDays(days)} (${DateTimeUtils.formatDateDisplay(treatment.fechaInicio)} – ${DateTimeUtils.formatDateDisplay(treatment.fechaFin)})"
            }
        }
        val phases = activePlan?.phases.orEmpty()
        if (phases.isNotEmpty()) {
            val firstStart = phases.mapNotNull { TreatmentTimeCalculator.parseDate(it.startDate) }.minOrNull()
            val lastEnd = phases.mapNotNull { TreatmentTimeCalculator.parseDate(it.endDate) }.maxOrNull()
            if (firstStart != null && lastEnd != null && !lastEnd.isBefore(firstStart)) {
                val days = ChronoUnit.DAYS.between(firstStart, lastEnd) + 1L
                return TreatmentTimeCalculator.formatTotalDays(days)
            }
        }
        return ""
    }

    internal fun computeNextAdministration(
        schedules: List<MedicationSchedule>,
        activePlan: AdministrationPlan?,
        todayLogs: List<MedicationLog>,
        today: LocalDate,
        nowTime: LocalTime
    ): String {
        if (activePlan?.modality == DosingModality.PRN ||
            (schedules.isNotEmpty() && schedules.all { it.esSegunNecesidad || it.diasSemana.any { d -> ListOrganizationEngine.normalizeText(d) == "segun_necesidad" } })
        ) {
            return "Bajo demanda (según necesidad)"
        }
        if (schedules.isNotEmpty() && schedules.all { it.esPuntual || it.diasSemana.any { d -> ListOrganizationEngine.normalizeText(d) == "puntual" } }) {
            return "Uso puntual (sin repetición)"
        }

        val pendingToday = todayLogs
            .filter { it.estado.equals("pendiente", ignoreCase = true) && it.horaProgramada.isNotBlank() }
            .sortedBy { DateTimeUtils.parseHourMinuteOrNull(it.horaProgramada) ?: LocalTime.MAX }
        if (pendingToday.isNotEmpty()) {
            val next = pendingToday.first()
            return "Hoy · ${DateTimeUtils.formatTimeForDisplay(next.horaProgramada)}"
        }

        val candidateTimes = buildList {
            schedules.forEach { s ->
                val t = DateTimeUtils.parseHourMinuteOrNull(s.horaProgramada)
                if (t != null) add(t to s.horaProgramada)
            }
            if (isEmpty()) {
                activePlan?.schedules.orEmpty().forEach { h ->
                    val t = DateTimeUtils.parseHourMinuteOrNull(h)
                    if (t != null) add(t to h)
                }
            }
        }.distinctBy { it.first }.sortedBy { it.first }

        if (candidateTimes.isEmpty()) {
            val customNext = activePlan?.customEntries.orEmpty()
                .filter { entry ->
                    val d = TreatmentTimeCalculator.parseDate(entry.date) ?: return@filter false
                    val t = DateTimeUtils.parseHourMinuteOrNull(entry.time) ?: LocalTime.MIN
                    d.isAfter(today) || (d == today && !t.isBefore(nowTime))
                }
                .sortedWith(compareBy({ it.date }, { it.time }))
                .firstOrNull()
            return if (customNext != null) {
                "${DateTimeUtils.formatDateDisplay(customNext.date)} · ${DateTimeUtils.formatTimeForDisplay(customNext.time)}"
            } else {
                "Sin próxima toma programada"
            }
        }

        val laterToday = candidateTimes.firstOrNull { !it.first.isBefore(nowTime) }
        if (laterToday != null && todayLogs.none { it.horaProgramada == laterToday.second }) {
            return "Hoy · ${DateTimeUtils.formatTimeForDisplay(laterToday.second)}"
        }

        val tomorrowFirst = candidateTimes.first()
        return "Mañana (${DateTimeUtils.formatDateDisplay(today.plusDays(1).toString())}) · ${DateTimeUtils.formatTimeForDisplay(tomorrowFirst.second)}"
    }

    internal fun buildAdministrationHistory(
        medicationId: String,
        unitLabel: String,
        medLogs: List<MedicationLog>,
        adminLogs: List<AdministrationLog>,
        stockMovements: List<StockMovement>,
        userNames: Map<String, String>
    ): List<MedicationHistoryEntry> {
        val entries = mutableListOf<MedicationHistoryEntry>()
        val coveredKeys = mutableSetOf<String>()

        adminLogs.distinctBy { it.logId }.forEach { al ->
            val key = "${al.treatmentId}|${al.medicationId}|${al.scheduledDate}|${al.scheduledTime}"
            val isRev = !al.correctsLogId.isNullOrBlank()
            if (!isRev) coveredKeys.add(key)

            val respUid = al.recordedByUid.ifBlank { al.userId }
            val respName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = null,
                knownUid = respUid,
                resolvedProfiles = userNames
            )
            val realTime = if (al.administeredAt > 0L) {
                Instant.ofEpochMilli(al.administeredAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalTime()
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            } else al.scheduledTime

            val statusLabel = when (al.status) {
                AdministrationStatus.TAKEN_AS_PRESCRIBED -> "TOMADO"
                AdministrationStatus.TAKEN_DIFFERENT_DOSE -> "TOMADO (dosis diferente)"
                AdministrationStatus.NOT_TAKEN -> "NO TOMADO (manual)"
                AdministrationStatus.PENDING -> "PENDIENTE"
                AdministrationStatus.CANCELLED -> "CANCELADO"
            }
            val uLbl = if (al.unit == DoseUnit.OTHER && al.customUnit.isNotBlank()) al.customUnit else al.unit.label.lowercase()
            val doseStr = buildString {
                if (al.prescribedQuantity > 0.0) append("Presc.: ${formatNumber(al.prescribedQuantity)} $uLbl")
                if (al.administeredQuantity > 0.0) {
                    if (isNotEmpty()) append(" · ")
                    append("Admin.: ${formatNumber(al.administeredQuantity)} $uLbl")
                }
            }
            val obs = listOf(al.deviationReason, al.prnReason, al.notes)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" · ")

            entries.add(
                MedicationHistoryEntry(
                    id = "adm_${al.logId}",
                    fecha = al.scheduledDate,
                    horaProgramada = al.scheduledTime,
                    horaReal = realTime,
                    estado = if (isRev) "REVERSIÓN / CORRECCIÓN" else statusLabel,
                    detalleDosis = doseStr,
                    responsable = if (respName == UserDisplayNameResolver.FALLBACK_UNNAMED) "Usuario registrado" else respName,
                    observaciones = obs,
                    isReversion = isRev,
                    estadoAnterior = if (isRev) "Registro previo corregido" else "",
                    estadoNuevo = if (isRev) statusLabel else "",
                    isAutoMissed = false,
                    isManualMissed = !isRev && al.status == AdministrationStatus.NOT_TAKEN
                )
            )
        }

        medLogs.distinctBy { it.logId.ifBlank { "${it.treatmentId}|${it.medicationId}|${it.fecha}|${it.horaProgramada}" } }
            .forEach { ml ->
                val key = "${ml.treatmentId}|${ml.medicationId}|${ml.fecha}|${ml.horaProgramada}"
                if (key in coveredKeys) return@forEach
                val respName = UserDisplayNameResolver.resolveDisplayName(
                    candidateName = null,
                    knownUid = ml.userId,
                    resolvedProfiles = userNames
                )
                val rawLower = ml.estado.lowercase(Locale.ROOT)
                val isMissedLog = rawLower == "olvidado" || rawLower == "no_tomado"
                val autoMissed = isMissedLog && DoseAutoClosurePolicy.isAutoMissed(ml)
                val statusLabel = when (rawLower) {
                    "tomado" -> if (ml.fueraDeHorario) "TOMADO (fuera de horario)" else "TOMADO"
                    "olvidado", "no_tomado" -> if (autoMissed) "NO TOMADO (automático 24 h)" else "NO TOMADO (manual)"
                    "omitido" -> "OMITIDO"
                    else -> "PENDIENTE"
                }
                val obsText = ml.razon.orEmpty().trim().ifBlank {
                    if (autoMissed) DoseAutoClosurePolicy.REASON_AUTO_NOT_RECORDED else ""
                }
                entries.add(
                    MedicationHistoryEntry(
                        id = "ml_${ml.logId}",
                        fecha = ml.fecha,
                        horaProgramada = ml.horaProgramada,
                        horaReal = ml.horaReal.orEmpty(),
                        estado = statusLabel,
                        detalleDosis = unitLabel.takeIf { it.isNotBlank() }?.let { "Unidad: $it" }.orEmpty(),
                        responsable = when {
                            autoMissed -> "Automático (24 h)"
                            ml.userId.isBlank() -> "—"
                            respName == UserDisplayNameResolver.FALLBACK_UNNAMED -> "Usuario registrado"
                            else -> respName
                        },
                        observaciones = obsText,
                        isAutoMissed = autoMissed,
                        isManualMissed = isMissedLog && !autoMissed
                    )
                )
            }

        stockMovements.filter { mv ->
            mv.accion.contains("reversion", ignoreCase = true) ||
                mv.accion.contains("revert", ignoreCase = true) ||
                mv.accion.contains("correcc", ignoreCase = true) ||
                mv.tipoMovimiento.contains("REVERSION", ignoreCase = true)
        }.distinctBy { it.movementId.ifBlank { "${it.fecha}|${it.hora}|${it.accion}|${it.logId}" } }
            .forEach { mv ->
                val resp = UserDisplayNameResolver.resolveDisplayName(
                    candidateName = mv.usuarioResponsable,
                    knownUid = mv.userId,
                    resolvedProfiles = userNames
                )
                entries.add(
                    MedicationHistoryEntry(
                        id = "mv_${mv.movementId.ifBlank { "${mv.fecha}_${mv.hora}" }}",
                        fecha = mv.fecha,
                        horaProgramada = mv.hora,
                        horaReal = mv.hora,
                        estado = "REVERSIÓN",
                        detalleDosis = "",
                        responsable = if (resp == UserDisplayNameResolver.FALLBACK_UNNAMED) mv.usuarioResponsable.takeIf { !UserDisplayNameResolver.isLikelyRawUid(it, mv.userId) }.orEmpty().ifBlank { "Usuario registrado" } else resp,
                        observaciones = mv.observaciones.trim(),
                        isReversion = true,
                        estadoAnterior = mv.estadoAnterior.trim(),
                        estadoNuevo = mv.estadoNuevo.trim()
                    )
                )
            }

        return entries.sortedWith(
            compareByDescending<MedicationHistoryEntry> { it.fecha }
                .thenByDescending { it.horaReal.ifBlank { it.horaProgramada } }
                .thenByDescending { it.isReversion }
        )
    }

    private fun buildObservations(
        treatment: Treatment?,
        activePlan: AdministrationPlan?,
        currentLog: MedicationLog?
    ): List<String> {
        val list = mutableListOf<String>()
        if (treatment != null) {
            if (treatment.notas.isNotBlank()) list += treatment.notas.trim()
            if (treatment.suspendReason.isNotBlank()) list += "Suspensión: ${treatment.suspendReason.trim()}"
            if (treatment.finalizationReason.isNotBlank()) list += "Finalización: ${treatment.finalizationReason.trim()}"
        }
        if (activePlan != null) {
            if (activePlan.changeReason.isNotBlank()) list += "Cambio de plan: ${activePlan.changeReason.trim()}"
            activePlan.customEntries.mapNotNull { it.notes.trim().takeIf { n -> n.isNotBlank() } }.forEach { list += it }
        }
        if (currentLog != null && !currentLog.razon.isNullOrBlank()) {
            list += "Observación de la toma: ${currentLog.razon.trim()}"
        }
        return list.distinct()
    }

    private fun formatMillisDisplay(millis: Long): String {
        if (millis <= 0L) return ""
        return runCatching {
            Instant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime()
                .format(timestampDisplayFormatter)
        }.getOrDefault("")
    }

    private fun selectActivePlan(plans: List<AdministrationPlan>): AdministrationPlan? {
        if (plans.isEmpty()) return null
        return plans
            .sortedWith(compareByDescending<AdministrationPlan> { it.effectiveUntilDate == null }.thenByDescending { it.version })
            .firstOrNull()
    }

    private fun resolveUnitLabel(
        plan: AdministrationPlan?,
        dispenseUnit: String,
        tipo: String
    ): String {
        if (plan != null) {
            return if (plan.unit == DoseUnit.OTHER && plan.customUnit.isNotBlank()) {
                plan.customUnit
            } else {
                plan.unit.label.lowercase()
            }
        }
        return dispenseUnit.ifBlank { tipo }.lowercase()
    }

    private fun buildStructuredDoseSummary(
        doseValue: Double?,
        doseUnit: String,
        consumeAmount: Double,
        consumeUnit: String,
        specialInstructions: String
    ): String {
        val cleanDoseUnit = doseUnit.trim()
        val cleanConsumeUnit = consumeUnit.trim()
        val main = when {
            doseValue != null && doseValue > 0.0 ->
                "${formatNumber(doseValue)} ${MedicationFormSpec.pluralizeUnit(doseValue, cleanDoseUnit)} por toma"
            specialInstructions.isNotBlank() -> specialInstructions.trim()
            else -> "No especificada"
        }
        val showSeparateConsume = consumeAmount > 0.0 && (
            doseValue == null ||
                doseValue <= 0.0 ||
                kotlin.math.abs(consumeAmount - doseValue) > 1e-6 ||
                !cleanConsumeUnit.equals(cleanDoseUnit, ignoreCase = true)
            )
        return if (showSeparateConsume) {
            "$main · Consume ${formatNumber(consumeAmount)} ${MedicationFormSpec.pluralizeUnit(consumeAmount, cleanConsumeUnit)} del inventario"
        } else {
            main
        }
    }

    private fun buildDoseSummary(
        activePlan: AdministrationPlan?,
        cantidadPorToma: Double?,
        dosisConcentracion: Double,
        unitLabel: String,
        schedules: List<MedicationSchedule>
    ): String {
        if (activePlan != null) {
            when (activePlan.modality) {
                DosingModality.PROGRESSIVE, DosingModality.PHASED -> {
                    if (activePlan.phases.isNotEmpty()) {
                        return activePlan.phases.joinToString("\n") { phase ->
                            val phaseUnit = if (phase.unit == DoseUnit.OTHER && phase.customUnit.isNotBlank()) {
                                phase.customUnit
                            } else {
                                phase.unit.label.lowercase()
                            }
                            "${phase.name.ifBlank { "Fase" }}: ${formatNumber(phase.quantity)} $phaseUnit"
                        }
                    }
                }
                DosingModality.CUSTOM_CALENDAR -> {
                    val quantities = activePlan.customEntries.map { it.quantity }.distinct()
                    if (quantities.size == 1) {
                        val qty = quantities.first()
                        val entry = activePlan.customEntries.first()
                        val entryUnit = if (entry.unit == DoseUnit.OTHER && entry.customUnit.isNotBlank()) {
                            entry.customUnit
                        } else {
                            entry.unit.label.lowercase()
                        }
                        return "${formatNumber(qty)} $entryUnit por toma"
                    } else if (quantities.size > 1) {
                        val min = formatNumber(quantities.min())
                        val max = formatNumber(quantities.max())
                        return "Variable según fecha ($min a $max $unitLabel)"
                    }
                }
                else -> Unit
            }
            val qty = activePlan.defaultQuantity ?: cantidadPorToma ?: schedules.firstOrNull()?.dosis
            if (qty != null && qty > 0.0) {
                val base = "${formatNumber(qty)} $unitLabel por toma"
                return if (dosisConcentracion > 0.0) "$base (Dosis: ${formatNumber(dosisConcentracion)})" else base
            }
        }

        val qty = cantidadPorToma?.takeIf { it > 0.0 } ?: schedules.firstOrNull { it.dosis > 0.0 }?.dosis
        return when {
            qty != null && dosisConcentracion > 0.0 ->
                "${formatNumber(qty)} $unitLabel por toma (Dosis: ${formatNumber(dosisConcentracion)})"
            qty != null ->
                "${formatNumber(qty)} $unitLabel por toma"
            dosisConcentracion > 0.0 ->
                "Dosis registrada: ${formatNumber(dosisConcentracion)}"
            else -> "No especificada"
        }
    }

    private fun buildSchedulesSummary(
        schedules: List<MedicationSchedule>,
        activePlan: AdministrationPlan?,
        fallbackLog: MedicationLog?
    ): List<String> {
        val lines = mutableListOf<String>()

        if (activePlan != null) {
            when (activePlan.modality) {
                DosingModality.PRN -> {
                    lines += "Bajo demanda (solo cuando sea necesario)"
                    return lines
                }
                DosingModality.PROGRESSIVE, DosingModality.PHASED -> {
                    if (activePlan.phases.isNotEmpty()) {
                        activePlan.phases.forEach { phase ->
                            val timesText = if (phase.schedules.isNotEmpty()) {
                                phase.schedules.joinToString(", ") { DateTimeUtils.formatTimeForDisplay(it) }
                            } else "Sin hora definida"
                            val rangeText = buildString {
                                if (phase.startDate.isNotBlank()) append(DateTimeUtils.formatDateDisplay(phase.startDate))
                                if (!phase.endDate.isNullOrBlank()) append(" – ${DateTimeUtils.formatDateDisplay(phase.endDate)}")
                            }
                            val prefix = listOfNotNull(
                                phase.name.takeIf { it.isNotBlank() },
                                rangeText.takeIf { it.isNotBlank() }?.let { "($it)" }
                            ).joinToString(" ")
                            lines += if (prefix.isNotBlank()) "$prefix: $timesText" else timesText
                        }
                        return lines
                    }
                }
                DosingModality.CUSTOM_CALENDAR -> {
                    if (activePlan.customEntries.isNotEmpty()) {
                        activePlan.customEntries.sortedWith(compareBy({ it.date }, { it.time })).forEach { entry ->
                            val entryUnit = if (entry.unit == DoseUnit.OTHER && entry.customUnit.isNotBlank()) {
                                entry.customUnit
                            } else {
                                entry.unit.label.lowercase()
                            }
                            lines += "${DateTimeUtils.formatDateDisplay(entry.date)} · ${DateTimeUtils.formatTimeForDisplay(entry.time)} · ${formatNumber(entry.quantity)} $entryUnit"
                        }
                        return lines
                    }
                }
                else -> Unit
            }
        }

        if (schedules.isNotEmpty()) {
            schedules.sortedBy { it.horaProgramada }.forEach { s ->
                val daysNorm = s.diasSemana.map { ListOrganizationEngine.normalizeText(it) }
                if (s.esSegunNecesidad || "segun_necesidad" in daysNorm) {
                    val note = s.notasHorario.trim()
                    lines += if (note.isNotBlank()) "Según necesidad ($note)" else "Según necesidad (sin horario fijo)"
                    return@forEach
                }
                if (s.esPuntual || "puntual" in daysNorm) {
                    lines += "Puntual / sin frecuencia periódica"
                    return@forEach
                }
                val startDisplay = DateTimeUtils.formatTimeForDisplay(s.horaProgramada)
                val windowText = if (s.ventanaFin.isNotBlank() && s.ventanaFin != s.horaProgramada) {
                    "$startDisplay – ${DateTimeUtils.formatTimeForDisplay(s.ventanaFin)}"
                } else {
                    startDisplay
                }
                val isDaily = s.diasSemana.isEmpty() || s.diasSemana.any { it.equals("diario", ignoreCase = true) }
                val daysSuffix = if (isDaily) "" else " (${formatDayNames(s.diasSemana)})"
                lines += "$windowText$daysSuffix".trim()
            }
            return lines.distinct()
        }

        if (activePlan != null && activePlan.schedules.isNotEmpty()) {
            activePlan.schedules.forEach { h ->
                lines += DateTimeUtils.formatTimeForDisplay(h)
            }
            return lines.distinct()
        }

        if (fallbackLog != null && fallbackLog.horaProgramada.isNotBlank()) {
            val startDisplay = DateTimeUtils.formatTimeForDisplay(fallbackLog.horaProgramada)
            val text = if (fallbackLog.ventanaFin.isNotBlank() && fallbackLog.ventanaFin != fallbackLog.horaProgramada) {
                "$startDisplay – ${DateTimeUtils.formatTimeForDisplay(fallbackLog.ventanaFin)}"
            } else {
                startDisplay
            }
            lines += text
        }

        return lines
    }

    private fun buildFrequencySummary(
        activePlan: AdministrationPlan?,
        rawFrecuencia: String,
        schedules: List<MedicationSchedule>
    ): String {
        val baseFreq = rawFrecuencia.trim()
        if (activePlan != null) {
            val modalityText = modalityLabel(activePlan.modality)
            return when (activePlan.modality) {
                DosingModality.INTERMITTENT -> {
                    val days = if (activePlan.daysOfWeek.isNotEmpty()) {
                        formatDayNumbers(activePlan.daysOfWeek)
                    } else {
                        val scheduleDays = schedules.flatMap { it.diasSemana }.distinct()
                        formatDayNames(scheduleDays)
                    }
                    if (days.isNotBlank()) "$modalityText ($days)" else modalityText
                }
                DosingModality.PRN -> modalityText
                else -> {
                    when {
                        baseFreq.isNotBlank() && !baseFreq.equals(modalityText, ignoreCase = true) ->
                            "$baseFreq · $modalityText"
                        else -> modalityText
                    }
                }
            }
        }

        if (baseFreq.isNotBlank()) return baseFreq

        val allDays = schedules.flatMap { it.diasSemana }.distinct()
        if (allDays.isEmpty()) return "No especificada"
        if (allDays.any { it.equals("diario", ignoreCase = true) }) {
            val countPerDay = schedules.size
            return if (countPerDay > 1) "Diario · $countPerDay tomas al día" else "Diario"
        }
        return formatDayNames(allDays)
    }

    private fun buildIndications(
        treatment: Treatment?,
        activePlan: AdministrationPlan?,
        tipo: String
    ): List<String> {
        val items = mutableListOf<String>()

        activePlan?.prnConfig?.let { prn ->
            if (prn.indication.isNotBlank()) items += "Indicación: ${prn.indication.trim()}"
            if (prn.minIntervalMinutes != null && prn.minIntervalMinutes > 0) {
                val hours = prn.minIntervalMinutes / 60
                val mins = prn.minIntervalMinutes % 60
                val intervalLabel = when {
                    hours > 0 && mins > 0 -> "$hours h $mins min"
                    hours > 0 -> "$hours h"
                    else -> "$mins min"
                }
                items += "Intervalo mínimo entre tomas: $intervalLabel"
            }
            if (prn.maxDailyQuantity != null && prn.maxDailyQuantity > 0.0) {
                items += "Máximo diario indicado: ${formatNumber(prn.maxDailyQuantity)}"
            }
        }

        if (activePlan != null) {
            if (activePlan.presentation.isNotBlank() && !activePlan.presentation.equals(tipo, ignoreCase = true)) {
                items += "Presentación: ${activePlan.presentation.trim()}"
            }
            activePlan.customEntries.mapNotNull { it.notes.trim().takeIf { n -> n.isNotBlank() } }.distinct().forEach {
                items += it
            }
            if (activePlan.changeReason.isNotBlank()) {
                items += "Nota de prescripción: ${activePlan.changeReason.trim()}"
            }
            if (activePlan.needsReview) {
                items += "Dosis pendiente de revisión manual"
            }
        }

        if (treatment != null) {
            if (treatment.description.isNotBlank()) {
                items += treatment.description.trim()
            }
            if (treatment.notas.isNotBlank() && treatment.notas.trim() != treatment.description.trim()) {
                items += "Notas: ${treatment.notas.trim()}"
            }
        }

        return items.distinct()
    }

    private fun buildTreatmentDuration(treatment: Treatment?, progress: TreatmentProgress?): String? {
        if (treatment == null) return null
        val start = treatment.fechaInicio.trim()
        val end = treatment.fechaFin.trim()
        val durationText = progress?.durationText?.takeIf { it.isNotBlank() }
            ?: treatment.completionDurationText.takeIf { it.isNotBlank() }
            ?: TreatmentProgressCalculator.formatInclusiveDuration(treatment).takeIf { it.isNotBlank() }

        return when {
            start.isNotBlank() && end.isNotBlank() -> {
                val range = "Del ${DateTimeUtils.formatDateDisplay(start)} al ${DateTimeUtils.formatDateDisplay(end)}"
                if (!durationText.isNullOrBlank()) "$range ($durationText)" else range
            }
            start.isNotBlank() -> {
                val startStr = "Desde el ${DateTimeUtils.formatDateDisplay(start)}"
                if (!durationText.isNullOrBlank()) "$startStr ($durationText)" else startStr
            }
            end.isNotBlank() -> "Hasta el ${DateTimeUtils.formatDateDisplay(end)}"
            !durationText.isNullOrBlank() -> durationText
            else -> null
        }
    }

    private fun modalityLabel(modality: DosingModality): String {
        return when (modality) {
            DosingModality.FIXED -> "Dosis fija"
            DosingModality.PROGRESSIVE -> "Dosis progresiva"
            DosingModality.INTERMITTENT -> "Dosis intermitente"
            DosingModality.CUSTOM_CALENDAR -> "Calendario personalizado"
            DosingModality.PRN -> "Según necesidad (PRN)"
            DosingModality.PHASED -> "Tratamiento por fases"
        }
    }

    private fun formatTipoDisplay(tipo: String): String {
        val trimmed = tipo.trim()
        if (trimmed.isBlank()) return "Otro"
        return trimmed.replaceFirstChar { it.uppercaseChar() }
    }

    private fun formatLogStatus(log: MedicationLog): String {
        return when (log.estado) {
            "tomado" -> {
                val timePart = log.horaReal?.takeIf { it.isNotBlank() }
                    ?.let { " a las ${DateTimeUtils.formatTimeForDisplay(it)}" } ?: ""
                val extra = if (log.fueraDeHorario) " (fuera de horario)" else ""
                "Tomado$timePart$extra"
            }
            "olvidado" -> "No tomado / Olvidado"
            "omitido" -> "Omitido"
            else -> "Pendiente"
        }
    }

    private fun formatDayNames(rawDays: List<String>): String {
        return rawDays.filter { it.isNotBlank() }
            .joinToString(", ") { day ->
                when (ListOrganizationEngine.normalizeText(day)) {
                    "cada_2_dias" -> "Días alternos"
                    "segun_necesidad" -> "Según necesidad"
                    "puntual" -> "Puntual"
                    "diario" -> "Diario"
                    "lunes" -> "Lunes"
                    "martes" -> "Martes"
                    "miercoles" -> "Miércoles"
                    "jueves" -> "Jueves"
                    "viernes" -> "Viernes"
                    "sabado" -> "Sábado"
                    "domingo" -> "Domingo"
                    else -> day.trim().replaceFirstChar { it.uppercaseChar() }
                }
            }
    }

    private fun formatDayNumbers(days: List<Int>): String {
        val names = mapOf(
            1 to "Lun",
            2 to "Mar",
            3 to "Mié",
            4 to "Jue",
            5 to "Vie",
            6 to "Sáb",
            7 to "Dom"
        )
        return days.sorted().mapNotNull { names[it] }.joinToString(", ")
    }

    fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toInt().toString()
        else value.toBigDecimal().stripTrailingZeros().toPlainString()
    }
}
