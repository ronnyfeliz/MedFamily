package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.MedicationSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Frecuencias estructuradas de administración.
 * No sugiere ni inventa dosis; solo organiza las pautas indicadas por el profesional.
 */
enum class AdministrationFrequencyType(
    val label: String,
    val shortHint: String,
    val requiresPeriodicSchedules: Boolean = true,
    val defaultIntervalHours: Int = 0,
    val defaultIntervalDays: Int = 0,
    val defaultTimesPerDay: Int = 0
) {
    ONCE_DAILY("Una vez al día", "1 toma programada al día", true, 24, 0, 1),
    TWICE_DAILY("Dos veces al día", "2 tomas programadas al día", true, 12, 0, 2),
    THREE_TIMES_DAILY("Tres veces al día", "3 tomas programadas al día", true, 8, 0, 3),
    FOUR_TIMES_DAILY("Cuatro veces al día", "4 tomas programadas al día", true, 6, 0, 4),
    EVERY_4_HOURS("Cada 4 horas", "Intervalo de 4 horas", true, 4, 0, 6),
    EVERY_6_HOURS("Cada 6 horas", "Intervalo de 6 horas", true, 6, 0, 4),
    EVERY_8_HOURS("Cada 8 horas", "Intervalo de 8 horas", true, 8, 0, 3),
    EVERY_12_HOURS("Cada 12 horas", "Intervalo de 12 horas", true, 12, 0, 2),
    EVERY_24_HOURS("Cada 24 horas", "Intervalo de 24 horas", true, 24, 0, 1),
    ALTERNATE_DAYS("Días alternos", "Un día sí y un día no", true, 0, 2, 1),
    AS_NEEDED("Según necesidad", "Solo cuando se requiera (PRN)", false, 0, 0, 0),
    CUSTOM("Personalizada", "Define intervalo, días y horarios", true, 0, 0, 0),
    ONE_TIME("Puntual / sin frecuencia periódica", "Uso único o sin repetición automática", false, 0, 0, 0);

    companion object {
        fun fromStored(rawType: String?, legacyText: String?): AdministrationFrequencyType {
            val cleanType = rawType?.trim().orEmpty()
            if (cleanType.isNotBlank()) {
                entries.firstOrNull { it.name.equals(cleanType, ignoreCase = true) }?.let { return it }
            }
            return inferFromLegacyText(legacyText.orEmpty())
        }

        fun inferFromLegacyText(raw: String): AdministrationFrequencyType {
            val norm = ListOrganizationEngine.normalizeText(raw)
            return when {
                norm.isBlank() -> ONCE_DAILY
                norm.contains("necesidad") || norm.contains("prn") || norm.contains("dolor") || norm.contains("fiebre") -> AS_NEEDED
                norm.contains("puntual") || norm.contains("unica vez") || norm.contains("dosis unica") || norm.contains("sin frecuencia") -> ONE_TIME
                norm.contains("alterno") || norm.contains("cada 2 dias") || norm.contains("un dia si") -> ALTERNATE_DAYS
                norm.contains("cada 4") || norm.contains("c/4") || norm.contains("4h") -> EVERY_4_HOURS
                norm.contains("cada 6") || norm.contains("c/6") || norm.contains("6h") -> EVERY_6_HOURS
                norm.contains("cada 8") || norm.contains("c/8") || norm.contains("8h") -> EVERY_8_HOURS
                norm.contains("cada 12") || norm.contains("c/12") || norm.contains("12h") -> EVERY_12_HOURS
                norm.contains("cada 24") || norm.contains("c/24") || norm.contains("24h") -> EVERY_24_HOURS
                norm.contains("cuatro veces") || norm.contains("4 veces") -> FOUR_TIMES_DAILY
                norm.contains("tres veces") || norm.contains("3 veces") -> THREE_TIMES_DAILY
                norm.contains("dos veces") || norm.contains("2 veces") -> TWICE_DAILY
                norm.contains("una vez") || norm.contains("1 vez") || norm.contains("diario") || norm.contains("diaria") -> ONCE_DAILY
                else -> CUSTOM
            }
        }
    }
}

