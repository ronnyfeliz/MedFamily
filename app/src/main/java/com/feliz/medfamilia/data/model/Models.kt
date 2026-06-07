package com.feliz.medfamilia.data.model

data class User(
    val userId: String = "",
    val nombre: String = "",
    val rol: String = "cuidador",
    val familyId: String = "",
    val email: String = ""
)

data class Patient(
    val patientId: String = "",
    val nombre: String = "",
    val familyId: String = ""        // ← era familiaId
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
    val stockCantidad: Double = 0.0
)

data class MedicationSchedule(
    val scheduleId: String = "",
    val medicationId: String = "",
    val familyId: String = "",
    val horaProgramada: String = "",
    val ventanaInicio: String = "",
    val ventanaFin: String = "",
    val dosis: Double = 1.0,
    val diasSemana: List<String> = listOf("diario")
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
    val razon: String? = null
)

data class NotificationConfig(
    val medicationId: String = "",
    val minutosAntes: Int = 15,
    val repetirCadaMin: Int = 20,
    val maxRepeticiones: Int = 3
)