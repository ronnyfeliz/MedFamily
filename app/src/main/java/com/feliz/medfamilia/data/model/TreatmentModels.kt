package com.feliz.medfamilia.data.model

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class Family(
    val familyId: String = "",
    // Identificador público único e irrepetible (nunca usa el ID interno como código de invitación).
    val publicId: String = "",
    val name: String = "",
    val description: String = "",
    // Personalización visual de la familia (retrocompatible: vacío = iniciales deterministas).
    val avatarMode: String = "INITIALS",
    val avatarUrl: String = "",
    val avatarStyle: String = "",
    val avatarSeed: String = "",
    val avatarColorHex: String = "",
    val createdBy: String = "",
    // Propietario administrativo actual. Puede cambiar por sucesion.
    val ownerId: String = "",
    val inviteCode: String = "",
    val inviteToken: String = "",
    val inviteLink: String = "",
    val inviteExpiresAt: Long? = null,
    val inviteRevoked: Boolean = false,
    val maxMembers: Int = 10,
    val activeMemberCount: Int = 1,
    val requireJoinApproval: Boolean = false,
    val requireTreatmentShareApproval: Boolean = false,
    val allowSelfTreatmentShareApproval: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    // El chat familiar comparte exactamente la misma jerarquia administrativa.
    val chatOwnerId: String = "",
    val chatActive: Boolean = true,
    // Eliminacion logica: la familia deja de estar activa pero no se destruye.
    val deleted: Boolean = false,
    val deletionReason: String = "",
    val deletedAt: Long? = null,
    val deletedBy: String = ""
)

data class FamilyMember(
    val uid: String = "",
    val role: String = "cuidador",
    val name: String = "",
    // Antiguedad dentro de la familia (epoch millis). Los documentos antiguos
    // sin este campo se consideran fundadores a efectos de sucesion.
    val joinedAt: Long = 0L,
    val addedBy: String = "",
    val inviteId: String = "",
    // Perfil y permisos granulares por familia (retrocompatible: null = derivar por role).
    val permissionProfile: String = "",
    val permissions: FamilyPermissions? = null,
    val permissionsSuspended: Boolean = false,
    val suspendedUntil: Long? = null,
    val suspendedReason: String = "",
    val suspendedByUid: String = "",
    val suspendedAt: Long? = null,
    val permissionsUpdatedAt: Long = 0L,
    val permissionsUpdatedBy: String = ""
)

data class Treatment(
    val treatmentId: String = "",
    val familyId: String = "",
    val userId: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val tipoTratamiento: String = "Dosis fija",
    val nombre: String = "",
    val description: String = "",
    val assignedMemberUids: List<String> = emptyList(),
    val assignedMemberNames: List<String> = emptyList(),
    val fechaInicio: String = "",
    val fechaFin: String = "",
    val estado: String = "Activo",
    val notas: String = "",
    // Autoria y propiedad (retrocompatible con documentos antiguos).
    val createdBy: String = "",
    val ownerId: String = "",
    // Suspension temporal o indefinida.
    val suspendedFrom: String = "",
    val suspendedUntil: String = "",
    val suspendedIndefinite: Boolean = false,
    val suspendReason: String = "",
    val suspensions: List<TreatmentSuspension> = emptyList(),
    // Reapertura autorizada / metadatos de finalización y completado al 100%.
    val finalizedAt: String = "",
    val finalizedBy: String = "",
    val finalizationReason: String = "",
    val reopenedAt: String = "",
    val reopenedBy: String = "",
    val responsibleProfessional: String = "",
    val professionalIds: List<String> = emptyList(),
    val primaryProfessionalId: String = "",
    val primaryProfessionalManuallySet: Boolean = false,
    val professionalAssignments: List<TreatmentProfessionalAssignment> = emptyList(),
    val completedAt: Long = 0L,
    val completedDate: String = "",
    val completedTime: String = "",
    val completedByUid: String = "",
    val completedByName: String = "",
    val completionTotalSessions: Int = 0,
    val completionCompletedSessions: Int = 0,
    val completionPercentage: Int = 0,
    val completionDurationText: String = "",
    val completionRecorded: Boolean = false,
    // Soft delete / auditoria (retrocompatible)
    val archived: Boolean = false,
    // Estado previo al archivo, para no convertir un tratamiento finalizado en activo al restaurar.
    val archivedFromEstado: String = "",
    val createdAt: Long = 0L,
    val deletedAt: Long? = null,
    val deletedBy: String = "",
    val approvedShareRequestId: String = ""
)

data class TreatmentSuspension(
    val fromDate: String = "",
    val toDate: String = "",
    val indefinite: Boolean = false,
    val reason: String = ""
)

data class TreatmentProfessionalAssignment(
    val assignmentId: String = "",
    val doctorId: String = "",
    val displayName: String = "",
    val specialty: String = "",
    val role: String = "COLLABORATOR", // "RESPONSIBLE" | "COLLABORATOR"
    val active: Boolean = true,
    // Fecha original de asociación al tratamiento (se preserva al cambiar de rol para calcular antigüedad).
    val associatedAt: Long = 0L,
    val startedAt: Long = 0L,
    val endedAt: Long? = null,
    val assignedByUid: String = "",
    val assignedByName: String = "",
    val endedByUid: String = "",
    val endedByName: String = "",
    val reason: String = ""
)