data class MedicationPresentationProfile(
    val categoryLabel: String,
    val defaultDoseUnit: String,
    val doseUnitOptions: List<String>,
    val defaultConsumptionUnit: String,
    val consumptionUnitOptions: List<String>,
    val defaultInventoryUnit: String,
    val inventoryUnitOptions: List<String>,
    val defaultRoute: String,
    val routeOptions: List<String>,
    val concentrationHint: String,
    val allowsDecimal: Boolean,
    val showConcentrationField: Boolean = true,
    val supportsFreeInstructionAmount: Boolean = false
)

/**
 * Especificación pura (JVM) de presentación farmacéutica, unidades sin conversiones
 * automáticas destructivas, formato decimal seguro y evaluación de frecuencias.
 */
object MedicationFormSpec {

    val WEEK_DAYS = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo")

    fun weekDayDisplayLabel(key: String): String = when (ListOrganizationEngine.normalizeText(key)) {
        "lunes" -> "Lun"
        "martes" -> "Mar"
        "miercoles" -> "Mié"
        "jueves" -> "Jue"
        "viernes" -> "Vie"
        "sabado" -> "Sáb"
        "domingo" -> "Dom"
        else -> key.replaceFirstChar { it.uppercase() }
    }

    fun profileFor(formKey: String): MedicationPresentationProfile {
        val key = ListOrganizationEngine.normalizeText(formKey)
        return when {
            key in setOf("capsula", "capsulas") -> MedicationPresentationProfile(
                categoryLabel = "Cápsulas",
                defaultDoseUnit = "cápsula",
                doseUnitOptions = listOf("cápsula", "unidad", "mg", "mcg", "g"),
                defaultConsumptionUnit = "cápsula",
                consumptionUnitOptions = listOf("cápsula", "unidad"),
                defaultInventoryUnit = "cápsula",
                inventoryUnitOptions = listOf("cápsula", "unidad"),
                defaultRoute = "Oral",
                routeOptions = listOf("Oral"),
                concentrationHint = "Ej.: 500 mg (opcional)",
                allowsDecimal = true
            )
            key.contains("tableta") || key.contains("pastilla") || key.contains("comprimido") ||
                key.contains("gragea") || key.contains("sublingual") -> MedicationPresentationProfile(
                categoryLabel = "Tabletas y pastillas",
                defaultDoseUnit = "unidad",
                doseUnitOptions = listOf("unidad", "tableta", "mg", "mcg", "g", "UI"),
                defaultConsumptionUnit = "unidad",
                consumptionUnitOptions = listOf("unidad", "tableta"),
                defaultInventoryUnit = "unidad",
                inventoryUnitOptions = listOf("unidad", "tableta"),
                defaultRoute = if (key.contains("sublingual")) "Sublingual" else "Oral",
                routeOptions = listOf("Oral", "Sublingual", "Bucal"),
                concentrationHint = "Ej.: 500 mg (opcional)",
                allowsDecimal = true
            )
            key.contains("gota") || key.contains("colirio") || key.contains("oftalm") || key.contains("otic") -> {
                val defaultRoute = when {
                    key.contains("colirio") || key.contains("oftalm") -> "Oftálmica"
                    key.contains("otic") -> "Ótica"
                    key.contains("nasal") -> "Nasal"
                    else -> "Oral"
                }
                MedicationPresentationProfile(
                    categoryLabel = "Gotas",
                    defaultDoseUnit = "gotas",
                    doseUnitOptions = listOf("gotas", "ml", "mg"),
                    defaultConsumptionUnit = "gotas",
                    consumptionUnitOptions = listOf("gotas", "ml"),
                    defaultInventoryUnit = "ml",
                    inventoryUnitOptions = listOf("ml", "gotas", "frasco"),
                    defaultRoute = defaultRoute,
                    routeOptions = listOf("Oral", "Oftálmica", "Ótica", "Nasal"),
                    concentrationHint = "Ej.: 100 mg/ml o 0.5 % (opcional)",
                    allowsDecimal = true
                )
            }
            key.contains("jarabe") || key.contains("solucion") || key.contains("suspension") || key.contains("bucal") ->
                MedicationPresentationProfile(
                    categoryLabel = "Jarabes y soluciones",
                    defaultDoseUnit = "ml",
                    doseUnitOptions = listOf("ml", "mg", "cucharadita", "cucharada"),
                    defaultConsumptionUnit = "ml",
                    consumptionUnitOptions = listOf("ml"),
                    defaultInventoryUnit = "ml",
                    inventoryUnitOptions = listOf("ml", "frasco"),
                    defaultRoute = if (key.contains("bucal")) "Bucal" else "Oral",
                    routeOptions = listOf("Oral", "Bucal"),
                    concentrationHint = "Ej.: 120 mg/5 ml (opcional)",
                    allowsDecimal = true
                )
            key.contains("crema") || key.contains("pomada") || key.contains("unguento") ||
                key.contains("gel") || key.contains("locion") ->
                MedicationPresentationProfile(
                    categoryLabel = "Cremas y pomadas",
                    defaultDoseUnit = "aplicación",
                    doseUnitOptions = listOf("aplicación", "g", "ml", "capa fina"),
                    defaultConsumptionUnit = "aplicación",
                    consumptionUnitOptions = listOf("aplicación", "g", "ml"),
                    defaultInventoryUnit = if (key.contains("locion")) "ml" else "g",
                    inventoryUnitOptions = listOf("g", "ml", "tubo", "envase"),
                    defaultRoute = "Tópica",
                    routeOptions = listOf("Tópica", "Dérmica", "Oftálmica", "Vaginal"),
                    concentrationHint = "Ej.: 1 % o 5 mg/g (opcional)",
                    allowsDecimal = true,
                    supportsFreeInstructionAmount = true
                )
            key.contains("inhalad") || key.contains("aerosol") || key.contains("spray") || key.contains("nebuliz") ->
                MedicationPresentationProfile(
                    categoryLabel = "Aerosoles e inhaladores",
                    defaultDoseUnit = if (key.contains("spray")) "pulverización" else "inhalación",
                    doseUnitOptions = listOf("inhalación", "pulverización", "puff", "mcg", "mg", "ml"),
                    defaultConsumptionUnit = if (key.contains("spray")) "pulverización" else "inhalación",
                    consumptionUnitOptions = listOf("inhalación", "pulverización", "dosis", "ml"),
                    defaultInventoryUnit = if (key.contains("nebuliz")) "ml" else "dosis",
                    inventoryUnitOptions = listOf("dosis", "inhalaciones", "pulverizaciones", "ml", "frasco"),
                    defaultRoute = if (key.contains("nasal")) "Nasal" else "Inhalatoria",
                    routeOptions = listOf("Inhalatoria", "Nasal", "Bucal"),
                    concentrationHint = "Ej.: 100 mcg/inhalación (opcional)",
                    allowsDecimal = true
                )
            key.contains("inyecc") || key.contains("inyectab") || key.contains("ampolla") || key.contains("vial") ->
                MedicationPresentationProfile(
                    categoryLabel = "Inyectables",
                    defaultDoseUnit = "ml",
                    doseUnitOptions = listOf("ml", "UI", "unidad", "ampolla", "mg", "mcg"),
                    defaultConsumptionUnit = "ml",
                    consumptionUnitOptions = listOf("ml", "unidad", "UI", "ampolla"),
                    defaultInventoryUnit = "ml",
                    inventoryUnitOptions = listOf("ml", "unidad", "UI", "ampolla", "vial"),
                    defaultRoute = "Intramuscular",
                    routeOptions = listOf("Intramuscular", "Subcutánea", "Intravenosa", "Intradérmica"),
                    concentrationHint = "Ej.: 100 UI/ml o 500 mg/2 ml (opcional)",
                    allowsDecimal = true
                )
            key.contains("polvo") || key.contains("sobre") ->
                MedicationPresentationProfile(
                    categoryLabel = "Sobres y polvos",
                    defaultDoseUnit = "sobre",
                    doseUnitOptions = listOf("sobre", "g", "mg", "ml"),
                    defaultConsumptionUnit = "sobre",
                    consumptionUnitOptions = listOf("sobre", "g"),
                    defaultInventoryUnit = "sobre",
                    inventoryUnitOptions = listOf("sobre", "unidad"),
                    defaultRoute = "Oral",
                    routeOptions = listOf("Oral"),
                    concentrationHint = "Ej.: 500 mg/sobre (opcional)",
                    allowsDecimal = true
                )
            key.contains("supositorio") || key.contains("ovulo") ->
                MedicationPresentationProfile(
                    categoryLabel = if (key.contains("ovulo")) "Óvulos" else "Supositorios",
                    defaultDoseUnit = "unidad",
                    doseUnitOptions = listOf("unidad", "supositorio", "óvulo", "mg"),
                    defaultConsumptionUnit = "unidad",
                    consumptionUnitOptions = listOf("unidad"),
                    defaultInventoryUnit = "unidad",
                    inventoryUnitOptions = listOf("unidad"),
                    defaultRoute = if (key.contains("ovulo")) "Vaginal" else "Rectal",
                    routeOptions = listOf("Rectal", "Vaginal"),
                    concentrationHint = "Ej.: 500 mg (opcional)",
                    allowsDecimal = false
                )
            key.contains("parche") ->
                MedicationPresentationProfile(
                    categoryLabel = "Parches",
                    defaultDoseUnit = "parche",
                    doseUnitOptions = listOf("parche", "unidad", "mg/24h"),
                    defaultConsumptionUnit = "parche",
                    consumptionUnitOptions = listOf("parche", "unidad"),
                    defaultInventoryUnit = "parche",
                    inventoryUnitOptions = listOf("parche", "unidad"),
                    defaultRoute = "Transdérmica",
                    routeOptions = listOf("Transdérmica"),
                    concentrationHint = "Ej.: 5 mg/24h (opcional)",
                    allowsDecimal = false
                )
            else -> MedicationPresentationProfile(
                categoryLabel = "Otra presentación",
                defaultDoseUnit = "unidad",
                doseUnitOptions = listOf("unidad", "ml", "g", "mg", "gotas", "aplicación", "inhalación", "dosis"),
                defaultConsumptionUnit = "unidad",
                consumptionUnitOptions = listOf("unidad", "ml", "g", "gotas", "aplicación", "dosis"),
                defaultInventoryUnit = "unidad",
                inventoryUnitOptions = listOf("unidad", "ml", "g", "dosis"),
                defaultRoute = "Oral",
                routeOptions = listOf("Oral", "Tópica", "Inhalatoria", "Nasal", "Oftálmica", "Ótica", "Intramuscular", "Subcutánea", "Intravenosa", "Rectal", "Vaginal", "Sublingual", "Otra"),
                concentrationHint = "Ej.: 500 mg, 5 mg/ml (opcional)",
                allowsDecimal = true,
                supportsFreeInstructionAmount = true
            )
        }
    }

