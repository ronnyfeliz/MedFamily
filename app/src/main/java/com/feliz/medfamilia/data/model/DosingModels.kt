package com.feliz.medfamilia.data.model

enum class DoseUnit(val label: String) {
    TABLETS("Pastillas"),
    CAPSULES("Cápsulas"),
    ML("Mililitros"),
    DROPS("Gotas"),
    SACHETS("Sobres"),
    INJECTIONS("Inyecciones"),
    APPLICATIONS("Aplicaciones"),
    OTHER("Otra")
}

enum class TreatmentStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,
    CANCELLED
}

enum class DosingModality {
    FIXED,
    PROGRESSIVE,
    INTERMITTENT,
    CUSTOM_CALENDAR,
    PRN,
    PHASED
}

enum class AdministrationStatus {
    TAKEN_AS_PRESCRIBED,
    TAKEN_DIFFERENT_DOSE,
    NOT_TAKEN,
    PENDING,
    CANCELLED
}

data class DosePhase(
    val phaseId: String = "",
    val name: String = "",
    val startDate: String = "",
    val endDate: String? = null,
    val quantity: Double = 0.0,
    val unit: DoseUnit = DoseUnit.TABLETS,
    val customUnit: String = "",
    val schedules: List<String> = emptyList(),
    val daysOfWeek: List<Int> = emptyList()
)

data class CustomCalendarEntry(
    val entryId: String = "",
    val date: String = "",
    val time: String = "",
    val quantity: Double = 0.0,
    val unit: DoseUnit = DoseUnit.TABLETS,
    val customUnit: String = "",
    val notes: String = ""
)

data class PrnConfig(
    val minIntervalMinutes: Int? = null,
    val maxDailyQuantity: Double? = null,
    val indication: String = ""
)

data class AdministrationPlan(
    val planId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val patientId: String = "",
    val pacienteNombre: String = "",
    val treatmentId: String = "",
    val medicationId: String = "",
    val version: Int = 1,
    val effectiveFromDate: String = "",
    val effectiveUntilDate: String? = null,
    val createdByUid: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val changeReason: String = "",
    val modality: DosingModality = DosingModality.FIXED,
    val unit: DoseUnit = DoseUnit.TABLETS,
    val customUnit: String = "",
    val presentation: String = "",
    val defaultQuantity: Double? = null,
    val schedules: List<String> = emptyList(),
    val daysOfWeek: List<Int> = emptyList(),
    val phases: List<DosePhase> = emptyList(),
    val customEntries: List<CustomCalendarEntry> = emptyList(),
    val prnConfig: PrnConfig? = null,
    val needsReview: Boolean = false
)

data class AdministrationLog(
    val logId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val patientId: String = "",
    val pacienteNombre: String = "",
    val treatmentId: String = "",
    val medicationId: String = "",
    val planId: String = "",
    val planVersion: Int = 1,
    val scheduledDate: String = "",
    val scheduledTime: String = "",
    val administeredAt: Long = 0L,
    val prescribedQuantity: Double = 0.0,
    val administeredQuantity: Double = 0.0,
    val unit: DoseUnit = DoseUnit.TABLETS,
    val customUnit: String = "",
    val status: AdministrationStatus = AdministrationStatus.PENDING,
    val deviationReason: String = "",
    val prnReason: String = "",
    val notes: String = "",
    val recordedByUid: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val correctsLogId: String? = null,
    val supersededByLogId: String? = null
)
