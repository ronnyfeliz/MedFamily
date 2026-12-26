package com.feliz.medfamilia.util

import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Formateadores puros en UTF-8 (JSON, TXT, CSV y XLSX OOXML de 5 hojas) para exportación de
 * Tratamientos e Historial Médico. Sin dependencias de Android/org.json para garantizar
 * portabilidad JVM y multiplataforma.
 */
object MedicalExportFormatter {

    val TREATMENT_XLSX_SHEETS: List<String> = listOf(
        "Resumen del tratamiento",
        "Medicamentos",
        "Horarios y dosificaciones",
        "Historial de administraciones",
        "Reversiones y modificaciones"
    )

    private fun jsonStr(value: String?): String {
        if (value == null) return "null"
        return buildString(value.length + 2) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            append(String.format("\\u%04x", ch.code))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
            append('"')
        }
    }

    private fun jsonNum(value: Number?): String {
        if (value == null) return "null"
        if (value is Double && (!value.isFinite())) return "null"
        return value.toString()
    }

    private fun jsonStrList(items: List<String>): String =
        items.joinToString(prefix = "[", postfix = "]", separator = ", ") { jsonStr(it) }

    private fun csvCell(value: String): String =
        "\"${value.replace("\"", "\"\"")}\""

    private fun xmlEscape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch == '\'' -> append("&apos;")
                ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> Unit
                else -> append(ch)
            }
        }
    }

    private fun excelColName(colIndexZeroBased: Int): String {
        var idx = colIndexZeroBased
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    // ==================== JSON ====================

    fun buildTreatmentJson(doc: TreatmentExportDocument): String = buildString {
        appendLine("{")
        appendLine("""  "schemaVersion": "2.0",""")
        appendLine("""  "documentType": "MEDFAMILY_TREATMENTS_EXPORT",""")
        appendLine("""  "documentId": ${jsonStr(doc.documentId)},""")
        appendLine("""  "application": "MedFamily",""")
        appendLine("""  "appVersion": ${jsonStr(doc.appVersion)},""")
        appendLine("""  "developer": "INNOVATECH",""")
        appendLine("""  "title": ${jsonStr(doc.title)},""")
        appendLine("""  "subtitle": ${jsonStr(doc.subtitle)},""")
        appendLine("""  "scope": ${jsonStr(doc.scope.name)},""")
        appendLine("""  "scopeLabel": ${jsonStr(doc.scopeLabel)},""")
        appendLine("""  "patientFilterSummary": ${jsonStr(doc.patientFilterSummary)},""")
        appendLine("""  "generatedAt": ${jsonStr(doc.generatedAtIso)},""")
        appendLine("""  "generatedAtDisplay": ${jsonStr(doc.generatedAtDisplay)},""")
        appendLine("""  "generatedByUid": ${jsonStr(doc.generatedByUid)},""")
        appendLine("""  "generatedByName": ${jsonStr(doc.generatedByName)},""")
        appendLine("""  "options": {""")
        appendLine("""    "summaryOnly": ${doc.options.summaryOnly},""")
        appendLine("""    "includeAdministrationHistory": ${doc.options.includeAdministrationHistory},""")
        appendLine("""    "includeReversions": ${doc.options.includeReversions},""")
        appendLine("""    "includeObservations": ${doc.options.includeObservations},""")
        appendLine("""    "includeProfessionalInfo": ${doc.options.includeProfessionalInfo},""")
        appendLine("""    "includeFinancialInfo": ${doc.options.includeFinancialInfo}""")
        appendLine("""  },""")
        appendLine("""  "financialNote": ${jsonStr(doc.financialNote)},""")
        appendLine("""  "treatmentCount": ${doc.treatments.size},""")
        appendLine("""  "administrationCount": ${doc.administrations.size},""")
        appendLine("""  "evolutionEventCount": ${doc.reversionsAndEvolution.size},""")
        appendLine("""  "treatments": [""")
        doc.treatments.forEachIndexed { idx, tr ->
            appendTreatmentJson(this, tr, "    ")
            if (idx < doc.treatments.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ],")
        appendLine("""  "administrations": [""")
        doc.administrations.forEachIndexed { idx, a ->
            val comma = if (idx < doc.administrations.lastIndex) "," else ""
            appendLine(
                """    {"logId": ${jsonStr(a.logId)}, "sourceSystem": ${jsonStr(a.sourceSystem)}, "treatmentId": ${jsonStr(a.treatmentId)}, "treatmentName": ${jsonStr(a.treatmentName)}, "patientId": ${jsonStr(a.patientId)}, "patientName": ${jsonStr(a.patientName)}, "medicationId": ${jsonStr(a.medicationId)}, "medicationName": ${jsonStr(a.medicationName)}, "scheduledDate": ${jsonStr(a.scheduledDate)}, "scheduledTime": ${jsonStr(a.scheduledTime)}, "actualTime": ${jsonStr(a.actualTime)}, "administeredAtMillis": ${a.administeredAtMillis}, "status": ${jsonStr(a.estado)}, "prescribedQuantity": ${jsonNum(a.prescribedQuantity)}, "administeredQuantity": ${jsonNum(a.administeredQuantity)}, "unitLabel": ${jsonStr(a.unitLabel)}, "isDifferentDose": ${a.isDifferentDose}, "isNotTaken": ${a.isNotTaken}, "missedSource": ${jsonStr(a.missedSource)}, "isAutoMissed": ${a.isAutoMissed}, "outOfSchedule": ${a.fueraDeHorario}, "reason": ${jsonStr(a.motivoORazon)}, "observations": ${jsonStr(a.observaciones)}, "responsibleName": ${jsonStr(a.responsibleName)}, "planId": ${jsonStr(a.planId)}, "planVersion": ${jsonNum(a.planVersion)}, "correctsLogId": ${jsonStr(a.correctsLogId)}, "supersededByLogId": ${jsonStr(a.supersededByLogId)}}$comma"""
            )
        }
        appendLine("  ],")
        appendLine("""  "reversionsAndEvolution": [""")
        doc.reversionsAndEvolution.forEachIndexed { idx, ev ->
            val comma = if (idx < doc.reversionsAndEvolution.lastIndex) "," else ""
            appendLine(
                """    {"eventId": ${jsonStr(ev.eventId)}, "treatmentId": ${jsonStr(ev.treatmentId)}, "treatmentName": ${jsonStr(ev.treatmentName)}, "date": ${jsonStr(ev.date)}, "time": ${jsonStr(ev.time)}, "category": ${jsonStr(ev.category)}, "entityName": ${jsonStr(ev.entityName)}, "previousState": ${jsonStr(ev.previousState)}, "newState": ${jsonStr(ev.newState)}, "reason": ${jsonStr(ev.reason)}, "responsibleName": ${jsonStr(ev.responsibleName)}, "source": ${jsonStr(ev.source)}}$comma"""
            )
        }
        appendLine("  ]")
        append("}")
    }

    fun buildHistoryJson(doc: MedicalHistoryExportDocument): String = buildString {
        appendLine("{")
        appendLine("""  "schemaVersion": "1.0",""")
        appendLine("""  "documentType": "MEDFAMILY_MEDICAL_HISTORY_EXPORT",""")
        appendLine("""  "documentId": ${jsonStr(doc.documentId)},""")
        appendLine("""  "application": "MedFamily",""")
        appendLine("""  "appVersion": ${jsonStr(doc.appVersion)},""")
        appendLine("""  "developer": "INNOVATECH",""")
        appendLine("""  "title": ${jsonStr(doc.title)},""")
        appendLine("""  "subtitle": ${jsonStr(doc.subtitle)},""")
        appendLine("""  "scope": ${jsonStr(doc.scope.name)},""")
        appendLine("""  "scopeLabel": ${jsonStr(doc.scopeLabel)},""")
        appendLine("""  "periodLabel": ${jsonStr(doc.periodLabel)},""")
        appendLine("""  "startDate": ${jsonStr(doc.startDateIso)},""")
        appendLine("""  "endDate": ${jsonStr(doc.endDateIso)},""")
        appendLine("""  "generatedAt": ${jsonStr(doc.generatedAtIso)},""")
        appendLine("""  "generatedAtDisplay": ${jsonStr(doc.generatedAtDisplay)},""")
        appendLine("""  "generatedByUid": ${jsonStr(doc.generatedByUid)},""")
        appendLine("""  "generatedByName": ${jsonStr(doc.generatedByName)},""")

        appendLine("""  "patients": [""")
        doc.patients.forEachIndexed { idx, p ->
            appendLine("    {")
            appendLine("""      "patientId": ${jsonStr(p.patientId)},""")
            appendLine("""      "familyId": ${jsonStr(p.familyId)},""")
            appendLine("""      "userId": ${jsonStr(p.userId)},""")
            appendLine("""      "nombre": ${jsonStr(p.nombre)},""")
            appendLine("""      "fechaNacimiento": ${jsonStr(p.fechaNacimiento)},""")
            appendLine("""      "sexo": ${jsonStr(p.sexo)},""")
            appendLine("""      "parentesco": ${jsonStr(p.parentesco)},""")
            appendLine("""      "grupoSanguineo": ${jsonStr(p.grupoSanguineo)},""")
            appendLine("""      "telefono": ${jsonStr(p.telefono)},""")
            appendLine("""      "email": ${jsonStr(p.email)},""")
            appendLine("""      "alergias": ${jsonStr(p.alergias)},""")
            appendLine("""      "condicionesMedicas": ${jsonStr(p.condicionesMedicas)},""")
            appendLine("""      "observaciones": ${jsonStr(p.observaciones)},""")
            appendLine("""      "completedTreatmentsSnapshot": [""")
            p.completedTreatments.forEachIndexed { cIdx, c ->
                val comma = if (cIdx < p.completedTreatments.lastIndex) "," else ""
                appendLine(
                    """        {"treatmentId": ${jsonStr(c.treatmentId)}, "treatmentName": ${jsonStr(c.treatmentName)}, "treatmentType": ${jsonStr(c.treatmentType)}, "startDate": ${jsonStr(c.startDate)}, "completedDate": ${jsonStr(c.completedDate)}, "completedTime": ${jsonStr(c.completedTime)}, "durationText": ${jsonStr(c.durationText)}, "completedSessions": ${c.completedSessions}, "totalSessions": ${c.totalSessions}, "completionPercentage": ${c.completionPercentage}, "responsibleProfessional": ${jsonStr(c.responsibleProfessional)}}$comma"""
                )
            }
            appendLine("      ]")
            append("    }")
            if (idx < doc.patients.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ],")

        appendLine("""  "treatments": [""")
        doc.treatments.forEachIndexed { idx, tr ->
            appendTreatmentJson(this, tr, "    ")
            if (idx < doc.treatments.lastIndex) append(",")
            appendLine()
        }
        appendLine("  ],")

        appendLine("""  "administrations": [""")
        doc.administrations.forEachIndexed { idx, a ->
            val comma = if (idx < doc.administrations.lastIndex) "," else ""
            appendLine(
                """    {"logId": ${jsonStr(a.logId)}, "sourceSystem": ${jsonStr(a.sourceSystem)}, "treatmentId": ${jsonStr(a.treatmentId)}, "treatmentName": ${jsonStr(a.treatmentName)}, "patientId": ${jsonStr(a.patientId)}, "patientName": ${jsonStr(a.patientName)}, "medicationId": ${jsonStr(a.medicationId)}, "medicationName": ${jsonStr(a.medicationName)}, "scheduledDate": ${jsonStr(a.scheduledDate)}, "scheduledTime": ${jsonStr(a.scheduledTime)}, "actualTime": ${jsonStr(a.actualTime)}, "administeredAtMillis": ${a.administeredAtMillis}, "status": ${jsonStr(a.estado)}, "prescribedQuantity": ${jsonNum(a.prescribedQuantity)}, "administeredQuantity": ${jsonNum(a.administeredQuantity)}, "unitLabel": ${jsonStr(a.unitLabel)}, "isDifferentDose": ${a.isDifferentDose}, "isNotTaken": ${a.isNotTaken}, "missedSource": ${jsonStr(a.missedSource)}, "isAutoMissed": ${a.isAutoMissed}, "outOfSchedule": ${a.fueraDeHorario}, "reason": ${jsonStr(a.motivoORazon)}, "observations": ${jsonStr(a.observaciones)}, "responsibleName": ${jsonStr(a.responsibleName)}, "responsibleUid": ${jsonStr(a.responsibleUid)}, "planId": ${jsonStr(a.planId)}, "planVersion": ${jsonNum(a.planVersion)}, "correctsLogId": ${jsonStr(a.correctsLogId)}, "supersededByLogId": ${jsonStr(a.supersededByLogId)}}$comma"""
            )
        }
        appendLine("  ],")

        appendLine("""  "correctionsAndReversions": [""")
        doc.corrections.forEachIndexed { idx, c ->
            val comma = if (idx < doc.corrections.lastIndex) "," else ""
            appendLine(
                """    {"recordId": ${jsonStr(c.recordId)}, "date": ${jsonStr(c.date)}, "time": ${jsonStr(c.time)}, "category": ${jsonStr(c.category)}, "entityName": ${jsonStr(c.entityName)}, "previousState": ${jsonStr(c.previousState)}, "newState": ${jsonStr(c.newState)}, "reason": ${jsonStr(c.reason)}, "responsibleName": ${jsonStr(c.responsibleName)}, "source": ${jsonStr(c.source)}}$comma"""
            )
        }
        appendLine("  ],")

        appendLine("""  "therapies": [""")
        doc.therapies.forEachIndexed { idx, th ->
            val comma = if (idx < doc.therapies.lastIndex) "," else ""
            appendLine(
                """    {"therapyId": ${jsonStr(th.therapyId)}, "patientId": ${jsonStr(th.patientId)}, "patientName": ${jsonStr(th.patientName)}, "name": ${jsonStr(th.name)}, "type": ${jsonStr(th.type)}, "status": ${jsonStr(th.statusLabel)}, "startDate": ${jsonStr(th.startDate)}, "endDateOrStatus": ${jsonStr(th.endDateOrStatus)}, "professional": ${jsonStr(th.professional)}, "progressPercent": ${jsonNum(th.progressPercent)}, "completedSessions": ${th.completedSessions}, "plannedSessions": ${th.plannedSessions}, "objectives": ${jsonStr(th.objectives)}}$comma"""
            )
        }
        appendLine("  ]")
        append("}")
    }

    private fun appendTreatmentJson(sb: StringBuilder, tr: ExportedTreatmentRecord, indent: String) {
        val i2 = "$indent  "
        val i3 = "$i2  "
        sb.appendLine("$indent{")
        sb.appendLine("""$i2"treatmentId": ${jsonStr(tr.treatmentId)},""")
        sb.appendLine("""$i2"familyId": ${jsonStr(tr.familyId)},""")
        sb.appendLine("""$i2"familyName": ${jsonStr(tr.familyName)},""")
        sb.appendLine("""$i2"userId": ${jsonStr(tr.userId)},""")
        sb.appendLine("""$i2"ownerId": ${jsonStr(tr.ownerId)},""")
        sb.appendLine("""$i2"creatorName": ${jsonStr(tr.creatorName)},""")
        sb.appendLine("""$i2"createdAtMillis": ${tr.createdAtMillis},""")
        sb.appendLine("""$i2"createdAtDisplay": ${jsonStr(tr.createdAtDisplay)},""")
        sb.appendLine("""$i2"patientId": ${jsonStr(tr.patientId)},""")
        sb.appendLine("""$i2"patientName": ${jsonStr(tr.patientName)},""")
        if (tr.patientBirthDate.isNotBlank()) {
            sb.appendLine("""$i2"patientBirthDate": ${jsonStr(tr.patientBirthDate)},""")
        }
        sb.appendLine("""$i2"name": ${jsonStr(tr.nombre)},""")
        sb.appendLine("""$i2"treatmentType": ${jsonStr(tr.tipoTratamiento)},""")
        sb.appendLine("""$i2"description": ${jsonStr(tr.description)},""")
        sb.appendLine("""$i2"status": ${jsonStr(tr.estado)},""")
        sb.appendLine("""$i2"startDate": ${jsonStr(tr.fechaInicio)},""")
        sb.appendLine("""$i2"endDate": ${jsonStr(tr.fechaFin)},""")
        sb.appendLine("""$i2"completedDate": ${jsonStr(tr.completedDate)},""")
        sb.appendLine("""$i2"completedTime": ${jsonStr(tr.completedTime)},""")
        sb.appendLine("""$i2"completionDurationText": ${jsonStr(tr.completionDurationText)},""")
        sb.appendLine("""$i2"calendarDuration": ${jsonStr(tr.duracionCalendario)},""")
        sb.appendLine("""$i2"effectiveDuration": ${jsonStr(tr.duracionEfectiva)},""")
        sb.appendLine("""$i2"accumulatedSuspensionTime": ${jsonStr(tr.tiempoSuspensionAcumulado)},""")
        sb.appendLine("""$i2"suspensionsCount": ${tr.suspensionsCount},""")
        sb.appendLine("""$i2"completionPercentage": ${tr.completionPercentage},""")
        sb.appendLine("""$i2"responsibleProfessional": ${jsonStr(tr.responsibleProfessional)},""")
        sb.appendLine("""$i2"assignedMembers": ${jsonStrList(tr.assignedMemberNames)},""")
        sb.appendLine("""$i2"notes": ${jsonStr(tr.notas)},""")
        sb.appendLine("""$i2"suspendReason": ${jsonStr(tr.suspendReason)},""")
        sb.appendLine("""$i2"finalizedAt": ${jsonStr(tr.finalizedAt)},""")
        sb.appendLine("""$i2"finalizedByName": ${jsonStr(tr.finalizedByName)},""")
        sb.appendLine("""$i2"finalizationReason": ${jsonStr(tr.finalizationReason)},""")
        sb.appendLine("""$i2"reopenedAt": ${jsonStr(tr.reopenedAt)},""")
        sb.appendLine("""$i2"reopenedByName": ${jsonStr(tr.reopenedByName)},""")
        sb.appendLine("""$i2"financialSummary": ${jsonStr(tr.financialSummary)},""")
        sb.appendLine("""$i2"archived": ${tr.archived},""")
        sb.appendLine("""$i2"medications": [""")
        tr.medications.forEachIndexed { mIdx, m ->
            val i4 = "$i3  "
            sb.appendLine("$i3{")
            sb.appendLine("""$i4"medicationId": ${jsonStr(m.medicationId)},""")
            sb.appendLine("""$i4"name": ${jsonStr(m.nombre)},""")
            sb.appendLine("""$i4"type": ${jsonStr(m.tipo)},""")
            sb.appendLine("""$i4"concentration": ${jsonStr(m.concentracion)},""")
            sb.appendLine("""$i4"presentation": ${jsonStr(m.presentacion)},""")
            sb.appendLine("""$i4"measurementUnit": ${jsonStr(m.unidadMedida)},""")
            sb.appendLine("""$i4"route": ${jsonStr(m.viaAdministracion)},""")
            sb.appendLine("""$i4"prescribedDose": ${jsonNum(m.dosisPrescrita)},""")
            sb.appendLine("""$i4"quantityPerAdministration": ${jsonNum(m.cantidadPorToma)},""")
            sb.appendLine("""$i4"frequency": ${jsonStr(m.frecuencia)},""")
            sb.appendLine("""$i4"startDate": ${jsonStr(m.fechaInicio)},""")
            sb.appendLine("""$i4"endDate": ${jsonStr(m.fechaFin)},""")
            sb.appendLine("""$i4"indications": ${jsonStr(m.indicaciones)},""")
            sb.appendLine("""$i4"observations": ${jsonStr(m.observaciones)},""")
            sb.appendLine("""$i4"medicationStatus": ${jsonStr(m.estadoMedicamento)},""")
            sb.appendLine("""$i4"currentStock": ${jsonNum(m.stockActual)},""")
            sb.appendLine("""$i4"minimumStock": ${jsonNum(m.stockMinimo)},""")
            sb.appendLine("""$i4"archived": ${m.archived},""")
            sb.appendLine("""$i4"deletedAtMillis": ${jsonNum(m.deletedAtMillis)},""")
            sb.appendLine("""$i4"dosingModality": ${jsonStr(m.modalityCode)},""")
            sb.appendLine("""$i4"dosingModalityLabel": ${jsonStr(m.modalityLabel)},""")
            sb.appendLine("""$i4"planVersion": ${m.planVersion},""")
            sb.appendLine("""$i4"effectiveFromDate": ${jsonStr(m.effectiveFromDate)},""")
            sb.appendLine("""$i4"effectiveUntilDate": ${jsonStr(m.effectiveUntilDate)},""")
            sb.appendLine("""$i4"administrationDays": ${jsonStrList(m.daysOfWeekLabels)},""")

            sb.appendLine("""$i4"schedules": [""")
            m.schedules.forEachIndexed { sIdx, s ->
                val c = if (sIdx < m.schedules.lastIndex) "," else ""
                sb.appendLine("""$i4  {"scheduleId": ${jsonStr(s.scheduleId)}, "time": ${jsonStr(s.hora)}, "windowEnd": ${jsonStr(s.ventanaFin)}, "dose": ${jsonNum(s.dosis)}, "daysOfWeek": ${jsonStrList(s.diasSemana)}}$c""")
            }
            sb.appendLine("""$i4],""")

            sb.appendLine("""$i4"phases": [""")
            m.phases.forEachIndexed { pIdx, ph ->
                val c = if (pIdx < m.phases.lastIndex) "," else ""
                sb.appendLine("""$i4  {"phaseId": ${jsonStr(ph.phaseId)}, "name": ${jsonStr(ph.name)}, "startDate": ${jsonStr(ph.startDate)}, "endDate": ${jsonStr(ph.endDate)}, "quantity": ${jsonNum(ph.quantity)}, "unit": ${jsonStr(ph.unitLabel)}, "schedules": ${jsonStrList(ph.schedules)}, "daysOfWeek": ${jsonStrList(ph.daysOfWeekLabels)}}$c""")
            }
            sb.appendLine("""$i4],""")

            sb.appendLine("""$i4"customCalendarEntries": [""")
            m.customEntries.forEachIndexed { ceIdx, ce ->
                val c = if (ceIdx < m.customEntries.lastIndex) "," else ""
                sb.appendLine("""$i4  {"entryId": ${jsonStr(ce.entryId)}, "date": ${jsonStr(ce.date)}, "time": ${jsonStr(ce.time)}, "quantity": ${jsonNum(ce.quantity)}, "unit": ${jsonStr(ce.unitLabel)}, "notes": ${jsonStr(ce.notes)}}$c""")
            }
            sb.appendLine("""$i4],""")

            if (m.prnDetails != null) {
                sb.appendLine("""$i4"prnConfig": {"indication": ${jsonStr(m.prnDetails.indication)}, "minIntervalMinutes": ${jsonNum(m.prnDetails.minIntervalMinutes)}, "maxDailyQuantity": ${jsonNum(m.prnDetails.maxDailyQuantity)}},""")
            } else {
                sb.appendLine("""$i4"prnConfig": null,""")
            }

            sb.appendLine("""$i4"planVersions": [""")
            m.planVersions.forEachIndexed { vIdx, pv ->
                val c = if (vIdx < m.planVersions.lastIndex) "," else ""
                sb.appendLine("""$i4  {"planId": ${jsonStr(pv.planId)}, "version": ${pv.version}, "modality": ${jsonStr(pv.modalityCode)}, "modalityLabel": ${jsonStr(pv.modalityLabel)}, "effectiveFromDate": ${jsonStr(pv.effectiveFromDate)}, "effectiveUntilDate": ${jsonStr(pv.effectiveUntilDate)}, "unit": ${jsonStr(pv.unitLabel)}, "defaultQuantity": ${jsonNum(pv.defaultQuantity)}, "changeReason": ${jsonStr(pv.changeReason)}, "createdByUid": ${jsonStr(pv.createdByUid)}, "createdAt": ${pv.createdAt}, "needsReview": ${pv.needsReview}}$c""")
            }
            sb.appendLine("""$i4]""")
            sb.append("$i3}")
            if (mIdx < tr.medications.lastIndex) sb.append(",")
            sb.appendLine()
        }
        sb.appendLine("$i2]")
        sb.append("$indent}")
    }

    // ==================== TXT ====================

    fun buildTreatmentTxt(doc: TreatmentExportDocument): String = buildString {
        appendLine("========================================================================")
        appendLine("                     MEDFAMILY  |  INNOVATECH                           ")
        appendLine("            EXPORTACIÓN OFICIAL DE TRATAMIENTOS MÉDICOS                 ")
        appendLine("========================================================================")
        appendLine("TÍTULO          : ${doc.title}")
        appendLine("ALCANCE         : ${doc.scopeLabel}")
        if (doc.patientFilterSummary.isNotBlank()) appendLine("FILTRO          : ${doc.patientFilterSummary}")
        appendLine("MODO            : ${if (doc.options.summaryOnly) "Solo resumen" else "Información completa"}")
        appendLine("GENERADO        : ${doc.generatedAtDisplay} (ISO: ${doc.generatedAtIso})")
        if (doc.generatedByName.isNotBlank()) appendLine("USUARIO         : ${doc.generatedByName}")
        appendLine("TRATAMIENTOS    : ${doc.treatments.size}")
        if (!doc.options.summaryOnly && doc.options.includeAdministrationHistory) {
            appendLine("ADMINISTRACIONES: ${doc.administrations.size}")
        }
        if (!doc.options.summaryOnly && doc.options.includeReversions) {
            appendLine("EVOLUCIÓN / REV.: ${doc.reversionsAndEvolution.size}")
        }
        appendLine("VERSIÓN APP     : MedFamily v${doc.appVersion}")
        appendLine("------------------------------------------------------------------------")

        if (doc.treatments.isEmpty()) {
            appendLine("\nNo hay tratamientos disponibles dentro del alcance seleccionado.")
        } else {
            doc.treatments.forEachIndexed { idx, tr ->
                appendLine()
                appendLine("[${idx + 1}] TRATAMIENTO: ${tr.nombre.ifBlank { "Sin título" }} (ID: ${tr.treatmentId})")
                appendLine("    Paciente              : ${tr.patientName.ifBlank { "No asignado" }}")
                if (tr.patientBirthDate.isNotBlank()) {
                    appendLine("    Fecha nacimiento      : ${tr.patientBirthDate}")
                }
                appendLine("    Estado actual         : ${tr.estado}" + if (tr.archived) " (Archivado en catálogo)" else "")
                appendLine("    Tipo                  : ${tr.tipoTratamiento}")
                if (tr.familyName.isNotBlank()) appendLine("    Familia asociada      : ${tr.familyName}")
                if (tr.creatorName.isNotBlank()) appendLine("    Creador               : ${tr.creatorName}")
                if (tr.createdAtDisplay.isNotBlank()) appendLine("    Fecha de creación     : ${tr.createdAtDisplay}")
                appendLine("    Fecha de inicio       : ${tr.fechaInicio.ifBlank { "No registrada" }}")
                appendLine("    Fecha de finalización : ${tr.fechaFin.ifBlank { if (tr.completedDate.isNotBlank()) tr.completedDate else "En curso / sin fecha de finalización" }}")
                if (tr.duracionCalendario.isNotBlank()) appendLine("    Duración calendario   : ${tr.duracionCalendario}")
                if (tr.duracionEfectiva.isNotBlank()) appendLine("    Duración efectiva     : ${tr.duracionEfectiva}")
                if (tr.tiempoSuspensionAcumulado.isNotBlank()) appendLine("    Suspensión acumulada  : ${tr.tiempoSuspensionAcumulado}")
                if (tr.completionPercentage > 0 || tr.completedDate.isNotBlank()) {
                    appendLine("    Cumplimiento          : ${tr.completionPercentage}% ${if (tr.completionDurationText.isNotBlank()) "· ${tr.completionDurationText}" else ""}")
                }
                if (tr.responsibleProfessional.isNotBlank()) {
                    appendLine("    Profesional resp.     : ${tr.responsibleProfessional}")
                }
                if (tr.assignedMemberNames.isNotEmpty()) {
                    appendLine("    Integrantes           : ${tr.assignedMemberNames.joinToString(", ")}")
                }
                if (tr.description.isNotBlank()) appendLine("    Descripción           : ${tr.description}")
                if (tr.notas.isNotBlank()) appendLine("    Observaciones         : ${tr.notas}")
                if (tr.suspendReason.isNotBlank()) appendLine("    Motivo suspensión     : ${tr.suspendReason}")
                if (tr.finalizedAt.isNotBlank()) {
                    appendLine("    Finalizado el         : ${tr.finalizedAt}" + if (tr.finalizedByName.isNotBlank()) " por ${tr.finalizedByName}" else "")
                }
                if (tr.finalizationReason.isNotBlank()) appendLine("    Motivo finalización   : ${tr.finalizationReason}")
                if (tr.reopenedAt.isNotBlank()) {
                    appendLine("    Reabierto el          : ${tr.reopenedAt}" + if (tr.reopenedByName.isNotBlank()) " por ${tr.reopenedByName}" else "")
                }
                if (tr.financialSummary.isNotBlank()) appendLine("    Información financiera: ${tr.financialSummary}")

                appendLine("    Medicamentos asociados (${tr.medications.size}):")
                if (tr.medications.isEmpty()) {
                    appendLine("      - Sin medicamentos vinculados actualmente.")
                } else {
                    tr.medications.forEachIndexed { mIdx, m ->
                        appendLine("      ${mIdx + 1}. ${m.nombre} [${m.estadoMedicamento}]")
                        if (m.concentracion.isNotBlank()) appendLine("         Concentración       : ${m.concentracion}")
                        appendLine("         Presentación / Tipo : ${m.presentacion} · Unidad: ${m.unidadMedida}")
                        if (m.viaAdministracion.isNotBlank()) appendLine("         Vía administración  : ${m.viaAdministracion}")
                        appendLine("         Dosis prescrita     : ${ExportPermissionGuard.formatQuantity(m.dosisPrescrita)} ${m.unidadMedida} (por toma: ${ExportPermissionGuard.formatQuantity(m.cantidadPorToma)})")
                        appendLine("         Modalidad           : ${m.modalityLabel} (Plan v${m.planVersion}${if (m.effectiveFromDate.isNotBlank()) ", vigente desde ${m.effectiveFromDate}" else ""}${if (!m.effectiveUntilDate.isNullOrBlank()) " hasta ${m.effectiveUntilDate}" else ""})")
                        if (m.fechaInicio.isNotBlank() || m.fechaFin.isNotBlank()) {
                            appendLine("         Vigencia med.       : Inicio ${m.fechaInicio.ifBlank { "—" }} · Fin ${m.fechaFin.ifBlank { "En curso" }}")
                        }
                        if (m.frecuencia.isNotBlank()) appendLine("         Frecuencia          : ${m.frecuencia}")
                        if (m.indicaciones.isNotBlank()) appendLine("         Indicaciones        : ${m.indicaciones}")
                        if (m.observaciones.isNotBlank()) appendLine("         Observaciones       : ${m.observaciones}")
                        if (m.daysOfWeekLabels.isNotEmpty()) {
                            appendLine("         Días administración : ${m.daysOfWeekLabels.joinToString(", ")}")
                        }
                        if (m.schedules.isNotEmpty()) {
                            val schTxt = m.schedules.joinToString(" | ") { s ->
                                val daysTxt = if (s.diasSemana.isNotEmpty()) " [${s.diasSemana.joinToString(",")}]" else ""
                                val endTxt = if (s.ventanaFin.isNotBlank()) "-${s.ventanaFin}" else ""
                                "${s.hora}$endTxt (${ExportPermissionGuard.formatQuantity(s.dosis)} ${m.unidadMedida}$daysTxt)"
                            }
                            appendLine("         Horarios            : $schTxt")
                        }
                        if (m.phases.isNotEmpty()) {
                            appendLine("         Fases / Dosis progresivas (${m.phases.size}):")
                            m.phases.forEachIndexed { pIdx, ph ->
                                val endLbl = ph.endDate?.takeIf { it.isNotBlank() } ?: "Sin fin"
                                val daysLbl = if (ph.daysOfWeekLabels.isNotEmpty()) " · Días: ${ph.daysOfWeekLabels.joinToString(",")}" else ""
                                val hrsLbl = if (ph.schedules.isNotEmpty()) " · Horarios: ${ph.schedules.joinToString(", ")}" else ""
                                appendLine("           * Etapa ${pIdx + 1} (${ph.name}): ${ph.startDate} al $endLbl -> ${ExportPermissionGuard.formatQuantity(ph.quantity)} ${ph.unitLabel}$daysLbl$hrsLbl")
                            }
                        }
                        if (m.customEntries.isNotEmpty()) {
                            appendLine("         Calendario personalizado (${m.customEntries.size} tomas):")
                            m.customEntries.forEach { ce ->
                                val noteLbl = if (ce.notes.isNotBlank()) " · Nota: ${ce.notes}" else ""
                                appendLine("           * ${ce.date} a las ${ce.time}: ${ExportPermissionGuard.formatQuantity(ce.quantity)} ${ce.unitLabel}$noteLbl")
                            }
                        }
                        m.prnDetails?.let { prn ->
                            appendLine("         Configuración PRN   : Indicación: ${prn.indication.ifBlank { "Según necesidad" }} | Int. mín.: ${prn.minIntervalMinutes?.let { "$it min" } ?: "N/D"} | Máx. diario: ${ExportPermissionGuard.formatQuantity(prn.maxDailyQuantity)}")
                        }
                    }
                }
                appendLine("------------------------------------------------------------------------")
            }
        }

        if (!doc.options.summaryOnly && doc.options.includeAdministrationHistory) {
            appendLine()
            appendLine("HISTORIAL DE ADMINISTRACIONES (${doc.administrations.size})")
            appendLine("------------------------------------------------------------------------")
            if (doc.administrations.isEmpty()) {
                appendLine("  Sin registros de administración disponibles.")
            } else {
                doc.administrations.forEachIndexed { idx, a ->
                    val presStr = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                    val revTag = if (!a.correctsLogId.isNullOrBlank()) " [REVERSIÓN / CORRECCIÓN]" else ""
                    appendLine("  ${idx + 1}. ${a.scheduledDate} ${a.scheduledTime} (Real: ${a.actualTime.ifBlank { "—" }}) | ${a.treatmentName} | ${a.medicationName}")
                    appendLine("     Estado: ${a.estado}$revTag | Dosis prog.: $presStr | Resp.: ${a.responsibleName.ifBlank { "—" }}")
                    if (a.motivoORazon.isNotBlank()) appendLine("     Motivo / Razón: ${a.motivoORazon}")
                    if (a.observaciones.isNotBlank()) appendLine("     Observaciones : ${a.observaciones}")
                }
            }
        }

        if (!doc.options.summaryOnly && doc.reversionsAndEvolution.isNotEmpty()) {
            appendLine()
            appendLine("EVOLUCIÓN, REVERSIONES Y MODIFICACIONES (${doc.reversionsAndEvolution.size})")
            appendLine("------------------------------------------------------------------------")
            doc.reversionsAndEvolution.forEachIndexed { idx, ev ->
                appendLine("  ${idx + 1}. ${ev.date} ${ev.time} | ${ev.category} | ${ev.treatmentName} | ${ev.entityName}")
                appendLine("     ${ev.previousState} -> ${ev.newState} | Resp.: ${ev.responsibleName.ifBlank { "—" }}")
                if (ev.reason.isNotBlank()) appendLine("     Detalle / Motivo: ${ev.reason}")
            }
        }

        if (doc.financialNote.isNotBlank()) {
            appendLine()
            appendLine("NOTA FINANCIERA: ${doc.financialNote}")
        }

        appendLine()
        appendLine("Generado por MedFamily v${doc.appVersion} (INNOVATECH) · Documento de salud confidencial")
        appendLine("========================================================================")
    }

    fun buildHistoryTxt(doc: MedicalHistoryExportDocument): String = buildString {
        appendLine("========================================================================")
        appendLine("                     MEDFAMILY  |  INNOVATECH                           ")
        appendLine("              EXPORTACIÓN DE HISTORIAL MÉDICO FAMILIAR                  ")
        appendLine("========================================================================")
        appendLine("TÍTULO       : ${doc.title}")
        appendLine("ALCANCE      : ${doc.scopeLabel}")
        if (doc.periodLabel.isNotBlank()) appendLine("PERÍODO      : ${doc.periodLabel}")
        appendLine("PACIENTES    : ${doc.patients.size}")
        appendLine("TRATAMIENTOS : ${doc.treatments.size}")
        appendLine("ADMINISTRAC. : ${doc.administrations.size}")
        appendLine("CORRECCIONES : ${doc.corrections.size}")
        appendLine("GENERADO     : ${doc.generatedAtDisplay} (ISO: ${doc.generatedAtIso})")
        if (doc.generatedByName.isNotBlank()) appendLine("USUARIO      : ${doc.generatedByName}")
        appendLine("VERSIÓN APP  : MedFamily v${doc.appVersion}")
        appendLine("------------------------------------------------------------------------")

        doc.patients.forEachIndexed { pIdx, p ->
            appendLine()
            appendLine("PACIENTE [${pIdx + 1}]: ${p.nombre} (ID: ${p.patientId})")
            appendLine("  Parentesco          : ${p.parentesco}")
            if (p.fechaNacimiento.isNotBlank()) appendLine("  Fecha de nacimiento : ${p.fechaNacimiento}")
            if (p.sexo.isNotBlank()) appendLine("  Sexo                : ${p.sexo}")
            if (p.grupoSanguineo.isNotBlank()) appendLine("  Grupo sanguíneo     : ${p.grupoSanguineo}")
            if (p.telefono.isNotBlank()) appendLine("  Teléfono            : ${p.telefono}")
            if (p.email.isNotBlank()) appendLine("  Correo electrónico  : ${p.email}")
            appendLine("  Alergias            : ${p.alergias.ifBlank { "Ninguna registrada" }}")
            appendLine("  Condiciones médicas : ${p.condicionesMedicas.ifBlank { "Ninguna registrada" }}")
            if (p.observaciones.isNotBlank()) appendLine("  Observaciones       : ${p.observaciones}")
        }

        if (doc.treatments.isNotEmpty()) {
            appendLine()
            appendLine("------------------------------------------------------------------------")
            appendLine("TRATAMIENTOS Y MEDICAMENTOS ASOCIADOS (${doc.treatments.size})")
            appendLine("------------------------------------------------------------------------")
            doc.treatments.forEachIndexed { idx, tr ->
                appendLine("  ${idx + 1}. ${tr.nombre} | Paciente: ${tr.patientName} | Estado: ${tr.estado}")
                appendLine("     Modalidad/Tipo: ${tr.tipoTratamiento} | Inicio: ${tr.fechaInicio.ifBlank { "—" }} | Fin: ${tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "En curso" } }}")
                if (tr.notas.isNotBlank()) appendLine("     Indicaciones/Obs.: ${tr.notas}")
                tr.medications.forEach { m ->
                    appendLine("     • ${m.nombre} (${m.presentacion}) [${m.estadoMedicamento}] — ${ExportPermissionGuard.formatQuantity(m.dosisPrescrita)} ${m.unidadMedida} [${m.modalityLabel}]")
                    if (m.phases.isNotEmpty()) {
                        m.phases.forEach { ph ->
                            appendLine("       Fase ${ph.name}: ${ph.startDate} al ${ph.endDate ?: "Sin fin"} · ${ExportPermissionGuard.formatQuantity(ph.quantity)} ${ph.unitLabel}")
                        }
                    }
                    if (m.customEntries.isNotEmpty()) {
                        appendLine("       Calendario personalizado: ${m.customEntries.size} entradas")
                    }
                }
            }
        }

        if (doc.therapies.isNotEmpty()) {
            appendLine()
            appendLine("------------------------------------------------------------------------")
            appendLine("TERAPIAS REGISTRADAS (${doc.therapies.size})")
            appendLine("------------------------------------------------------------------------")
            doc.therapies.forEachIndexed { idx, th ->
                appendLine("  ${idx + 1}. ${th.name} (${th.type}) | Paciente: ${th.patientName} | Estado: ${th.statusLabel}")
                appendLine("     Inicio: ${th.startDate} | ${th.endDateOrStatus} | Sesiones: ${th.completedSessions}/${th.plannedSessions} (${th.progressPercent.toInt()}%)")
                if (th.professional.isNotBlank()) appendLine("     Profesional: ${th.professional}")
                if (th.objectives.isNotBlank()) appendLine("     Objetivos  : ${th.objectives}")
            }
        }

        appendLine()
        appendLine("------------------------------------------------------------------------")
        appendLine("HISTORIAL CRONOLÓGICO DE ADMINISTRACIONES (${doc.administrations.size})")
        appendLine("------------------------------------------------------------------------")
        if (doc.administrations.isEmpty()) {
            appendLine("  Sin registros de administración en el alcance seleccionado.")
        } else {
            doc.administrations.forEachIndexed { idx, a ->
                val presStr = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                val admStr = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() } ?: "—"
                val flags = buildList {
                    if (a.isDifferentDose) add("DOSIS DIFERENTE")
                    if (a.isNotTaken) add(if (a.isAutoMissed) "NO TOMADO (AUTO 24 H)" else "NO TOMADO (MANUAL)")
                    if (a.fueraDeHorario) add("FUERA DE HORARIO")
                    if (!a.correctsLogId.isNullOrBlank()) add("CORRIGE A ${a.correctsLogId}")
                    if (!a.supersededByLogId.isNullOrBlank()) add("REEMPLAZADO POR ${a.supersededByLogId}")
                }
                val flagTxt = if (flags.isNotEmpty()) " [${flags.joinToString(", ")}]" else ""
                appendLine("  ${idx + 1}. ${a.scheduledDate} ${a.scheduledTime} (Real: ${a.actualTime.ifBlank { "—" }}) | ${a.patientName} | ${a.treatmentName}")
                appendLine("     Medicamento: ${a.medicationName} | Estado: ${a.estado}$flagTxt")
                appendLine("     Dosis prescrita: $presStr | Dosis administrada: $admStr | Resp.: ${a.responsibleName.ifBlank { "—" }}")
                if (a.motivoORazon.isNotBlank()) appendLine("     Motivo / Razón   : ${a.motivoORazon}")
                if (a.observaciones.isNotBlank()) appendLine("     Observaciones    : ${a.observaciones}")
            }
        }

        if (doc.corrections.isNotEmpty()) {
            appendLine()
            appendLine("------------------------------------------------------------------------")
            appendLine("TRAZABILIDAD DE CORRECCIONES Y REVERSIONES (${doc.corrections.size})")
            appendLine("------------------------------------------------------------------------")
            doc.corrections.forEachIndexed { idx, c ->
                appendLine("  ${idx + 1}. ${c.date} ${c.time} | ${c.category} | ${c.entityName} | ${c.previousState} -> ${c.newState} | Resp.: ${c.responsibleName}")
                if (c.reason.isNotBlank()) appendLine("     Motivo: ${c.reason}")
            }
        }

        appendLine()
        appendLine("Generado por MedFamily v${doc.appVersion} (INNOVATECH) · Trazabilidad íntegra sin alteración de registros")
        appendLine("========================================================================")
    }

    // ==================== CSV ====================

    fun buildTreatmentCsv(doc: TreatmentExportDocument): String = buildString {
        appendLine("MEDFAMILY - INNOVATECH,${csvCell(doc.title)}")
        appendLine("Alcance,${csvCell(doc.scopeLabel)}")
        appendLine("Generado,${csvCell(doc.generatedAtDisplay)}")
        appendLine("Usuario,${csvCell(doc.generatedByName)}")
        appendLine("Modo,${csvCell(if (doc.options.summaryOnly) "Solo resumen" else "Información completa")}")
        appendLine()

        appendLine("RESUMEN DE TRATAMIENTOS")
        appendLine(
            listOf(
                "Tratamiento ID", "Tratamiento", "Paciente", "Fecha nacimiento", "Estado",
                "Tipo", "Familia", "Creador", "Fecha creación", "Fecha inicio",
                "Fecha finalización", "Duración calendario", "Duración efectiva",
                "Suspensión acumulada", "Profesional responsable", "Observaciones"
            ).joinToString(",") { csvCell(it) }
        )
        doc.treatments.forEach { tr ->
            val endTxt = tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "Sin fecha de finalización" } }
            appendLine(
                listOf(
                    tr.treatmentId, tr.nombre, tr.patientName, tr.patientBirthDate, tr.estado,
                    tr.tipoTratamiento, tr.familyName, tr.creatorName, tr.createdAtDisplay,
                    tr.fechaInicio, endTxt, tr.duracionCalendario, tr.duracionEfectiva,
                    tr.tiempoSuspensionAcumulado, tr.responsibleProfessional, tr.notas
                ).joinToString(",") { csvCell(it) }
            )
        }

        appendLine()
        appendLine("MEDICAMENTOS")
        appendLine(
            listOf(
                "Tratamiento", "Paciente", "Medicamento", "Estado medicamento",
                "Concentración", "Presentación", "Dosis prescrita", "Unidad",
                "Vía administración", "Modalidad", "Frecuencia", "Horarios",
                "Inicio", "Fin", "Indicaciones", "Observaciones"
            ).joinToString(",") { csvCell(it) }
        )
        doc.treatments.forEach { tr ->
            tr.medications.forEach { m ->
                val schSummary = m.schedules.joinToString(" | ") { s ->
                    val end = if (s.ventanaFin.isNotBlank()) "-${s.ventanaFin}" else ""
                    "${s.hora}$end (${ExportPermissionGuard.formatQuantity(s.dosis)} ${m.unidadMedida})"
                }
                appendLine(
                    listOf(
                        tr.nombre, tr.patientName, m.nombre, m.estadoMedicamento,
                        m.concentracion, m.presentacion,
                        ExportPermissionGuard.formatQuantity(m.dosisPrescrita), m.unidadMedida,
                        m.viaAdministracion, m.modalityLabel, m.frecuencia, schSummary,
                        m.fechaInicio, m.fechaFin.ifBlank { "En curso" }, m.indicaciones, m.observaciones
                    ).joinToString(",") { csvCell(it) }
                )
            }
        }

        if (!doc.options.summaryOnly && doc.options.includeAdministrationHistory) {
            appendLine()
            appendLine("HISTORIAL DE ADMINISTRACIONES")
            appendLine(
                listOf(
                    "Fecha", "Hora programada", "Hora real", "Paciente", "Tratamiento",
                    "Medicamento", "Dosis programada", "Dosis administrada", "Estado",
                    "Responsable", "Es reversión", "Motivo / Razón", "Observaciones"
                ).joinToString(",") { csvCell(it) }
            )
            doc.administrations.forEach { a ->
                val pDose = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
                val aDose = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
                appendLine(
                    listOf(
                        a.scheduledDate, a.scheduledTime, a.actualTime, a.patientName, a.treatmentName,
                        a.medicationName, pDose, aDose, a.estado, a.responsibleName,
                        if (!a.correctsLogId.isNullOrBlank()) "Sí" else "No",
                        a.motivoORazon, a.observaciones
                    ).joinToString(",") { csvCell(it) }
                )
            }
        }

        if (!doc.options.summaryOnly && doc.reversionsAndEvolution.isNotEmpty()) {
            appendLine()
            appendLine("REVERSIONES Y MODIFICACIONES")
            appendLine(
                listOf(
                    "Fecha", "Hora", "Categoría", "Tratamiento", "Medicamento / Entidad",
                    "Estado anterior", "Estado nuevo", "Responsable", "Motivo / Detalle"
                ).joinToString(",") { csvCell(it) }
            )
            doc.reversionsAndEvolution.forEach { ev ->
                appendLine(
                    listOf(
                        ev.date, ev.time, ev.category, ev.treatmentName, ev.entityName,
                        ev.previousState, ev.newState, ev.responsibleName, ev.reason
                    ).joinToString(",") { csvCell(it) }
                )
            }
        }
    }

    fun buildHistoryCsv(doc: MedicalHistoryExportDocument): String = buildString {
        appendLine("MEDFAMILY - INNOVATECH,${csvCell(doc.title)}")
        appendLine("Alcance,${csvCell(doc.scopeLabel)}")
        appendLine("Período,${csvCell(doc.periodLabel)}")
        appendLine("Generado,${csvCell(doc.generatedAtDisplay)}")
        appendLine()
        appendLine("PACIENTES")
        appendLine("Nombre,Parentesco,Fecha nacimiento,Sexo,Grupo sanguíneo,Alergias,Condiciones")
        doc.patients.forEach { p ->
            appendLine(listOf(p.nombre, p.parentesco, p.fechaNacimiento, p.sexo, p.grupoSanguineo, p.alergias, p.condicionesMedicas).joinToString(",") { csvCell(it) })
        }
        appendLine()
        appendLine("TRATAMIENTOS")
        appendLine("Paciente,Tratamiento,Inicio,Fin,Estado")
        doc.treatments.forEach { tr ->
            appendLine(listOf(tr.patientName, tr.nombre, tr.fechaInicio, tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "En curso" } }, tr.estado).joinToString(",") { csvCell(it) })
        }
        appendLine()
        appendLine("ADMINISTRACIONES")
        appendLine("Fecha,Hora prog.,Hora real,Paciente,Tratamiento,Medicamento,Dosis presc.,Dosis admin.,Estado,Responsable,Motivo,Observaciones")
        doc.administrations.forEach { a ->
            val pDose = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
            val aDose = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
            appendLine(listOf(a.scheduledDate, a.scheduledTime, a.actualTime, a.patientName, a.treatmentName, a.medicationName, pDose, aDose, a.estado, a.responsibleName, a.motivoORazon, a.observaciones).joinToString(",") { csvCell(it) })
        }
    }

    // ==================== XLSX (5 HOJAS INDEPENDIENTES OOXML PURO) ====================

    fun buildTreatmentXlsxBytes(doc: TreatmentExportDocument): ByteArray {
        val baos = ByteArrayOutputStream()
        writeTreatmentXlsx(doc, baos)
        return baos.toByteArray()
    }

    fun writeTreatmentXlsx(
        doc: TreatmentExportDocument,
        out: OutputStream,
        onProgress: (Float) -> Unit = {}
    ) {
        val zip = ZipOutputStream(BufferedOutputStream(out))
        val sheets = TREATMENT_XLSX_SHEETS

        fun writeEntry(name: String, writerAction: (BufferedWriter) -> Unit) {
            zip.putNextEntry(ZipEntry(name))
            val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
            writerAction(w)
            w.flush()
            zip.closeEntry()
        }

        fun strCell(w: BufferedWriter, col: Int, row: Int, value: String, styleId: Int = 0) {
            val ref = "${excelColName(col)}$row"
            val stAttr = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref" t="inlineStr"$stAttr><is><t>${xmlEscape(value)}</t></is></c>""")
        }

        fun numCell(w: BufferedWriter, col: Int, row: Int, value: Number, styleId: Int = 0) {
            val ref = "${excelColName(col)}$row"
            val stAttr = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref"$stAttr><v>$value</v></c>""")
        }

        writeXlsxBoilerplate(zip, sheets)

        // Sheet 1: Resumen del tratamiento
        onProgress(0.15f)
        writeEntry("xl/worksheets/sheet1.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="1" width="22" customWidth="1"/><col min="2" max="4" width="26" customWidth="1"/><col min="5" max="16" width="20" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            var r = 1
            w.append("""<row r="$r">"""); strCell(w, 0, r, "MEDFAMILY · INNOVATECH", 1); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, doc.title, 3); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Alcance", 3); strCell(w, 1, r, doc.scopeLabel); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Generado por", 3); strCell(w, 1, r, doc.generatedByName); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Fecha de generación", 3); strCell(w, 1, r, doc.generatedAtDisplay); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Modo de exportación", 3); strCell(w, 1, r, if (doc.options.summaryOnly) "Solo resumen" else "Información completa"); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Total tratamientos", 3); numCell(w, 1, r, doc.treatments.size); w.append("</row>"); r++
            w.append("""<row r="$r">"""); strCell(w, 0, r, "Total medicamentos", 3); numCell(w, 1, r, doc.treatments.sumOf { it.medications.size }); w.append("</row>"); r++
            if (doc.financialNote.isNotBlank()) {
                w.append("""<row r="$r">"""); strCell(w, 0, r, "Información financiera", 3); strCell(w, 1, r, doc.financialNote); w.append("</row>"); r++
            }
            r++
            val headers = listOf(
                "Tratamiento ID", "Nombre", "Paciente", "Fecha nacimiento", "Estado",
                "Tipo", "Familia", "Creador", "Fecha creación", "Fecha inicio",
                "Fecha finalización", "Duración calendario", "Duración efectiva",
                "Suspensión acumulada", "Profesional responsable", "Observaciones"
            )
            w.append("""<row r="$r">""")
            headers.forEachIndexed { idx, h -> strCell(w, idx, r, h, 2) }
            w.append("</row>"); r++
            doc.treatments.forEach { tr ->
                val endTxt = tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "Sin fecha de finalización" } }
                val vals = listOf(
                    tr.treatmentId, tr.nombre, tr.patientName, tr.patientBirthDate, tr.estado,
                    tr.tipoTratamiento, tr.familyName, tr.creatorName, tr.createdAtDisplay,
                    tr.fechaInicio, endTxt, tr.duracionCalendario, tr.duracionEfectiva,
                    tr.tiempoSuspensionAcumulado, tr.responsibleProfessional, tr.notas
                )
                w.append("""<row r="$r">""")
                vals.forEachIndexed { idx, v -> strCell(w, idx, r, v, if (idx == 4) 3 else 0) }
                w.append("</row>"); r++
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 2: Medicamentos
        onProgress(0.35f)
        writeEntry("xl/worksheets/sheet2.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="3" width="24" customWidth="1"/><col min="4" max="14" width="20" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            val headers = listOf(
                "Tratamiento", "Paciente", "Medicamento", "Estado medicamento",
                "Concentración", "Presentación", "Dosis prescrita", "Unidad",
                "Vía administración", "Frecuencia", "Inicio", "Finalización",
                "Indicaciones", "Observaciones"
            )
            w.append("""<row r="1">""")
            headers.forEachIndexed { idx, h -> strCell(w, idx, 1, h, 2) }
            w.append("</row>")
            var r = 2
            doc.treatments.forEach { tr ->
                tr.medications.forEach { m ->
                    val vals = listOf(
                        tr.nombre, tr.patientName, m.nombre, m.estadoMedicamento,
                        m.concentracion, m.presentacion,
                        ExportPermissionGuard.formatQuantity(m.dosisPrescrita), m.unidadMedida,
                        m.viaAdministracion, m.frecuencia,
                        m.fechaInicio, m.fechaFin.ifBlank { "En curso" },
                        m.indicaciones, m.observaciones
                    )
                    w.append("""<row r="$r">""")
                    vals.forEachIndexed { idx, v -> strCell(w, idx, r, v, if (idx == 3) 3 else 0) }
                    w.append("</row>"); r++
                }
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 3: Horarios y dosificaciones
        onProgress(0.55f)
        writeEntry("xl/worksheets/sheet3.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="3" width="24" customWidth="1"/><col min="4" max="10" width="20" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            val headers = listOf(
                "Tratamiento", "Medicamento", "Modalidad", "Etapa / Tipo",
                "Vigencia / Fecha", "Hora", "Ventana fin", "Dosis", "Unidad", "Días / Notas"
            )
            w.append("""<row r="1">""")
            headers.forEachIndexed { idx, h -> strCell(w, idx, 1, h, 2) }
            w.append("</row>")
            var r = 2
            doc.treatments.forEach { tr ->
                tr.medications.forEach { m ->
                    m.schedules.forEach { s ->
                        val vals = listOf(
                            tr.nombre, m.nombre, m.modalityLabel, "Horario programado",
                            m.effectiveFromDate, s.hora, s.ventanaFin,
                            ExportPermissionGuard.formatQuantity(s.dosis), m.unidadMedida,
                            s.diasSemana.joinToString(", ")
                        )
                        w.append("""<row r="$r">""")
                        vals.forEachIndexed { idx, v -> strCell(w, idx, r, v) }
                        w.append("</row>"); r++
                    }
                    m.phases.forEach { ph ->
                        val vals = listOf(
                            tr.nombre, m.nombre, m.modalityLabel, "Fase: ${ph.name}",
                            "${ph.startDate} → ${ph.endDate ?: "Sin fin"}",
                            ph.schedules.joinToString(", "), "",
                            ExportPermissionGuard.formatQuantity(ph.quantity), ph.unitLabel,
                            ph.daysOfWeekLabels.joinToString(", ")
                        )
                        w.append("""<row r="$r">""")
                        vals.forEachIndexed { idx, v -> strCell(w, idx, r, v) }
                        w.append("</row>"); r++
                    }
                    m.customEntries.forEach { ce ->
                        val vals = listOf(
                            tr.nombre, m.nombre, m.modalityLabel, "Calendario personalizado",
                            ce.date, ce.time, "",
                            ExportPermissionGuard.formatQuantity(ce.quantity), ce.unitLabel, ce.notes
                        )
                        w.append("""<row r="$r">""")
                        vals.forEachIndexed { idx, v -> strCell(w, idx, r, v) }
                        w.append("</row>"); r++
                    }
                    m.prnDetails?.let { prn ->
                        val vals = listOf(
                            tr.nombre, m.nombre, m.modalityLabel, "Según necesidad (PRN)",
                            "", "Bajo demanda", "",
                            ExportPermissionGuard.formatQuantity(prn.maxDailyQuantity), m.unidadMedida,
                            "Int. mín.: ${prn.minIntervalMinutes ?: "N/D"} min · ${prn.indication}"
                        )
                        w.append("""<row r="$r">""")
                        vals.forEachIndexed { idx, v -> strCell(w, idx, r, v) }
                        w.append("</row>"); r++
                    }
                }
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 4: Historial de administraciones
        onProgress(0.75f)
        writeEntry("xl/worksheets/sheet4.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="3" width="14" customWidth="1"/><col min="4" max="6" width="24" customWidth="1"/><col min="7" max="13" width="20" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            val headers = listOf(
                "Fecha", "Hora programada", "Hora real", "Paciente", "Tratamiento",
                "Medicamento", "Dosis programada", "Dosis administrada", "Estado",
                "Responsable", "Reversión", "Motivo / Razón", "Observaciones"
            )
            w.append("""<row r="1">""")
            headers.forEachIndexed { idx, h -> strCell(w, idx, 1, h, 2) }
            w.append("</row>")
            if (doc.options.summaryOnly || !doc.options.includeAdministrationHistory) {
                w.append("""<row r="2">"""); strCell(w, 0, 2, "Historial omitido según la configuración elegida antes de exportar."); w.append("</row>")
            } else if (doc.administrations.isEmpty()) {
                w.append("""<row r="2">"""); strCell(w, 0, 2, "Sin registros de administración disponibles."); w.append("</row>")
            } else {
                doc.administrations.forEachIndexed { idx, a ->
                    val r = idx + 2
                    val pDose = a.prescribedQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
                    val aDose = a.administeredQuantity?.let { "${ExportPermissionGuard.formatQuantity(it)} ${a.unitLabel}".trim() }.orEmpty()
                    val vals = listOf(
                        a.scheduledDate, a.scheduledTime, a.actualTime, a.patientName, a.treatmentName,
                        a.medicationName, pDose, aDose, a.estado, a.responsibleName,
                        if (!a.correctsLogId.isNullOrBlank()) "Sí" else "No",
                        a.motivoORazon, a.observaciones
                    )
                    w.append("""<row r="$r">""")
                    vals.forEachIndexed { colIdx, v -> strCell(w, colIdx, r, v) }
                    w.append("</row>")
                }
            }
            w.append("</sheetData></worksheet>")
        }

        // Sheet 5: Reversiones y modificaciones
        onProgress(0.92f)
        writeEntry("xl/worksheets/sheet5.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            w.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            w.append("""<cols><col min="1" max="2" width="14" customWidth="1"/><col min="3" max="5" width="24" customWidth="1"/><col min="6" max="9" width="24" customWidth="1"/></cols>""")
            w.append("<sheetData>")
            val headers = listOf(
                "Fecha", "Hora", "Categoría", "Tratamiento", "Medicamento / Entidad",
                "Estado anterior", "Estado nuevo", "Responsable", "Motivo / Detalle"
            )
            w.append("""<row r="1">""")
            headers.forEachIndexed { idx, h -> strCell(w, idx, 1, h, 2) }
            w.append("</row>")
            if (doc.options.summaryOnly || doc.reversionsAndEvolution.isEmpty()) {
                w.append("""<row r="2">"""); strCell(w, 0, 2, "Sin reversiones ni modificaciones incluidas."); w.append("</row>")
            } else {
                doc.reversionsAndEvolution.forEachIndexed { idx, ev ->
                    val r = idx + 2
                    val vals = listOf(
                        ev.date, ev.time, ev.category, ev.treatmentName, ev.entityName,
                        ev.previousState, ev.newState, ev.responsibleName, ev.reason
                    )
                    w.append("""<row r="$r">""")
                    vals.forEachIndexed { colIdx, v -> strCell(w, colIdx, r, v) }
                    w.append("</row>")
                }
            }
            w.append("</sheetData></worksheet>")
        }

        zip.finish()
        zip.flush()
        onProgress(1f)
    }

    fun writeHistoryXlsx(
        doc: MedicalHistoryExportDocument,
        out: OutputStream,
        onProgress: (Float) -> Unit = {}
    ) {
        val zip = ZipOutputStream(BufferedOutputStream(out))
        val sheets = listOf("Pacientes y resumen", "Tratamientos", "Administraciones", "Reversiones y cambios")
        fun writeEntry(name: String, writerAction: (BufferedWriter) -> Unit) {
            zip.putNextEntry(ZipEntry(name))
            val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
            writerAction(w)
            w.flush()
            zip.closeEntry()
        }
        fun strCell(w: BufferedWriter, col: Int, row: Int, value: String, styleId: Int = 0) {
            val ref = "${excelColName(col)}$row"
            val stAttr = if (styleId > 0) """ s="$styleId"""" else ""
            w.append("""<c r="$ref" t="inlineStr"$stAttr><is><t>${xmlEscape(value)}</t></is></c>""")
        }
        writeXlsxBoilerplate(zip, sheets)

        writeEntry("xl/worksheets/sheet1.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            val headers = listOf("Nombre", "Parentesco", "Fecha nacimiento", "Sexo", "Grupo sanguíneo", "Alergias", "Condiciones")
            w.append("""<row r="1">"""); headers.forEachIndexed { i, h -> strCell(w, i, 1, h, 2) }; w.append("</row>")
            doc.patients.forEachIndexed { idx, p ->
                val r = idx + 2
                w.append("""<row r="$r">""")
                listOf(p.nombre, p.parentesco, p.fechaNacimiento, p.sexo, p.grupoSanguineo, p.alergias, p.condicionesMedicas).forEachIndexed { c, v -> strCell(w, c, r, v) }
                w.append("</row>")
            }
            w.append("</sheetData></worksheet>")
        }
        onProgress(0.3f)
        writeEntry("xl/worksheets/sheet2.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            val headers = listOf("Paciente", "Tratamiento", "Inicio", "Finalización", "Estado", "Medicamentos")
            w.append("""<row r="1">"""); headers.forEachIndexed { i, h -> strCell(w, i, 1, h, 2) }; w.append("</row>")
            doc.treatments.forEachIndexed { idx, tr ->
                val r = idx + 2
                w.append("""<row r="$r">""")
                listOf(tr.patientName, tr.nombre, tr.fechaInicio, tr.fechaFin.ifBlank { tr.completedDate.ifBlank { "En curso" } }, tr.estado, tr.medications.joinToString(", ") { it.nombre }).forEachIndexed { c, v -> strCell(w, c, r, v) }
                w.append("</row>")
            }
            w.append("</sheetData></worksheet>")
        }
        onProgress(0.6f)
        writeEntry("xl/worksheets/sheet3.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            val headers = listOf("Fecha", "Hora prog.", "Hora real", "Paciente", "Tratamiento", "Medicamento", "Estado", "Responsable", "Observaciones")
            w.append("""<row r="1">"""); headers.forEachIndexed { i, h -> strCell(w, i, 1, h, 2) }; w.append("</row>")
            doc.administrations.forEachIndexed { idx, a ->
                val r = idx + 2
                w.append("""<row r="$r">""")
                listOf(a.scheduledDate, a.scheduledTime, a.actualTime, a.patientName, a.treatmentName, a.medicationName, a.estado, a.responsibleName, a.observaciones).forEachIndexed { c, v -> strCell(w, c, r, v) }
                w.append("</row>")
            }
            w.append("</sheetData></worksheet>")
        }
        onProgress(0.85f)
        writeEntry("xl/worksheets/sheet4.xml") { w ->
            w.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            val headers = listOf("Fecha", "Hora", "Categoría", "Entidad", "Anterior", "Nuevo", "Motivo", "Responsable")
            w.append("""<row r="1">"""); headers.forEachIndexed { i, h -> strCell(w, i, 1, h, 2) }; w.append("</row>")
            doc.corrections.forEachIndexed { idx, c ->
                val r = idx + 2
                w.append("""<row r="$r">""")
                listOf(c.date, c.time, c.category, c.entityName, c.previousState, c.newState, c.reason, c.responsibleName).forEachIndexed { col, v -> strCell(w, col, r, v) }
                w.append("</row>")
            }
            w.append("</sheetData></worksheet>")
        }
        zip.finish()
        zip.flush()
        onProgress(1f)
    }

    private fun writeXlsxBoilerplate(zip: ZipOutputStream, sheetNames: List<String>) {
        fun writeEntry(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            val w = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
            w.write(content)
            w.flush()
            zip.closeEntry()
        }

        val sheetOverrides = sheetNames.indices.joinToString("\n") { i ->
            """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }
        writeEntry(
            "[Content_Types].xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
$sheetOverrides
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
        )

        writeEntry(
            "_rels/.rels",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
        )

        val rels = sheetNames.indices.joinToString("\n") { i ->
            """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
        }
        writeEntry(
            "xl/_rels/workbook.xml.rels",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$rels
  <Relationship Id="rId${sheetNames.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
        )

        writeEntry(
            "xl/styles.xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF0054A6"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0054A6"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="4">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
        )

        val sheetTags = sheetNames.mapIndexed { i, rawName ->
            val safeName = xmlEscape(rawName.take(31))
            """    <sheet name="$safeName" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
        }.joinToString("\n")
        writeEntry(
            "xl/workbook.xml",
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetTags
  </sheets>
</workbook>"""
        )
    }
}