    /** Acepta punto o coma decimal sin truncar ni redondear valores prescritos. */
    fun parseDecimal(raw: String): Double? {
        val clean = raw.trim().replace(",", ".")
        if (clean.isBlank()) return null
        val parsed = clean.toDoubleOrNull() ?: return null
        return if (parsed.isFinite()) parsed else null
    }

    /** Formatea cantidades decimales de forma legible sin ceros innecesarios ni pérdida de decimales. */
    fun formatQuantity(value: Double): String {
        if (!value.isFinite()) return "0"
        val roundedInt = kotlin.math.round(value)
        return if (kotlin.math.abs(value - roundedInt) < 1e-6) {
            roundedInt.toLong().toString()
        } else {
            val formatted = String.format(Locale.US, "%.3f", value)
                .trimEnd('0')
                .trimEnd('.')
            formatted.ifBlank { "0" }
        }
    }

    fun formatStockWithUnit(amount: Double, inventoryUnit: String, fallbackFormKey: String): String {
        val unit = inventoryUnit.trim().ifBlank { profileFor(fallbackFormKey).defaultInventoryUnit }
        return "${formatQuantity(amount)} ${pluralizeUnit(amount, unit)}"
    }

    fun pluralizeUnit(amount: Double, unit: String): String {
        val clean = unit.trim()
        if (clean.isBlank()) return ""
        val isSingular = kotlin.math.abs(amount - 1.0) < 1e-6
        if (isSingular) return clean
        return when (clean.lowercase(Locale.ROOT)) {
            "unidad" -> "unidades"
            "tableta" -> "tabletas"
            "cápsula", "capsula" -> "cápsulas"
            "pastilla" -> "pastillas"
            "gota" -> "gotas"
            "aplicación", "aplicacion" -> "aplicaciones"
            "inhalación", "inhalacion" -> "inhalaciones"
            "pulverización", "pulverizacion" -> "pulverizaciones"
            "ampolla" -> "ampollas"
            "sobre" -> "sobres"
            "parche" -> "parches"
            "vial" -> "viales"
            "frasco" -> "frascos"
            "caja" -> "cajas"
            "paquete" -> "paquetes"
            "blister", "blíster" -> "blísters"
            "tubo" -> "tubos"
            "envase" -> "envases"
            "cucharadita" -> "cucharaditas"
            "cucharada" -> "cucharadas"
            else -> clean // ml, g, mg, mcg, UI, gotas, dosis, puff no cambian
        }
    }

