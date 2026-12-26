package com.feliz.medfamilia.data.model

enum class TherapyStatus(val label: String) {
    ACTIVE("Activa"),
    PAUSED("Pausada"),
    FINISHED("Finalizada"),
    CANCELLED("Cancelada")
}

enum class TherapyLocationType(val label: String) {
    SPECIALIZED_CENTER("Centro especializado"),
    CONSULTING_ROOM("Consultorio"),
    PATIENT_HOME("Domicilio del paciente"),
    EDUCATIONAL_INSTITUTION("Institución educativa"),
    VIRTUAL("Terapia virtual"),
    OTHER("Otra ubicación personalizada")
}

enum class TherapyCostMode(val label: String) {
    FREE("Terapia gratuita"),
    PER_SESSION_FIXED("Pagada por sesión completa"),
    PER_ACTIVITY("Por actividades dentro de cada sesión")
}

enum class TherapyPaymentStatus(val label: String) {
    FREE("Gratuita"),
    PENDING("Pendiente de pago"),
    PARTIAL("Parcialmente pagada"),
    PAID("Pagada"),
    OVERDUE("Pago vencido")
}

enum class TherapySessionStatus(val label: String) {
    PENDING("PENDIENTE"),
    COMPLETED("REALIZADA"),
    NOT_COMPLETED("NO REALIZADA"),
    CANCELLED("CANCELADA"),
    RESCHEDULED("REPROGRAMADA")
}

object DefaultTherapyCatalogs {
    val types: List<String> = listOf(
        "Terapia física",
        "Terapia ocupacional",
        "Terapia del habla y lenguaje",
        "Terapia psicológica",
        "Terapia conductual",
        "Terapia respiratoria",
        "Terapia sensorial",
        "Fisioterapia"
    )

    val notCompletedReasons: List<String> = listOf(
        "Paciente ausente",
        "Cancelación del centro",
        "Problemas de transporte",
        "Enfermedad",
        "Problemas de horario",
        "Otro motivo"
    )

    val paymentMethods: List<String> = listOf(
        "Efectivo",
        "Transferencia bancaria",
        "Tarjeta",
        "Seguro médico",
        "Cobertura institucional",
        "Otro"
    )
}

data class TherapyActivityItem(
    val activityId: String = "",
    val name: String = "",
    val durationMinutes: Int = 30,
    val cost: Double = 0.0
)

data class TherapyWeeklySlot(
    val dayOfWeek: Int = 1,          // 1 = Lunes .. 7 = Domingo (ISO)
    val startTime: String = "09:00", // HH:mm
    val endTime: String = "10:00",   // HH:mm
    val durationMinutes: Int = 60,
    val activityNames: List<String> = emptyList()
)

data class TherapyReminderConfig(
    val oneDayBefore: Boolean = true,
    val twoHoursBefore: Boolean = false,
    val oneHourBefore: Boolean = true,
    val thirtyMinutesBefore: Boolean = true,
    val customMinutesBefore: Int? = null
) {
    fun activeMinutesOffsets(): List<Int> = buildList {
        if (oneDayBefore) add(1440)
        if (twoHoursBefore) add(120)
        if (oneHourBefore) add(60)
        if (thirtyMinutesBefore) add(30)
        customMinutesBefore?.takeIf { it > 0 && it !in this }?.let { add(it) }
    }.sortedDescending()
}

