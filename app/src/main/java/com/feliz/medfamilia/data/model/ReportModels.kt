package com.feliz.medfamilia.data.model

enum class ReportPeriodModality(val label: String) {
    NOW("Ahora"),
    DAILY("Diario"),
    WEEKLY("Semanal"),
    MONTHLY("Mensual"),
    YEARLY("Anual"),
    CUSTOM("Personalizado"),
    FULL_HISTORY("Histórico completo")
}

enum class ReportDataModule(val label: String) {
    TREATMENTS("Tratamientos"),
    MEDICATIONS("Medicamentos"),
    THERAPIES("Terapias"),
    APPOINTMENTS("Citas médicas"),
    INVENTORY("Inventario y compras"),
    ACTIVITIES("Actividades"),
    GENERAL("General")
}

enum class ReportHistoryScope(val label: String) {
    ALL("Todo accesible"),
    PATIENT("Historial del paciente"),
    TREATMENT("Historial de tratamiento"),
    THERAPY("Historial de terapia"),
    MEDICATIONS("Historial de medicamentos"),
    ACTIVITIES("Historial de actividades"),
    FAMILY_MEMBER("Integrante familiar"),
    FULL_FAMILY("Toda la familia")
}

enum class ReportFrequency(val label: String) {
    DAILY("Diario"),
    WEEKLY("Semanal"),
    MONTHLY("Mensual"),
    YEARLY("Anual")
}

data class ReportDateRange(
    val startDate: String,
    val endDate: String,
    val modality: ReportPeriodModality,
    val displayLabel: String,
    val periodKey: String
)

data class DailyReportStat(
    val date: String,
    val label: String,
    val total: Int,
    val completed: Int,
    val missed: Int,
    val pending: Int
)

data class ReportReversionEvent(
    val date: String,
    val time: String,
    val isoDate: String,
    val eventType: String,       // "Reversión", "Corrección", "Cambio de programación", "Modificación"
    val entityName: String,
    val previousState: String,
    val newState: String,
    val responsible: String,
    val reasonOrDetail: String,
    val source: String = ""
)

data class ReportTreatmentSummary(
    val treatmentId: String = "",
    val patientName: String = "",
    val treatmentName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val status: String = "",
    val validationErrors: List<String> = emptyList()
) {
    val isValid: Boolean
        get() = validationErrors.isEmpty() &&
            patientName.isNotBlank() &&
            treatmentName.isNotBlank() &&
            startDate.isNotBlank() &&
            endDate.isNotBlank() &&
            status.isNotBlank()
}

data class ReportMedicationSummary(
    val medicationId: String,
    val medicationName: String,
    val medicationTipo: String,
    val sourceLabel: String,
    val startDate: String,
    val endDateOrStatus: String,
    val doseScheduleSummary: String,
    val frequency: String,
    val totalRecorded: Int,
    val completedCount: Int,
    val missedCount: Int,
    val pendingCount: Int,
    val reversionsCount: Int,
    val scheduleChangesCount: Int,
    val currentStockLabel: String
)

data class ReportGapPeriod(
    val startDate: String,
    val endDate: String,
    val missingDays: Long,
    val description: String
)

data class ReportTherapySummary(
    val therapyId: String,
    val therapyName: String,
    val therapyType: String,
    val patientName: String,
    val therapistName: String,
    val centerName: String,
    val statusLabel: String,
    val startDate: String,
    val endDateOrStatus: String,
    val objectives: String,
    val plannedCount: Int,
    val completedCount: Int,
    val missedCount: Int,
    val cancelledCount: Int,
    val pendingCount: Int,
    val progressPercent: Double,
    val progressLabel: String,
    val evolutionSummary: String,
    val therapistNotesSummary: String,
    val costSummary: String = "",
    val scheduleSummary: String = ""
)

data class ReportScheduleConfig(
    val scheduleId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val name: String = "",
    val frequency: String = ReportFrequency.WEEKLY.name,
    val executionTime: String = "08:00",
    val reportType: String = ReportPeriodModality.WEEKLY.name,
    val module: String = ReportDataModule.TREATMENTS.name,
    val treatmentId: String = "",
    val treatmentName: String = "",
    val exportFormat: String = "PDF",
    val recipients: List<String> = emptyList(),
    val enabled: Boolean = true,
    val lastRunDate: String = "",
    val lastRunPeriodKey: String = "",
    val lastRunTimestamp: Long = 0L,
    val lastRunStatus: String = "PENDIENTE",
    val lastRunMessage: String = "",
    val lastExportedFile: String = "",
    val timeZoneId: String = "",
    val isSystemManagedAutoReport: Boolean = false,
    val useRollingPeriod: Boolean = false,
    val monthlyDayOfMonth: Int = 1,
    val reportPreviousMonth: Boolean = false,
    val selectedYear: Int = 0,
    val selectedMonth: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ReportHistoryEntry(
    val entryId: String = "",
    val userId: String = "",
    val familyId: String = "",
    val title: String = "",
    val module: String = ReportDataModule.TREATMENTS.name,
    val periodModality: String = "",
    val periodLabel: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val treatmentId: String = "",
    val treatmentName: String = "",
    val compliancePercent: Int = 0,
    val totalRecords: Int = 0,
    val exportFormat: String = "",
    val fileName: String = "",
    val status: String = "GENERADO",
    val notes: String = "",
    val generatedBy: String = "",
    val generatedAt: Long = System.currentTimeMillis(),
    val generatedAtDisplay: String = "",
    val isAutomatic: Boolean = false,
    val scheduleId: String = "",
    val periodKey: String = "",
    val timeZoneId: String = "",
    val activeTreatmentsCount: Int = 0,
    val finishedTreatmentsCount: Int = 0,
    val completedDoses: Int = 0,
    val missedDoses: Int = 0,
    val pendingDoses: Int = 0,
    val outOfScheduleDoses: Int = 0,
    val evolutionSummary: String = "",
    val incidentsSummary: String = ""
)
