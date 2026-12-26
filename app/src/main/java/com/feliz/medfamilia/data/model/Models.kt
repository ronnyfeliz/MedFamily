package com.feliz.medfamilia.data.model

data class User(
    val userId: String = "",
    val nombre: String = "",
    val rol: String = "cuidador",
    val familyId: String = "",
    val familyIds: List<String> = emptyList(),
    val email: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val fechaNacimiento: String = "",
    val emailVerified: Boolean = false,
    val termsAcceptedVersion: String = "",
    val termsAcceptedAt: Long = 0L,
    val avatarType: String = "DEFAULT",
    val avatarId: String = "",
    val profileImageUrl: String = "",
    val useDefaultAvatar: Boolean = true,
    val authProvider: String = "password",
    val createdAt: Long = 0L,
    val firstAccessAt: Long = 0L,
    val lastAccessAt: Long = 0L,
    val bio: String = "",
    val profilePublic: Boolean = false,
    val presenceVisibility: String = "ALL_FAMILIES",
    val presenceAwayMinutes: Int = 5
)

data class FamilyMemberProfileView(
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val familyName: String = "",
    val role: String = "cuidador",
    val joinedAt: Long = 0L,
    val isPublic: Boolean = false,
    val userForAvatar: User? = null
)

data class CompletedTreatmentRecord(
    val treatmentId: String = "",
    val treatmentName: String = "",
    val treatmentType: String = "",
    val description: String = "",
    val startDate: String = "",
    val completedDate: String = "",
    val completedTime: String = "",
    val completedAt: Long = 0L,
    val durationText: String = "",
    val totalSessions: Int = 0,
    val completedSessions: Int = 0,
    val completionPercentage: Int = 100,
    val responsibleProfessional: String = "",
    val completedByUid: String = "",
    val completedByName: String = ""
)

data class Patient(
    val patientId: String = "",
    val nombre: String = "",
    val familyId: String = "",        // ← era familiaId
    val userId: String = "",
    val fechaNacimiento: String = "",
    val sexo: String = "",
    val parentesco: String = "Familiar",
    val parentescoOtro: String = "",
    val telefono: String = "",
    val email: String = "",
    val grupoSanguineo: String = "",
    val alergias: String = "",
    val condicionesMedicas: String = "",
    val observaciones: String = "",
    val archivado: Boolean = false,
    val esPredeterminado: Boolean = false,
    val completedTreatments: List<CompletedTreatmentRecord> = emptyList(),
    val updatedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

data class Medication(
    val medicationId: String = "",
    val patientId: String = "",
    val familyId: String = "",
    val userId: String = "",
    val nombre: String = "",
    val activo: Boolean = true,
    val stockDisponible: Boolean = true,
    val tipo: String = "pastilla",
    val stockCantidad: Double = 0.0,
    val stockMinimo: Double = 5.0,
    val purchaseUnit: String = "",
    val inventoryUnit: String = "",
    val dispenseUnit: String = "",
    val unitsPerPurchase: Double = 1.0,
    // Campos estructurados y adaptativos por presentación (retrocompatibles)
    val concentracion: String = "",
    val viaAdministracion: String = "",
    val dosisPorToma: Double = 0.0,
    val dosisUnidad: String = "",
    val cantidadPorToma: Double = 1.0,
    val frecuencia: String = "",
    val frecuenciaTipo: String = "",
    val intervaloHoras: Int = 0,
    val intervaloDias: Int = 0,
    val diasFrecuencia: List<String> = emptyList(),
    val motivoUso: String = "",
    val restriccionesUso: String = "",
    val instruccionesEspeciales: String = "",
    val sinFrecuenciaPeriodica: Boolean = false,
    // Inventario centralizado (retrocompatible: true por defecto, dedupKey vacío se calcula dinámicamente).
    val trackStock: Boolean = true,
    val dedupKey: String = "",
    // Versión de política de ámbito: 0 = legado/bloqueado en servidor, 2 = editable mientras no exista medication_scope_locks/{id}.
    val scopePolicyVersion: Int = 0,
    val updatedAt: Long = 0L,
    // Soft delete / auditoría (retrocompatible con documentos antiguos)
    val createdAt: Long = 0L,
    val deletedAt: Long? = null,
    val deletedBy: String = ""
)

data class MedicationSchedule(
    val scheduleId: String = "",
    val medicationId: String = "",
    val familyId: String = "",
    val horaProgramada: String = "",
    val ventanaInicio: String = "",
    val ventanaFin: String = "",
    val dosis: Double = 1.0,
    val diasSemana: List<String> = listOf("diario"),
    // Metadatos estructurados de frecuencia (retrocompatibles)
    val frecuenciaTipo: String = "",
    val intervaloDias: Int = 0,
    val fechaInicioFrecuencia: String = "",
    val esSegunNecesidad: Boolean = false,
    val esPuntual: Boolean = false,
    val notasHorario: String = "",
    // Un horario archivado conserva su historial y puede restaurarse.
    val archived: Boolean = false,
    val archivedByMedication: Boolean = false,
    val deletedAt: Long? = null,
    val deletedBy: String = ""
)

data class MedicationLog(
    val logId: String = "",
    val medicationId: String = "",
    val scheduleId: String = "",
    val treatmentId: String = "",
    val familyId: String = "",
    val fecha: String = "",
    val horaProgramada: String = "",
    val ventanaFin: String = "",
    val horaReal: String? = null,
    val estado: String = "pendiente",
    val fueraDeHorario: Boolean = false,
    val userId: String = "",
    val razon: String? = null,
    // Copia histórica del medicamento: sobrevive aunque el medicamento se elimine.
    val medicationName: String = "",
    val medicationType: String = "",
    // Referencia al medicamento del inventario centralizado (`medications/{inventoryItemId}`) afectado por la toma.
    val inventoryItemId: String = "",
    // Cantidad exacta descontada del inventario al marcar esta dosis como TOMADA.
    // null = registro antiguo anterior al guardado atómico (no se restaura stock automáticamente).
    val stockDeducted: Double? = null,
    // Estado explícito de actualización de inventario:
    // "" (pendiente/legado) | "DEDUCTED" | "NOT_UPDATED_PRIVATE_INVENTORY" | "NOT_UPDATED_NO_STOCK" | "NOT_UPDATED_DISABLED"
    val stockUpdateStatus: String = "",
    // Marca UTC exacta de la hora programada (0 = registro legado previo al cierre automático).
    val scheduledAtMillis: Long = 0L,
    // "" | "MANUAL" | "AUTO_24H"
    val missedSource: String = "",
    val autoClosedAtMillis: Long? = null,
    val autoClosedBy: String = "",
    // Trazabilidad obligatoria de la última reversión ejecutada sobre este registro.
    val lastReversalReason: String = "",
    val lastReversalByUid: String = "",
    val lastReversalByName: String = "",
    val lastReversalAtMillis: Long? = null,
    val lastReversalFromState: String = "",
    val lastReversalToState: String = ""
)

data class AuditLog(
    val auditId: String = "",
    val userId: String = "",
    val userName: String = "",
    val familyId: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val entityName: String = "",
    val details: String = "",
    val reason: String = "",
    val beforeState: String = "",
    val afterState: String = "",
    val result: String = "ok",
    val timestamp: Long = System.currentTimeMillis()
)

data class NotificationConfig(
    val medicationId: String = "",
    val minutosAntes: Int = 15,
    val repetirCadaMin: Int = 20,
    val maxRepeticiones: Int = 3
)