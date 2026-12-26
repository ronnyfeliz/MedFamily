package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.ReportTreatmentSummary
import com.feliz.medfamilia.data.model.Treatment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure builder and integrity validator for mandatory treatment identification & tracking
 * records included in all exported MedFamily reports.
 *
 * Strictly uses real database fields without inventing patient names or artificial dates.
 */
object TreatmentReportSummaryHelper {

    const val UNFINISHED_LABEL = "Sin finalizar"

    private val isoDateFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val strictSlashFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)

    private val placeholderNames = setOf("n/a", "na", "sin paciente", "desconocido", "ninguno", "-")

    fun parseDatabaseDateOrNull(raw: String?): LocalDate? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        val isoCandidate = if (cleaned.length >= 10 && cleaned[4] == '-' && cleaned[7] == '-') {
            cleaned.substring(0, 10)
        } else {
            cleaned
        }
        return runCatching { LocalDate.parse(isoCandidate, isoDateFormatter) }.getOrNull()
            ?: runCatching { LocalDate.parse(cleaned, strictSlashFormatter) }.getOrNull()
    }

    fun parseStrictSlashDateOrNull(raw: String?): LocalDate? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        return runCatching { LocalDate.parse(cleaned, strictSlashFormatter) }.getOrNull()
    }

    fun formatStrictSlashDateOrNull(raw: String?): String? =
        parseDatabaseDateOrNull(raw)?.format(strictSlashFormatter)

    fun formatMillisAsStrictSlashDateOrNull(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        if (millis <= 0L) return null
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().format(strictSlashFormatter)
    }

    /**
     * Maps stored DB treatment state into standardized report labels without altering reality.
     */
    fun normalizeStatusLabel(treatment: Treatment): String {
        val rawState = if (treatment.archived && treatment.archivedFromEstado.isNotBlank()) {
            treatment.archivedFromEstado
        } else {
            treatment.estado
        }.trim().lowercase(Locale.ROOT)

        return when (rawState) {
            "activo", "en curso", "en progreso" -> "En curso"
            "completado", "finalizado", "terminado" -> "Completado"
            "pendiente", "programado" -> "Pendiente"
            "suspendido", "pausado" -> "Suspendido"
            "cancelado", "anulado" -> "Cancelado"
            "" -> ""
            else -> rawState.replaceFirstChar { it.uppercaseChar() }
        }
    }

    fun buildSummary(
        treatment: Treatment,
        patientById: Map<String, Patient> = emptyMap(),
        zone: ZoneId = ZoneId.systemDefault()
    ): ReportTreatmentSummary {
        val errors = mutableListOf<String>()

        val resolvedPatient = treatment.patientName.trim()
            .ifBlank { patientById[treatment.patientId]?.nombre?.trim().orEmpty() }
        val resolvedTreatmentName = treatment.nombre.trim()
        val normalizedStatus = normalizeStatusLabel(treatment)

        val startLocal = parseDatabaseDateOrNull(treatment.fechaInicio)
        val formattedStart = startLocal?.format(strictSlashFormatter).orEmpty()

        val labelRef = resolvedTreatmentName.ifBlank { treatment.treatmentId.ifBlank { "sin nombre" } }

        if (resolvedPatient.isBlank() || resolvedPatient.lowercase(Locale.ROOT) in placeholderNames) {
            errors += "El tratamiento '$labelRef' no tiene un paciente identificado en la base de datos."
        }
        if (resolvedTreatmentName.isBlank()) {
            errors += "Un tratamiento incluido en el reporte (ID: ${treatment.treatmentId.ifBlank { "sin ID" }}) no tiene nombre registrado."
        }
        if (startLocal == null) {
            errors += "El tratamiento '$labelRef' no tiene una fecha de inicio válida registrada."
        }
        if (normalizedStatus.isBlank()) {
            errors += "El tratamiento '$labelRef' no tiene un estado actualizado registrado."
        }

        val resolvedEndLocal: LocalDate?
        val formattedEnd: String
        when (normalizedStatus) {
            "Completado" -> {
                resolvedEndLocal = parseDatabaseDateOrNull(treatment.completedDate)
                    ?: parseDatabaseDateOrNull(treatment.finalizedAt)
                    ?: (treatment.completedAt.takeIf { it > 0L }
                        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() })
                    ?: parseDatabaseDateOrNull(treatment.fechaFin)
                if (resolvedEndLocal == null) {
                    errors += "El tratamiento '$labelRef' figura como Completado pero no tiene una fecha de finalización registrada."
                    formattedEnd = ""
                } else {
                    formattedEnd = resolvedEndLocal.format(strictSlashFormatter)
                }
            }
            "Cancelado" -> {
                // Only use stored cancellation/finalization timestamp if recorded; avoid using planned future fechaFin.
                resolvedEndLocal = parseDatabaseDateOrNull(treatment.finalizedAt)
                    ?: parseDatabaseDateOrNull(treatment.completedDate)
                    ?: (treatment.completedAt.takeIf { it > 0L }
                        ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() })
                formattedEnd = resolvedEndLocal?.format(strictSlashFormatter) ?: UNFINISHED_LABEL
            }
            else -> {
                // "En curso", "Pendiente", "Suspendido" must never show a fictitious or future end date.
                resolvedEndLocal = null
                formattedEnd = UNFINISHED_LABEL
            }
        }

        if (startLocal != null && resolvedEndLocal != null && resolvedEndLocal.isBefore(startLocal)) {
            errors += "El tratamiento '$labelRef' tiene una fecha de finalización (${resolvedEndLocal.format(strictSlashFormatter)}) anterior a su fecha de inicio (${startLocal.format(strictSlashFormatter)})."
        }

        return ReportTreatmentSummary(
            treatmentId = treatment.treatmentId,
            patientName = resolvedPatient,
            treatmentName = resolvedTreatmentName,
            startDate = formattedStart,
            endDate = formattedEnd,
            status = normalizedStatus,
            validationErrors = errors.distinct()
        )
    }

    fun buildSummaries(
        treatments: List<Treatment>,
        patientById: Map<String, Patient> = emptyMap(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ReportTreatmentSummary> = treatments
        .distinctBy { it.treatmentId.ifBlank { "${it.patientId}_${it.nombre}_${it.fechaInicio}" } }
        .sortedWith(
            compareBy<Treatment>(
                { parseDatabaseDateOrNull(it.fechaInicio) ?: LocalDate.MAX },
                { it.patientName.lowercase(Locale.ROOT) },
                { it.nombre.lowercase(Locale.ROOT) }
            )
        )
        .map { buildSummary(it, patientById, zone) }

    fun validateExportData(
        module: String,
        patientSummaryName: String,
        treatmentSummaryName: String,
        treatmentSummaries: List<ReportTreatmentSummary>,
        validationWarnings: List<String>,
        rowCount: Int
    ): List<String> {
        val errors = mutableListOf<String>()
        errors += validationWarnings.filter { it.isNotBlank() }

        treatmentSummaries.forEach { ts ->
            errors += ts.validationErrors
            val ref = ts.treatmentName.ifBlank { ts.treatmentId.ifBlank { "sin nombre" } }
            if (ts.patientName.isBlank() || ts.patientName.trim().lowercase(Locale.ROOT) in placeholderNames) {
                errors += "Falta identificar el paciente real del tratamiento '$ref'."
            }
            if (ts.treatmentName.isBlank()) {
                errors += "Falta el nombre específico de uno de los tratamientos del reporte."
            }
            val startParsed = parseStrictSlashDateOrNull(ts.startDate)
            if (startParsed == null) {
                errors += "La fecha de inicio del tratamiento '$ref' es obligatoria en formato DD/MM/AAAA."
            }
            if (ts.status.isBlank()) {
                errors += "Falta el estado actualizado del tratamiento '$ref'."
            }
            when (ts.status.trim()) {
                "Completado" -> {
                    val endParsed = parseStrictSlashDateOrNull(ts.endDate)
                    if (endParsed == null) {
                        errors += "El tratamiento '$ref' está Completado y debe incluir su fecha exacta de finalización."
                    } else if (startParsed != null && endParsed.isBefore(startParsed)) {
                        errors += "La fecha de finalización de '$ref' no puede ser anterior a la fecha de inicio."
                    }
                }
                "En curso", "Pendiente", "Suspendido" -> {
                    if (!ts.endDate.equals(UNFINISHED_LABEL, ignoreCase = true)) {
                        errors += "El tratamiento '$ref' (${ts.status}) no debe mostrar una fecha de finalización ficticia."
                    }
                }
                "Cancelado" -> {
                    if (!ts.endDate.equals(UNFINISHED_LABEL, ignoreCase = true)) {
                        val endParsed = parseStrictSlashDateOrNull(ts.endDate)
                        if (endParsed == null) {
                            errors += "Fecha de cancelación inválida para el tratamiento '$ref'."
                        } else if (startParsed != null && endParsed.isBefore(startParsed)) {
                            errors += "La fecha de cancelación de '$ref' no puede ser anterior a la fecha de inicio."
                        }
                    }
                }
            }
        }

        if (module.equals("Tratamientos", ignoreCase = true) &&
            treatmentSummaries.isEmpty() &&
            rowCount > 0 &&
            (patientSummaryName.isBlank() || treatmentSummaryName.isBlank())
        ) {
            errors += "El reporte de tratamientos requiere identificación válida de paciente y tratamiento antes de exportar."
        }

        return errors.distinct()
    }
}
