package com.feliz.medfamilia.data.model

data class Family(
    val familyId: String = "",
    val name: String = "",
    val createdBy: String = "",
    val inviteCode: String = ""
)

data class FamilyMember(
    val uid: String = "",
    val role: String = "cuidador"
)

data class Treatment(
    val treatmentId: String = "",
    val familyId: String = "",
    val userId: String = "",
    val patientName: String = "",
    val nombre: String = "",
    val fechaInicio: String = "",
    val fechaFin: String = "",
    val estado: String = "Activo",
    val notas: String = ""
)

data class TreatmentMedication(
    val medicationId: String = "",
    val familyId: String = "",
    val treatmentId: String = "",
    val nombre: String = "",
    val tipo: String = "pastilla",
    val dosis: Double = 0.0,
    val frecuencia: String = "",
    val cantidadPorToma: Double = 1.0,
    val stockInicial: Double = 0.0,
    val stockActual: Double = 0.0,
    val stockMinimo: Double = 5.0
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
    val logId: String = ""
)