data class TreatmentMedication(
    val medicationId: String = "",
    // Enlace al medicamento único en la colección centralizada `medications/{inventoryItemId}`.
    // Vacío únicamente en registros legados previos a la migración centralizada.
    val inventoryItemId: String = "",
    val familyId: String = "",
    val treatmentId: String = "",
    val nombre: String = "",
    val tipo: String = "pastilla",
    val dosis: Double = 0.0,
    val frecuencia: String = "",
    val cantidadPorToma: Double = 1.0,
    val stockInicial: Double = 0.0,
    val stockActual: Double = 0.0,
    val stockMinimo: Double = 5.0,
    val purchaseUnit: String = "",
    val inventoryUnit: String = "",
    val dispenseUnit: String = "",
    val unitsPerPurchase: Double = 1.0,
    // Campos estructurados y adaptativos por presentación (retrocompatibles)
    val concentracion: String = "",
    val viaAdministracion: String = "",
    val dosisUnidad: String = "",
    val frecuenciaTipo: String = "",
    val intervaloHoras: Int = 0,
    val intervaloDias: Int = 0,
    val diasFrecuencia: List<String> = emptyList(),
    val motivoUso: String = "",
    val restriccionesUso: String = "",
    val instruccionesEspeciales: String = "",
    val sinFrecuenciaPeriodica: Boolean = false,
    // Soft delete / auditoría (retrocompatible)
    val archived: Boolean = false,
    val archivedByTreatment: Boolean = false,
    val createdAt: Long = 0L,
    val deletedAt: Long? = null,
    val deletedBy: String = "",
    val approvedShareRequestId: String = "",
    val userId: String = ""
)

data class StockMovement(
    val movementId: String = "",
    val familyId: String = "",
    val treatmentId: String = "",
    val medicationId: String = "",
    val medicationName: String = "",
    val fecha: String = "",
    val hora: String = "",
    val accion: String = "",
    val cantidadModificada: Double = 0.0,
    val usuarioResponsable: String = "",
    val estadoAnterior: String = "",
    val estadoNuevo: String = "",
    val logId: String = "",
    val userId: String = "",
    val tipoMovimiento: String = "",
    val observaciones: String = "",
    val timestampMillis: Long = 0L,
    // Extensiones retrocompatibles para insumos médicos y Deshacer atómico
    val itemType: String = "MEDICATION",       // MEDICATION | SUPPLY
    val supplyId: String = "",
    val unit: String = "",
    val stockBefore: Double? = null,
    val stockAfter: Double? = null,
    val undone: Boolean = false,
    val undoneAt: Long = 0L,
    val undoneByUid: String = "",
    val undoneByName: String = "",
    val revertsMovementId: String = "",
    @ServerTimestamp
    val createdAtServer: Date? = null
)

enum class MedicationShareAction {
    KEEP_COMPATIBLE,
    LINK_EXISTING,
    CREATE_FAMILY_COPY
}

/**
 * Decisión explícita por medicamento al compartir un tratamiento personal con una familia.
 * Nunca incluye el stock personal (`stockCantidad`), preservando su privacidad.
 */
data class MedicationSharePlanItem(
    val treatmentMedicationId: String = "",
    val medicationName: String = "",
    val medicationType: String = "pastilla",
    val concentracion: String = "",
    val viaAdministracion: String = "",
    val dosisUnidad: String = "",
    val dispenseUnit: String = "",
    val inventoryUnit: String = "",
    val purchaseUnit: String = "",
    val unitsPerPurchase: Double = 1.0,
    val stockMinimo: Double = 5.0,
    val dosisPorToma: Double = 0.0,
    val cantidadPorToma: Double = 1.0,
    val instruccionesEspeciales: String = "",
    val sourceInventoryItemId: String = "",
    val sourceFamilyId: String = "",
    val action: String = MedicationShareAction.LINK_EXISTING.name,
    val targetInventoryItemId: String = "",
    val targetInventoryName: String = "",
    val scheduleIds: List<String> = emptyList(),
    val pendingLogIds: List<String> = emptyList()
)

data class TreatmentShareRequest(
    val requestId: String = "",
    val treatmentId: String = "",
    val treatmentName: String = "",
    val treatmentDescription: String = "",
    val treatmentType: String = "",
    val sourceFamilyId: String = "",
    val targetFamilyId: String = "",
    val targetFamilyName: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val patientId: String = "",
    val patientName: String = "",
    val treatmentStartDate: String = "",
    val treatmentEndDate: String = "",
    val treatmentEstado: String = "Activo",
    val responsibleProfessional: String = "",
    val medicationSummaries: List<String> = emptyList(),
    val medicationSharePlan: List<MedicationSharePlanItem> = emptyList(),
    val archivedTreatmentMedicationIds: List<String> = emptyList(),
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED, CANCELLED
    val incorporationMode: String = "APPROVAL",
    val note: String = "",
    val rejectionReason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewedAt: Long? = null,
    val cancelledByUid: String = "",
    val cancelledByName: String = "",
    val cancelledAt: Long? = null
)
