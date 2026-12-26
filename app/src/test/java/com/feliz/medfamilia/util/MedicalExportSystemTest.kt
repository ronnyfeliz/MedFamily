package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.AdministrationPlan
import com.feliz.medfamilia.data.model.CompletedTreatmentRecord
import com.feliz.medfamilia.data.model.CustomCalendarEntry
import com.feliz.medfamilia.data.model.DosePhase
import com.feliz.medfamilia.data.model.DoseUnit
import com.feliz.medfamilia.data.model.DosingModality
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Patient
import com.feliz.medfamilia.data.model.PrnConfig
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicalExportSystemTest {

    /**
     * Parser RFC-8259 puro en Kotlin para verificar validez estructural JSON en JVM sin depender de org.json Android stub.
     */
    private class PureJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF at $pos")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> if (c == '-' || c.isDigit()) parseNumber() else error("Unexpected char '$c' at $pos")
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // {
            skipWs()
            val map = linkedMapOf<String, Any?>()
            if (src[pos] == '}') { pos++; return map }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                require(src[pos] == ':') { "Expected ':' at $pos" }
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // [
            skipWs()
            val list = mutableListOf<Any?>()
            if (src[pos] == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            require(src[pos] == '"') { "Expected '\"' at $pos" }
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, pos + 4)
                            pos += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> error("Invalid escape \\$esc at $pos")
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) { pos += 4; true }
            else if (src.startsWith("false", pos)) { pos += 5; false }
            else error("Invalid boolean at $pos")
        }

        private fun parseNull(): Any? {
            require(src.startsWith("null", pos)) { "Invalid null at $pos" }
            pos += 4
            return null
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] in "-+.eE")) pos++
            val raw = src.substring(start, pos)
            return if ('.' in raw || 'e' in raw || 'E' in raw) raw.toDouble() else raw.toLong()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonObject(json: String): Map<String, Any?> = PureJsonParser(json).parseValue() as Map<String, Any?>

    private fun permCtx(
        familyId: String,
        isPrimary: Boolean = false,
        suspended: Boolean = false,
        treatView: Boolean = true,
        patientsView: Boolean = true,
        exportAllowed: Boolean = true,
        medViewHistory: Boolean = true,
        treatViewHistory: Boolean = true
    ): EffectiveFamilyPermissionContext {
        return EffectiveFamilyPermissionContext(
            familyId = familyId,
            uid = "u_me",
            profile = if (isPrimary) FamilyPermissionProfile.PRIMARY_ADMIN else FamilyPermissionProfile.CUSTOM,
            effectiveRole = if (isPrimary) "admin" else "cuidador",
            isPrimaryAdmin = isPrimary,
            isSuspended = suspended,
            permissions = FamilyPermissions(
                treatView = treatView,
                patientsView = patientsView,
                reportsExportAndSchedule = exportAllowed,
                medViewHistory = medViewHistory,
                treatViewHistory = treatViewHistory
            )
        )
    }

    @Test
    fun `permission guard enforces personal ownership, suspension, and multi-family export rights`() {
        val myPersonal = Treatment(treatmentId = "tr_p1", userId = "u_me", familyId = "")
        val otherPersonal = Treatment(treatmentId = "tr_p2", userId = "u_other", familyId = "")
        val famAAllowed = Treatment(treatmentId = "tr_fA", userId = "u_adminA", familyId = "fam_A")
        val famBNoExport = Treatment(treatmentId = "tr_fB", userId = "u_adminB", familyId = "fam_B")
        val famCSuspended = Treatment(treatmentId = "tr_fC", userId = "u_adminC", familyId = "fam_C")

        val perms = mapOf(
            "fam_A" to permCtx("fam_A", exportAllowed = true),
            "fam_B" to permCtx("fam_B", exportAllowed = false),
            "fam_C" to permCtx("fam_C", suspended = true, exportAllowed = true)
        )

        val filtered = ExportPermissionGuard.filterAuthorizedTreatments(
            listOf(myPersonal, otherPersonal, famAAllowed, famBNoExport, famCSuspended),
            perms,
            "u_me"
        )
        assertEquals(listOf("tr_p1", "tr_fA"), filtered.map { it.treatmentId })

        val patPersonal = Patient(patientId = "pat_1", userId = "u_me", familyId = "")
        val patOther = Patient(patientId = "pat_other", userId = "u_stranger", familyId = "")
        val patFamA = Patient(patientId = "pat_fA", userId = "u_adminA", familyId = "fam_A")
        val patFamBNoExport = Patient(patientId = "pat_fB", userId = "u_adminB", familyId = "fam_B")

        val filteredPatients = ExportPermissionGuard.filterAuthorizedPatients(
            listOf(patPersonal, patOther, patFamA, patFamBNoExport),
            perms,
            "u_me"
        )
        assertEquals(listOf("pat_1", "pat_fA"), filteredPatients.map { it.patientId })
    }

    @Test
    fun `buildExportedMedication preserves all 6 dosing modalities with phases, custom entries, and PRN`() {
        val med = TreatmentMedication(
            medicationId = "med_1",
            treatmentId = "tr_1",
            nombre = "Prednisona",
            tipo = "tableta",
            dosis = 5.0,
            cantidadPorToma = 2.0,
            frecuencia = "Descendente por semanas",
            stockActual = 40.0,
            stockMinimo = 10.0
        )

        // 1. Progresiva + fases
        val progPlan = AdministrationPlan(
            planId = "plan_v2",
            treatmentId = "tr_1",
            medicationId = "med_1",
            version = 2,
            effectiveFromDate = "2026-12-01",
            modality = DosingModality.PROGRESSIVE,
            unit = DoseUnit.TABLETS,
            defaultQuantity = 3.0,
            phases = listOf(
                DosePhase("ph1", "Semana 1", "2026-12-01", "2026-12-07", 3.0, DoseUnit.TABLETS, schedules = listOf("08:00"), daysOfWeek = listOf(1, 3, 5)),
                DosePhase("ph2", "Semana 2", "2026-12-08", "2026-12-14", 2.0, DoseUnit.TABLETS, schedules = listOf("08:00"))
            ),
            changeReason = "Reducción escalonada"
        )
        val expProg = MedicalExportDataLoader.buildExportedMedication(med, emptyList(), listOf(progPlan))
        assertEquals("PROGRESSIVE", expProg.modalityCode)
        assertEquals("Dosis progresiva", expProg.modalityLabel)
        assertEquals(2, expProg.planVersion)
        assertEquals(2, expProg.phases.size)
        assertEquals(listOf("Lunes", "Miércoles", "Viernes"), expProg.phases.first().daysOfWeekLabels)

        // 2. Intermitente
        val interPlan = AdministrationPlan(
            planId = "plan_int",
            modality = DosingModality.INTERMITTENT,
            unit = DoseUnit.CAPSULES,
            defaultQuantity = 1.0,
            schedules = listOf("09:00"),
            daysOfWeek = listOf(2, 4, 6)
        )
        val expInt = MedicalExportDataLoader.buildExportedMedication(med, emptyList(), listOf(interPlan))
        assertEquals("INTERMITTENT", expInt.modalityCode)
        assertEquals(listOf("Martes", "Jueves", "Sábado"), expInt.daysOfWeekLabels)

        // 3. Calendario personalizado
        val customPlan = AdministrationPlan(
            planId = "plan_cal",
            modality = DosingModality.CUSTOM_CALENDAR,
            unit = DoseUnit.ML,
            customEntries = listOf(
                CustomCalendarEntry("ce1", "2026-12-16", "14:00", 7.5, DoseUnit.ML, notes = "Con almuerzo"),
                CustomCalendarEntry("ce2", "2026-12-16", "21:30", 5.0, DoseUnit.ML, notes = "Antes de dormir")
            )
        )
        val expCal = MedicalExportDataLoader.buildExportedMedication(med, emptyList(), listOf(customPlan))
        assertEquals("CUSTOM_CALENDAR", expCal.modalityCode)
        assertEquals(2, expCal.customEntries.size)
        assertEquals(7.5, expCal.customEntries[0].quantity, 0.001)

        // 4. PRN
        val prnPlan = AdministrationPlan(
            planId = "plan_prn",
            modality = DosingModality.PRN,
            unit = DoseUnit.DROPS,
            prnConfig = PrnConfig(minIntervalMinutes = 360, maxDailyQuantity = 40.0, indication = "Dolor agudo o fiebre > 38°C")
        )
        val expPrn = MedicalExportDataLoader.buildExportedMedication(med, emptyList(), listOf(prnPlan))
        assertEquals("PRN", expPrn.modalityCode)
        assertEquals(360, expPrn.prnDetails?.minIntervalMinutes)
        assertEquals(40.0, expPrn.prnDetails?.maxDailyQuantity ?: 0.0, 0.001)

        // 5. Fija por horario clásico (sin AdministrationPlan)
        val fixedSchedule = MedicationSchedule("sch1", "med_1", horaProgramada = "07:30", ventanaFin = "08:30", dosis = 1.0, diasSemana = listOf("diario"))
        val expFixed = MedicalExportDataLoader.buildExportedMedication(med, listOf(fixedSchedule), emptyList())
        assertEquals("FIXED", expFixed.modalityCode)
        assertEquals(1, expFixed.schedules.size)

        // 6. Por fases
        val phasedPlan = AdministrationPlan(
            planId = "plan_phased",
            modality = DosingModality.PHASED,
            unit = DoseUnit.SACHETS,
            phases = listOf(DosePhase("pA", "Fase Ataque", "2026-12-01", "2026-12-10", 2.0, DoseUnit.SACHETS))
        )
        val expPhased = MedicalExportDataLoader.buildExportedMedication(med, emptyList(), listOf(phasedPlan))
        assertEquals("PHASED", expPhased.modalityCode)
        assertEquals("Tratamiento por fases", expPhased.modalityLabel)
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `treatment JSON and TXT export preserve all data, accents, special characters, and modalities losslessly`() {
        val tr = ExportedTreatmentRecord(
            treatmentId = "tr_esp_01",
            familyId = "fam_orquidea",
            userId = "u_1",
            ownerId = "u_1",
            patientId = "pat_lucia",
            patientName = "Lucía Álvarez Peña (Niña)",
            nombre = "Rehabilitación & Control Neurológico — Año 2026",
            tipoTratamiento = "Dosis progresiva",
            description = "Esquema combinado con reducción paulatina.",
            estado = "Activo",
            fechaInicio = "2026-11-01",
            fechaFin = "2027-01-15",
            completedDate = "",
            completedTime = "",
            completionDurationText = "",
            completionPercentage = 42,
            responsibleProfessional = "Dra. Sofía Núñez",
            assignedMemberNames = listOf("María Pérez", "Carlos Álvarez"),
            notas = "Administrar tras alimento; vigilar tensión arterial ≥ 120/80.",
            suspendReason = "",
            archived = false,
            medications = listOf(
                ExportedTreatmentMedication(
                    medicationId = "med_b12",
                    nombre = "Vitamina B12 (Cianocobalamina)",
                    tipo = "pastilla",
                    presentacion = "Pastilla",
                    unidadMedida = "Pastillas",
                    dosisPrescrita = 2.0,
                    cantidadPorToma = 2.0,
                    frecuencia = "Según etapa",
                    stockActual = 24.0,
                    stockMinimo = 6.0,
                    archived = false,
                    modalityCode = "PROGRESSIVE",
                    modalityLabel = "Dosis progresiva",
                    planVersion = 3,
                    effectiveFromDate = "2026-11-01",
                    effectiveUntilDate = "2027-01-15",
                    daysOfWeekLabels = listOf("Lunes", "Miércoles", "Viernes"),
                    schedules = listOf(ExportedScheduleSlot("sch_1", "12:00", "14:00", 2.0, listOf("lunes", "miercoles", "viernes"))),
                    phases = listOf(
                        ExportedDosePhase("ph_1", "Etapa Inicial", "2026-11-01", "2026-11-30", 2.0, "Pastillas", listOf("12:00"), listOf("Lunes", "Miércoles", "Viernes")),
                        ExportedDosePhase("ph_2", "Etapa Mantenimiento", "2026-12-01", "2027-01-15", 1.0, "Pastillas", listOf("12:00"), listOf("Lunes", "Miércoles", "Viernes"))
                    ),
                    customEntries = listOf(
                        ExportedCustomCalendarEntry("ce_99", "2026-12-24", "09:15", 1.5, "Pastillas", "Refuerzo pre-viaje")
                    ),
                    prnDetails = ExportedPrnDetails("Episodio de fatiga severa", 480, 3.0),
                    planVersions = listOf(
                        ExportedPlanVersion("p_v3", 3, "PROGRESSIVE", "Dosis progresiva", "2026-12-01", "2027-01-15", "Pastillas", 1.0, "Ajuste médico", "u_1", 1733000000000L, false)
                    )
                )
            )
        )

        val doc = TreatmentExportDocument(
            documentId = "doc_tr_test",
            title = "Tratamientos de Lucía Álvarez Peña",
            subtitle = "Plan terapéutico completo",
            scope = TreatmentExportScope.BY_PATIENT,
            scopeLabel = TreatmentExportScope.BY_PATIENT.label,
            patientFilterSummary = "Paciente: Lucía Álvarez Peña",
            generatedAtDisplay = "15/12/2026 16:40:00",
            generatedAtIso = "2026-12-15T20:40:00Z",
            generatedByName = "Juan Pérez",
            generatedByUid = "u_1",
            appVersion = "1.0.1",
            treatments = listOf(tr)
        )

        val jsonStr = MedicalExportFormatter.buildTreatmentJson(doc)
        val parsed = parseJsonObject(jsonStr)
        assertEquals("MEDFAMILY_TREATMENTS_EXPORT", parsed["documentType"])
        assertEquals("INNOVATECH", parsed["developer"])
        assertEquals(1L, parsed["treatmentCount"])
        val treatments = parsed["treatments"] as List<Map<String, Any?>>
        val pTr = treatments[0]
        assertEquals("tr_esp_01", pTr["treatmentId"])
        assertEquals("Lucía Álvarez Peña (Niña)", pTr["patientName"])
        val meds = pTr["medications"] as List<Map<String, Any?>>
        val pMed = meds[0]
        assertEquals("med_b12", pMed["medicationId"])
        assertEquals(2, (pMed["phases"] as List<*>).size)
        assertEquals(1, (pMed["customCalendarEntries"] as List<*>).size)
        val prnObj = pMed["prnConfig"] as Map<String, Any?>
        assertEquals("Episodio de fatiga severa", prnObj["indication"])

        val txtStr = MedicalExportFormatter.buildTreatmentTxt(doc)
        assertTrue(txtStr.contains("Lucía Álvarez Peña (Niña)"))
        assertTrue(txtStr.contains("Vitamina B12 (Cianocobalamina)"))
        assertTrue(txtStr.contains("Etapa Inicial"))
        assertTrue(txtStr.contains("2026-12-24 a las 09:15"))
        assertTrue(txtStr.contains("Episodio de fatiga severa"))
        assertTrue(txtStr.contains("MedFamily v1.0.1"))
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun `medical history JSON and TXT export preserve extensive logs, deviations, omissions, and corrections intact`() {
        val pat1 = ExportedPatientRecord(
            patientId = "pat_1",
            familyId = "fam_1",
            userId = "u_1",
            nombre = "José Ramón Méndez",
            fechaNacimiento = "1952-03-19",
            sexo = "Masculino",
            parentesco = "Padre",
            grupoSanguineo = "O+",
            telefono = "809-555-0192",
            email = "jose@ejemplo.org",
            alergias = "Penicilina, Ácido acetilsalicílico",
            condicionesMedicas = "Hipertensión arterial crónica, Parkinson leve",
            observaciones = "Sensible a cambios bruscos de horario.",
            completedTreatments = listOf(CompletedTreatmentRecord(treatmentId = "tr_done", treatmentName = "Ciclo Vitaminas 2025", startDate = "2025-01-01", completedDate = "2025-03-01", completionPercentage = 100))
        )
        val pat2 = pat1.copy(patientId = "pat_2", nombre = "Elena Gómez", alergias = "Sulfamidas", condicionesMedicas = "Asma leve")

        val admins = (1..65).map { i ->
            val day = ((i - 1) % 28) + 1
            val date = String.format("2026-11-%02d", day)
            val isDiff = i == 10
            val isNotTaken = i == 20
            val isCorrection = i == 21
            ExportedAdministrationRecord(
                logId = "log_$i",
                sourceSystem = "administration_log",
                treatmentId = "tr_1",
                treatmentName = "Control Parkinson",
                patientId = if (i % 2 == 0) "pat_1" else "pat_2",
                patientName = if (i % 2 == 0) pat1.nombre else pat2.nombre,
                medicationId = "med_lev",
                medicationName = "Levodopa / Carbidopa",
                scheduledDate = date,
                scheduledTime = "08:00",
                actualTime = if (isDiff) "08:42" else "08:02",
                administeredAtMillis = 1732000000000L + i * 3600000L,
                estado = when {
                    isDiff -> "Tomado con dosis diferente"
                    isNotTaken -> "No tomado"
                    else -> "Tomado según lo indicado"
                },
                prescribedQuantity = 1.0,
                administeredQuantity = if (isDiff) 0.5 else if (isNotTaken) 0.0 else 1.0,
                unitLabel = "Pastillas",
                isDifferentDose = isDiff,
                isNotTaken = isNotTaken,
                fueraDeHorario = isDiff,
                motivoORazon = when {
                    isDiff -> "Náuseas leves, indicó media pastilla"
                    isNotTaken -> "Paciente en ayunas por análisis clínico"
                    else -> ""
                },
                observaciones = if (isCorrection) "Corrección de dosis confirmada por médico" else "",
                responsibleName = "Cuidadora Ana",
                responsibleUid = "u_ana",
                planId = "plan_1",
                planVersion = 1,
                correctsLogId = if (isCorrection) "log_20" else null,
                supersededByLogId = if (isNotTaken) "log_21" else null
            )
        }

        val doc = MedicalHistoryExportDocument(
            documentId = "hist_doc_1",
            title = "Historial médico multifamiliar (2 pacientes)",
            subtitle = "Trazabilidad íntegra",
            scope = MedicalHistoryExportScope.MULTIPLE_PATIENTS,
            scopeLabel = MedicalHistoryExportScope.MULTIPLE_PATIENTS.label,
            periodLabel = "Historial completo",
            startDateIso = "2026-11-01",
            endDateIso = "2026-11-28",
            generatedAtDisplay = "15/12/2026 16:45:00",
            generatedAtIso = "2026-12-15T20:45:00Z",
            generatedByName = "Juan Pérez",
            generatedByUid = "u_1",
            appVersion = "1.0.1",
            patients = listOf(pat1, pat2),
            treatments = emptyList(),
            administrations = admins,
            corrections = listOf(
                ExportedCorrectionRecord(
                    recordId = "corr_21",
                    date = "2026-11-20",
                    time = "09:10",
                    category = "Corrección de administración",
                    entityName = "Levodopa / Carbidopa",
                    previousState = "NOT_TAKEN (log_20)",
                    newState = "TAKEN_AS_PRESCRIBED (1 Pastillas)",
                    reason = "Confirmación de toma posterior al examen",
                    responsibleName = "Cuidadora Ana",
                    source = "administration_logs"
                )
            ),
            therapies = emptyList()
        )

        val jsonStr = MedicalExportFormatter.buildHistoryJson(doc)
        val parsed = parseJsonObject(jsonStr)
        assertEquals("MEDFAMILY_MEDICAL_HISTORY_EXPORT", parsed["documentType"])
        val patients = parsed["patients"] as List<Map<String, Any?>>
        assertEquals(2, patients.size)
        assertEquals("Penicilina, Ácido acetilsalicílico", patients[0]["alergias"])
        val admArray = parsed["administrations"] as List<Map<String, Any?>>
        assertEquals(65, admArray.size)
        val log20 = admArray[19]
        val log21 = admArray[20]
        assertEquals("log_20", log20["logId"])
        assertEquals("log_21", log20["supersededByLogId"])
        assertEquals("log_20", log21["correctsLogId"])
        assertFalse((log20["reason"] as String).isBlank())

        val txtStr = MedicalExportFormatter.buildHistoryTxt(doc)
        assertTrue(txtStr.contains("José Ramón Méndez"))
        assertTrue(txtStr.contains("Penicilina, Ácido acetilsalicílico"))
        assertTrue(txtStr.contains("Tomado con dosis diferente"))
        assertTrue(txtStr.contains("DOSIS DIFERENTE"))
        assertTrue(txtStr.contains("CORRIGE A log_20"))
        assertTrue(txtStr.contains("REEMPLAZADO POR log_21"))
        assertTrue(txtStr.contains("Confirmación de toma posterior al examen"))
    }
}