    fun buildFrequencySummary(
        type: AdministrationFrequencyType,
        intervalHours: Int = 0,
        intervalDays: Int = 0,
        selectedDays: Set<String> = emptySet(),
        prnReason: String = "",
        prnRestrictions: String = ""
    ): String = when (type) {
        AdministrationFrequencyType.CUSTOM -> buildString {
            when {
                intervalHours > 0 -> append("Cada $intervalHours h")
                intervalDays > 1 -> append("Cada $intervalDays días")
                intervalDays == 1 -> append("Diario")
                else -> append("Personalizada")
            }
            if (selectedDays.isNotEmpty() && selectedDays.size < 7) {
                val ordered = WEEK_DAYS.filter { it in selectedDays }.map { weekDayDisplayLabel(it) }
                if (ordered.isNotEmpty()) append(" · ${ordered.joinToString(", ")}")
            }
        }
        AdministrationFrequencyType.AS_NEEDED -> buildString {
            append(type.label)
            if (prnReason.isNotBlank()) append(" (${prnReason.trim()})")
            if (prnRestrictions.isNotBlank()) append(" · ${prnRestrictions.trim()}")
        }
        else -> type.label
    }

    /**
     * Calcula únicamente horas de reloj a partir de la hora de inicio elegida por el usuario.
     * Nunca modifica ni inventa la dosis prescrita.
     */
    fun suggestClockTimes(
        type: AdministrationFrequencyType,
        startTimeHhMm: String,
        customIntervalHours: Int = 0
    ): List<String> {
        val base = DateTimeUtils.parseHourMinuteOrNull(startTimeHhMm) ?: return emptyList()
        val (count, stepHours) = when (type) {
            AdministrationFrequencyType.ONCE_DAILY,
            AdministrationFrequencyType.EVERY_24_HOURS,
            AdministrationFrequencyType.ALTERNATE_DAYS -> 1 to 24
            AdministrationFrequencyType.TWICE_DAILY,
            AdministrationFrequencyType.EVERY_12_HOURS -> 2 to 12
            AdministrationFrequencyType.THREE_TIMES_DAILY,
            AdministrationFrequencyType.EVERY_8_HOURS -> 3 to 8
            AdministrationFrequencyType.FOUR_TIMES_DAILY,
            AdministrationFrequencyType.EVERY_6_HOURS -> 4 to 6
            AdministrationFrequencyType.EVERY_4_HOURS -> 6 to 4
            AdministrationFrequencyType.CUSTOM -> {
                if (customIntervalHours in 1..23) {
                    (24 / customIntervalHours).coerceIn(1, 6) to customIntervalHours
                } else return listOf(formatHhMm(base))
            }
            AdministrationFrequencyType.AS_NEEDED -> return emptyList()
            AdministrationFrequencyType.ONE_TIME -> return listOf(formatHhMm(base))
        }
        return (0 until count)
            .map { idx -> formatHhMm(base.plusHours((idx * stepHours).toLong())) }
            .distinct()
    }

