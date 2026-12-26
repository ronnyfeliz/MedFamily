package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Medication
import com.feliz.medfamilia.data.model.MedicationSchedule
import com.feliz.medfamilia.data.model.Treatment
import com.feliz.medfamilia.data.model.TreatmentMedication

/**
 * Reglas únicas de visibilidad para registros operativos.
 * Un registro archivado nunca aparece en listas activas, pero sigue existiendo
 * para historiales, reportes, reversiones y auditoría.
 */
object RecordVisibility {

    fun isActive(medication: Medication): Boolean =
        medication.activo && medication.deletedAt == null

    fun isActive(treatment: Treatment): Boolean =
        !treatment.archived && treatment.deletedAt == null

    fun isActive(treatmentMedication: TreatmentMedication): Boolean =
        !treatmentMedication.archived && treatmentMedication.deletedAt == null

    fun isActive(schedule: MedicationSchedule): Boolean =
        !schedule.archived && schedule.deletedAt == null

    fun activeTreatments(treatments: List<Treatment>): List<Treatment> =
        treatments.filter { isActive(it) }

    fun archivedTreatments(treatments: List<Treatment>): List<Treatment> =
        treatments.filter { !isActive(it) }

    fun activeTreatmentMedications(medications: List<TreatmentMedication>): List<TreatmentMedication> =
        medications.filter { isActive(it) }

    fun archivedTreatmentMedications(medications: List<TreatmentMedication>): List<TreatmentMedication> =
        medications.filter { !isActive(it) }
}