data class Therapy(
    val therapyId: String = "",
    val userId: String = "",
    val ownerId: String = "",
    val createdBy: String = "",
    val familyId: String = "",
    val sharedWithFamilyIds: List<String> = emptyList(),
    val patientId: String = "",
    val patientName: String = "",
    val assignedMemberUids: List<String> = emptyList(),
    val assignedMemberNames: List<String> = emptyList(),

    // A. Información general
    val nombre: String = "",
    val therapyType: String = "Terapia física",
    val description: String = "",
    val objectives: String = "",
    val startDate: String = "",          // yyyy-MM-dd
    val estimatedEndDate: String = "",   // yyyy-MM-dd (opcional)
    val actualEndDate: String = "",
    val status: String = TherapyStatus.ACTIVE.name,

    // B. Información del profesional o centro
    val doctorId: String = "",
    val facilityId: String = "",
    val therapistName: String = "",
    val additionalTherapists: List<String> = emptyList(),
    val specialty: String = "",
    val centerName: String = "",
    val phone: String = "",
    val email: String = "",
    val professionalAddress: String = "",
    val additionalProInfo: String = "",

    // C. Ubicación
    val locationType: String = TherapyLocationType.SPECIALIZED_CENTER.name,
    val locationTypeCustom: String = "",
    val exactAddress: String = "",
    val locationReferences: String = "",
    val locationInstructions: String = "",

    // D. Configuración de sesiones
    val unlimitedSessions: Boolean = false,
    val totalSessionsPlanned: Int = 12,
    val activitiesPerSessionCount: Int = 1,
    val sessionDurationMinutes: Int = 60,
    val individualActivityDurationMinutes: Int = 60,
    val weeklyFrequency: Int = 3,
    val daysOfWeek: List<Int> = listOf(1, 3, 5), // Lun, Mié, Vie
    val weeklySlots: List<TherapyWeeklySlot> = emptyList(),
    val activitiesTemplate: List<TherapyActivityItem> = emptyList(),
    val programDurationWeeks: Int = 4,

    // E. Configuración económica y pagos
    val costMode: String = TherapyCostMode.PER_SESSION_FIXED.name,
    val freeProvider: String = "",
    val coveredByInstitution: String = "",
    val costPerSession: Double = 0.0,
    val currency: String = "RD$",
    val chargeByIndividualActivity: Boolean = false,
    val activitiesCostList: List<TherapyActivityItem> = emptyList(),
    val estimatedTotalCost: Double = 0.0,

    // F. Recordatorios y ciclo de vida
    val reminderConfig: TherapyReminderConfig = TherapyReminderConfig(),
    val archived: Boolean = false,
    val deletedAt: Long? = null,
    val deletedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class TherapySession(
    val sessionId: String = "",
    val therapyId: String = "",
    val familyId: String = "",
    val userId: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val therapyName: String = "",
    val therapyType: String = "",
    val sessionNumber: Int = 1,
    val scheduledDate: String = "",       // yyyy-MM-dd
    val startTime: String = "09:00",      // HH:mm
    val endTime: String = "10:00",        // HH:mm
    val plannedDurationMinutes: Int = 60,
    val actualDurationMinutes: Int? = null,
    val customModified: Boolean = false,
    val originalDate: String = "",
    val originalStartTime: String = "",
    val therapistName: String = "",
    val locationSummary: String = "",

    // Asistencia y cumplimiento
    val status: String = TherapySessionStatus.PENDING.name,
    val completedDate: String = "",
    val completedTime: String = "",
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val notCompletedReason: String = "",
    val notCompletedNotes: String = "",

    // Información clínica adicional por sesión
    val activitiesPerformed: String = "",
    val therapistObservations: String = "",
    val evolutionObserved: String = "",
    val recommendations: String = "",
    val incidents: String = "",
    val objectivesWorked: String = "",
    val nextActivities: String = "",

    // Información económica por sesión (independiente de asistencia)
    val sessionCost: Double = 0.0,
    val amountPaid: Double = 0.0,
    val paymentStatus: String = TherapyPaymentStatus.PENDING.name,
    val dueDate: String = "",

    // Auditoría de reversiones
    val revertedCount: Int = 0,
    val lastRevertedAt: Long = 0L,
    val lastRevertedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class TherapyPayment(
    val paymentId: String = "",
    val therapyId: String = "",
    val sessionId: String = "", // Vacío si es abono/pago general a la terapia
    val familyId: String = "",
    val userId: String = "",
    val patientId: String = "",
    val therapyName: String = "",
    val scheduledCost: Double = 0.0,
    val amountPaid: Double = 0.0,
    val paymentDate: String = "",
    val paymentTime: String = "",
    val paymentMethod: String = "Efectivo",
    val paidByName: String = "",
    val receiptNumber: String = "",
    val observations: String = "",
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class TherapySessionReversion(
    val reversionId: String = "",
    val therapyId: String = "",
    val sessionId: String = "",
    val sessionNumber: Int = 1,
    val familyId: String = "",
    val userId: String = "",
    val previousStatus: String = "",
    val newStatus: String = TherapySessionStatus.PENDING.name,
    val revertedByUid: String = "",
    val revertedByName: String = "",
    val revertedDate: String = "",
    val revertedTime: String = "",
    val reason: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class TherapyShareRequest(
    val requestId: String = "",
    val therapyId: String = "",
    val therapyName: String = "",
    val sourceFamilyId: String = "",
    val targetFamilyId: String = "",
    val targetFamilyName: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val patientName: String = "",
    val status: String = "PENDING", // PENDING | APPROVED | REJECTED
    val reviewedByUid: String = "",
    val reviewedAt: Long? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