    /**
     * Duración predeterminada de la ventana horaria (en minutos) para los horarios generados.
     * Conserva 60 minutos por defecto (coherente con ScheduleEntry 08:00 -> 09:00) y reduce a
     * 45 minutos solo cuando el intervalo personalizado es de 1 hora para evitar solapamientos.
     */
    fun suggestedWindowMinutes(
        type: AdministrationFrequencyType? = null,
        customIntervalHours: Int = 0
    ): Int = if (type == AdministrationFrequencyType.CUSTOM && customIntervalHours == 1) 45 else 60

    /** Calcula la hora de fin de ventana (+60 min por defecto, cruzando medianoche si aplica). */
    fun defaultWindowEnd(
        startTimeHhMm: String,
        type: AdministrationFrequencyType? = null,
        customIntervalHours: Int = 0
    ): String {
        val base = DateTimeUtils.parseHourMinuteOrNull(startTimeHhMm) ?: return startTimeHhMm.trim()
        val minutes = suggestedWindowMinutes(type, customIntervalHours).toLong()
        return formatHhMm(base.plusMinutes(minutes))
    }

    /**
     * Determina si pulsar «Generar horas» reemplazaría horarios existentes o modificados
     * manualmente por el usuario y, por tanto, debe solicitar confirmación previa.
     */
    fun shouldConfirmReplaceSchedules(
        scheduleCount: Int,
        hasPersistedSchedules: Boolean,
        firstHora: String,
        firstVentanaFin: String,
        firstDosis: String,
        globalDosis: String,
        firstEsDiario: Boolean,
        firstSelectedDays: Set<String>
    ): Boolean {
        if (scheduleCount > 1) return true
        if (hasPersistedSchedules) return true
        if (scheduleCount <= 0) return false
        val normHora = DateTimeUtils.normalizeHourMinute(firstHora) ?: firstHora.trim()
        val normFin = DateTimeUtils.normalizeHourMinute(firstVentanaFin) ?: firstVentanaFin.trim()
        val defaultStart = "08:00"
        val defaultEnd = "09:00"
        if (normHora != defaultStart || (normFin != defaultEnd && normFin != normHora)) return true
        if (!firstEsDiario || firstSelectedDays.isNotEmpty()) return true
        val normFirstDose = parseDecimal(firstDosis)
        val normGlobalDose = parseDecimal(globalDosis)
        if (firstDosis.trim() != globalDosis.trim() && normFirstDose != normGlobalDose) return true
        return false
    }

    data class ScheduleConflictInput(
        val hora: String,
        val esDiario: Boolean,
        val selectedDays: Set<String>
    )

    /**
     * Detecta si existen horarios duplicados a la misma hora con días coincidentes.
     * Permite repetir la misma hora en días distintos (p. ej. Lun 08:00 y Mar 08:00).
     */
    fun findConflictingScheduleHour(
        entries: List<ScheduleConflictInput>,
        ignoreDaySelection: Boolean = false
    ): String? {
        for (i in entries.indices) {
            val a = entries[i]
            val hourA = DateTimeUtils.normalizeHourMinute(a.hora) ?: continue
            val daysA = if (ignoreDaySelection || a.esDiario || a.selectedDays.isEmpty()) WEEK_DAYS.toSet()
            else a.selectedDays.map { ListOrganizationEngine.normalizeText(it) }.toSet()
            for (j in i + 1 until entries.size) {
                val b = entries[j]
                val hourB = DateTimeUtils.normalizeHourMinute(b.hora) ?: continue
                if (hourA != hourB) continue
                val daysB = if (ignoreDaySelection || b.esDiario || b.selectedDays.isEmpty()) WEEK_DAYS.toSet()
                else b.selectedDays.map { ListOrganizationEngine.normalizeText(it) }.toSet()
                if (daysA.intersect(daysB).isNotEmpty()) return hourA
            }
        }
        return null
    }

    data class PlannedAlarmSlot(
        val type: String,
        val time: LocalTime,
        val messagePrefix: String,
        val offsetMinutes: Long = 0L
    )

    private fun formatLeadPrefix(minutesBefore: Int): String = when {
        minutesBefore == 1440 -> "En 1 día"
        minutesBefore >= 60 && minutesBefore % 60 == 0 -> {
            val h = minutesBefore / 60
            if (h == 1) "En 1 hora" else "En $h horas"
        }
        else -> "En $minutesBefore minutos"
    }

    /**
     * Calcula hasta 4 disparadores exactos por dosis preservando `offsetMinutes` para
     * soportar cruces de medianoche (ej. 00:05 - 15 min o 23:45 -> 00:30):
     * 1. `ANTES`: `minutesBefore` min antes de la hora programada (15 min por defecto).
     * 2. `HORA`: a la hora exacta de la dosis.
     * 3. `PRE_CLOSE`: 15 min antes de cerrar la ventana (solo si la ventana > 15 min).
     * 4. `POST_CLOSE`: 15 min después de cerrar la ventana si sigue sin registrar.
     *
     * Nunca programa dos avisos en el mismo minuto (`usedOffsets`).
     */
    fun computeAlarmSlots(
        hora: LocalTime,
        fin: LocalTime,
        minutesBefore: Int = 15
    ): List<PlannedAlarmSlot> {
        val startSec = hora.toSecondOfDay()
        val endSec = fin.toSecondOfDay()
        val spanMinutes = ((endSec - startSec) / 60).let { if (it < 0) it + 1440 else it }
        val lead = minutesBefore.coerceIn(0, 1440)
        val slots = mutableListOf<PlannedAlarmSlot>()
        val usedOffsets = mutableSetOf<Long>()

        if (lead > 0) {
            val offset = -lead.toLong()
            if (usedOffsets.add(offset)) {
                slots += PlannedAlarmSlot(
                    type = "ANTES",
                    time = hora.minusMinutes(lead.toLong()),
                    messagePrefix = formatLeadPrefix(lead),
                    offsetMinutes = offset
                )
            }
        }
        if (usedOffsets.add(0L)) {
            slots += PlannedAlarmSlot("HORA", hora, "Hora de tomar", 0L)
        }
        if (spanMinutes > 15) {
            val preCloseOffset = (spanMinutes - 15).toLong()
            if (usedOffsets.add(preCloseOffset)) {
                slots += PlannedAlarmSlot(
                    type = "PRE_CLOSE",
                    time = fin.minusMinutes(15),
                    messagePrefix = "15 min antes del cierre",
                    offsetMinutes = preCloseOffset
                )
            }
        }
        val postCloseOffset = (spanMinutes + 15).toLong()
        if (usedOffsets.add(postCloseOffset)) {
            slots += PlannedAlarmSlot(
                type = "POST_CLOSE",
                time = fin.plusMinutes(15),
                messagePrefix = "Sin registrar",
                offsetMinutes = postCloseOffset
            )
        }
        return slots
    }

    fun computeSlotTriggerDateTime(
        targetDate: java.time.LocalDate,
        hora: LocalTime,
        offsetMinutes: Long
    ): java.time.LocalDateTime = java.time.LocalDateTime.of(targetDate, hora).plusMinutes(offsetMinutes)

    fun formatAlarmDisplayLabel(
        medicationName: String,
        doseLabel: String = "",
        treatmentName: String = ""
    ): String {
        val med = medicationName.trim()
        val dose = doseLabel.trim()
        val treat = treatmentName.trim()
        return buildString {
            append(med)
            if (dose.isNotBlank()) append(" ($dose)")
            if (treat.isNotBlank()) append(" · $treat")
        }
    }

    fun formatDoseQuantityLabel(quantity: Double, unit: String): String {
        if (quantity <= 0.0) return ""
        val qtyStr = if (quantity % 1.0 == 0.0) quantity.toInt().toString() else quantity.toString()
        val cleanUnit = unit.trim()
        return if (cleanUnit.isNotBlank()) "$qtyStr $cleanUnit" else qtyStr
    }

    fun formatHhMm(time: LocalTime): String =
        "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"

    fun scheduleDaysForFrequency(
        type: AdministrationFrequencyType,
        customDays: Set<String>
    ): List<String> = when {
        type == AdministrationFrequencyType.AS_NEEDED -> listOf("segun_necesidad")
        type == AdministrationFrequencyType.ONE_TIME -> listOf("puntual")
        type == AdministrationFrequencyType.ALTERNATE_DAYS -> listOf("cada_2_dias")
        type == AdministrationFrequencyType.CUSTOM && customDays.isNotEmpty() && customDays.size < 7 ->
            WEEK_DAYS.filter { it in customDays }
        else -> listOf("diario")
    }

    /** Determina si un horario debe disparar recordatorio automático en una fecha dada. */
    fun shouldRemindOnDate(schedule: MedicationSchedule, date: LocalDate): Boolean {
        if (schedule.esSegunNecesidad || schedule.esPuntual) return false
        val daysNorm = schedule.diasSemana.map { ListOrganizationEngine.normalizeText(it) }
        if ("segun_necesidad" in daysNorm || "puntual" in daysNorm) return false
        val effectiveIntervalDays = when {
            schedule.intervaloDias > 1 -> schedule.intervaloDias
            schedule.frecuenciaTipo.equals(AdministrationFrequencyType.ALTERNATE_DAYS.name, ignoreCase = true) ||
                "cada_2_dias" in daysNorm -> 2
            else -> 0
        }
        if (effectiveIntervalDays > 1) {
            val anchor = schedule.fechaInicioFrecuencia.trim().let { raw ->
                runCatching { LocalDate.parse(raw) }.getOrNull()
            } ?: return true
            val diff = ChronoUnit.DAYS.between(anchor, date)
            return diff >= 0 && (diff % effectiveIntervalDays.toLong() == 0L)
        }
        if ("diario" in daysNorm || daysNorm.isEmpty()) return true
        val dayKey = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "lunes"
            DayOfWeek.TUESDAY -> "martes"
            DayOfWeek.WEDNESDAY -> "miercoles"
            DayOfWeek.THURSDAY -> "jueves"
            DayOfWeek.FRIDAY -> "viernes"
            DayOfWeek.SATURDAY -> "sabado"
            DayOfWeek.SUNDAY -> "domingo"
            null -> return true
        }
        return dayKey in daysNorm
    }
}
