package com.feliz.medfamilia.data.repository

import android.util.Log
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.util.DateTimeUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirebaseRepository {

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // ─── AUTH ───────────────────────────────────────────

    fun getCurrentUserId(): String? = auth.currentUser?.uid

    fun isLoggedIn(): Boolean = auth.currentUser != null

    suspend fun signOut() = auth.signOut()

    suspend fun getUserFamilyId(): String {
        val uid = getCurrentUserId() ?: return ""
        return try {
            val doc = db.collection("users").document(uid).get().await()
            doc.toObject(User::class.java)?.familyId ?: ""
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getUserFamilyId failed", e)
            ""
        }
    }

    // ─── FAMILY ─────────────────────────────────────────

    suspend fun getFamily(familyId: String): Family? {
        return try {
            val doc = db.collection("families").document(familyId).get().await()
            doc.toObject(Family::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getFamily failed", e)
            null
        }
    }

    suspend fun saveFamily(family: Family) {
        db.collection("families").document(family.familyId).set(family).await()
    }

    suspend fun getFamilyMembers(familyId: String): List<FamilyMember> {
        return try {
            val result = db.collection("families").document(familyId)
                .collection("members").get().await()
            result.toObjects(FamilyMember::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getFamilyMembers failed", e)
            emptyList()
        }
    }

    suspend fun addFamilyMember(familyId: String, member: FamilyMember) {
        db.collection("families").document(familyId)
            .collection("members").document(member.uid).set(member).await()
    }

    suspend fun removeFamilyMember(familyId: String, uid: String) {
        db.collection("families").document(familyId)
            .collection("members").document(uid).delete().await()
        updateUserFamilyId(uid, "")
    }

    suspend fun leaveFamily(familyId: String) {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        db.collection("families").document(familyId)
            .collection("members").document(uid).delete().await()
        updateUserFamilyId(uid, "")
    }

    suspend fun getMemberRole(familyId: String, uid: String): String {
        return try {
            val doc = db.collection("families").document(familyId)
                .collection("members").document(uid).get().await()
            doc.toObject(FamilyMember::class.java)?.role ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    suspend fun isAdminInFamily(familyId: String, uid: String): Boolean {
        return getMemberRole(familyId, uid) == "admin"
    }

    suspend fun lookupFamilyByInviteCode(code: String): Family? {
        return try {
            val result = db.collection("families")
                .whereEqualTo("inviteCode", code)
                .limit(1)
                .get().await()
            result.toObjects(Family::class.java).firstOrNull()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "lookupFamilyByInviteCode failed", e)
            null
        }
    }

    suspend fun updateInviteCode(familyId: String, newCode: String) {
        db.collection("families").document(familyId)
            .update("inviteCode", newCode).await()
    }

    suspend fun deleteFamily(familyId: String) {
        val currentUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val members = getFamilyMembers(familyId)

        // Convertir tratamientos familiares a personales antes de borrar la familia.
        val treatments = getTreatments(familyId)
        for (t in treatments) {
            db.collection("treatments").document(t.treatmentId)
                .update("familyId", "").await()
        }

        // Limpiar familyId de todos los miembros mientras el admin aun tiene permiso.
        for (member in members) {
            updateUserFamilyId(member.uid, "")
        }

        // Borrar el documento familia mientras el admin aun es miembro.
        db.collection("families").document(familyId).delete().await()

        // Borrar subdocumentos members; el admin actual se borra al final.
        val sortedMembers = members.sortedBy { it.uid == currentUid }
        for (member in sortedMembers) {
            db.collection("families").document(familyId)
                .collection("members").document(member.uid).delete().await()
        }
        // Borrar el documento familia (el admin aún es miembro → isAdmin() pasa)
        db.collection("families").document(familyId).delete().await()

        // Limpiar familyId del usuario actual
        getCurrentUserId()?.let { uid ->
            try { updateUserFamilyId(uid, "") } catch (e: Exception) {
                Log.e("FirebaseRepo", "updateUserFamilyId cleanup failed for $uid", e)
            }
        }

        // Nota: los subdocumentos members quedan huérfanos pero son inocuos
        // porque la familia ya no existe y no se puede acceder a ellos sin el familyId
    }

    suspend fun createFamily(name: String): Family {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val familyId = db.collection("families").document().id
        val inviteCode = UUID.randomUUID().toString().take(6).uppercase()
        val family = Family(familyId = familyId, name = name, createdBy = uid, inviteCode = inviteCode)
        saveFamily(family)
        addFamilyMember(familyId, FamilyMember(uid = uid, role = "admin"))
        updateUserFamilyId(uid, familyId)
        return family
    }

    // ─── USERS ──────────────────────────────────────────

    suspend fun getUser(userId: String): User? {
        return try {
            Log.d("FirebaseRepo", "getUser: $userId")
            val doc = db.collection("users").document(userId).get().await()
            doc.toObject(User::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getUser failed", e)
            null
        }
    }

    suspend fun saveUser(user: User) {
        db.collection("users").document(user.userId).set(user).await()
    }

    suspend fun updateUserFamilyId(userId: String, familyId: String) {
        db.collection("users").document(userId)
            .set(mapOf("familyId" to familyId), SetOptions.merge()).await()
    }

    suspend fun getUserName(userId: String): String {
        return try {
            val doc = db.collection("users").document(userId).get().await()
            if (doc.exists()) {
                val nombre = doc.getString("nombre") ?: ""
                if (nombre.isNotBlank()) nombre
                else {
                    val email = doc.getString("email") ?: ""
                    if (email.isNotBlank()) email
                    else userId.take(8)
                }
            } else {
                userId.take(8)
            }
        } catch (e: Exception) {
            userId.take(8)
        }
    }

    suspend fun getUserNames(userIds: List<String>): Map<String, String> {
        if (userIds.isEmpty()) return emptyMap()
        return try {
            val chunks = userIds.chunked(10)
            val result = mutableMapOf<String, String>()
            for (chunk in chunks) {
                val snapshot = db.collection("users")
                    .whereIn(FieldPath.documentId(), chunk)
                    .get().await()
                for (doc in snapshot.documents) {
                    val uid = doc.id
                    val nombre = doc.getString("nombre") ?: ""
                    result[uid] = when {
                        nombre.isNotBlank() -> nombre
                        else -> {
                            val email = doc.getString("email") ?: ""
                            if (email.isNotBlank()) email else uid.take(8)
                        }
                    }
                }
                for (uid in chunk) {
                    if (uid !in result) result[uid] = uid.take(8)
                }
            }
            result
        } catch (e: Exception) {
            userIds.associateWith { it.take(8) }
        }
    }

    // ─── MEDICATIONS ────────────────────────────────────

    suspend fun getMedications(patientId: String, familyId: String): List<Medication> {
        return try {
            Log.d("FirebaseRepo", "getMedications: $patientId familyId=$familyId")
            val result = db.collection("medications")
                .whereEqualTo("patientId", patientId)
                .whereEqualTo("familyId", familyId)
                .whereEqualTo("activo", true)
                .get().await()
            result.toObjects(Medication::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getMedications failed", e)
            emptyList()
        }
    }

    suspend fun getAllMedications(patientId: String): List<Medication> {
        return try {
            val result = db.collection("medications")
                .whereEqualTo("patientId", patientId)
                .whereEqualTo("activo", true)
                .get().await()
            result.toObjects(Medication::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllMedications failed", e)
            emptyList()
        }
    }

    suspend fun saveMedication(medication: Medication) {
        db.collection("medications")
            .document(medication.medicationId)
            .set(medication).await()
    }

    suspend fun deleteMedication(medicationId: String) {
        Log.d("FirebaseRepo", "deleteMedication: $medicationId")
        try {
            db.collection("medications").document(medicationId).delete().await()
            val schedules = getSchedules(medicationId)
            schedules.forEach { schedule ->
                db.collection("medication_schedule").document(schedule.scheduleId).delete().await()
            }
            val logs = db.collection("medication_log")
                .whereEqualTo("medicationId", medicationId)
                .get().await()
            logs.forEach { doc ->
                db.collection("medication_log").document(doc.id).delete().await()
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteMedication failed", e)
        }
    }

    // ─── SCHEDULES ──────────────────────────────────────

    suspend fun getSchedules(medicationId: String, familyId: String? = null): List<MedicationSchedule> {
        return try {
            var query = db.collection("medication_schedule")
                .whereEqualTo("medicationId", medicationId)
            if (familyId != null) {
                query = query.whereEqualTo("familyId", familyId)
            }
            val result = query.get().await()
            result.toObjects(MedicationSchedule::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getSchedules failed", e)
            emptyList()
        }
    }

    suspend fun getSchedulesForMedications(medicationIds: List<String>): Map<String, List<MedicationSchedule>> {
        if (medicationIds.isEmpty()) return emptyMap()
        return try {
            val result = mutableMapOf<String, List<MedicationSchedule>>()
            medicationIds.chunked(30).forEach { chunk ->
                val query = db.collection("medication_schedule")
                    .whereIn("medicationId", chunk)
                    .get().await()
                val schedules = query.toObjects(MedicationSchedule::class.java)
                schedules.groupBy { it.medicationId }.forEach { (medId, list) ->
                    result[medId] = list
                }
            }
            result
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getSchedulesForMedications failed", e)
            emptyMap()
        }
    }

    suspend fun saveSchedule(schedule: MedicationSchedule) {
        db.collection("medication_schedule")
            .document(schedule.scheduleId)
            .set(schedule).await()
    }

    suspend fun deleteSchedule(scheduleId: String) {
        try {
            db.collection("medication_schedule").document(scheduleId).delete().await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteSchedule failed", e)
        }
    }

    suspend fun updateMedication(medicationId: String, nombre: String, tipo: String, stockCantidad: Double) {
        db.collection("medications").document(medicationId).update(
            mapOf(
                "nombre" to nombre.trim(),
                "tipo" to tipo,
                "stockCantidad" to stockCantidad
            )
        ).await()
    }

    suspend fun updateSchedule(scheduleId: String, dosis: Double, horaProgramada: String, ventanaFin: String, diasSemana: List<String>) {
        db.collection("medication_schedule").document(scheduleId).update(
            mapOf(
                "dosis" to dosis,
                "horaProgramada" to horaProgramada,
                "ventanaFin" to ventanaFin,
                "diasSemana" to diasSemana
            )
        ).await()
    }

    suspend fun getScheduleById(scheduleId: String): MedicationSchedule? {
        return try {
            val doc = db.collection("medication_schedule").document(scheduleId).get().await()
            doc.toObject(MedicationSchedule::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getScheduleById failed", e)
            null
        }
    }

    // ─── LOGS ───────────────────────────────────────────

    suspend fun getLogsForDate(fecha: String, patientId: String, familyId: String = ""): List<MedicationLog> {
        return try {
            val medications = getMedications(patientId, familyId)
            val medicationIds = medications.map { it.medicationId }
            if (medicationIds.isEmpty()) return emptyList()

            var query = db.collection("medication_log")
                .whereEqualTo("fecha", fecha)
            if (medicationIds.size <= 30) {
                query = query.whereIn("medicationId", medicationIds)
            }
            if (familyId.isNotBlank()) {
                query = query.whereEqualTo("familyId", familyId)
            }
            val result = query.get().await()
            result.toObjects(MedicationLog::class.java)
                .filter { it.medicationId in medicationIds }
                .sortedBy { it.horaProgramada }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getOrCreateDailyLogs(patientId: String, familyId: String = ""): List<MedicationLog> {
        val today = DateTimeUtils.getTodayString()
        Log.d("FirebaseRepo", "getOrCreateDailyLogs: $patientId, date: $today")
        val medications = getMedications(patientId, familyId)
        if (medications.isEmpty()) return emptyList()

        val medicationIds = medications.map { it.medicationId }
        val uid = getCurrentUserId() ?: throw Exception("No autenticado")

        var query = db.collection("medication_log")
            .whereEqualTo("fecha", today)
            .whereEqualTo("familyId", familyId)
        if (medicationIds.size <= 30) {
            query = query.whereIn("medicationId", medicationIds)
        }
        if (familyId.isBlank()) {
            query = query.whereEqualTo("userId", uid)  // ← FIX: requerido por reglas Firestore
        }

        val existingLogs = try {
            val result = query.get().await()
            result.toObjects(MedicationLog::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getOrCreateDailyLogs query failed, propagating error to prevent log override", e)
            throw e
        }

        val existingMedicationIds = existingLogs.map { it.medicationId }.toSet()
        val newLogs = mutableListOf<MedicationLog>()

        val medsNeedingSchedules = medications.filter { it.medicationId !in existingMedicationIds && it.stockDisponible }
        val medIdsForSchedules = medsNeedingSchedules.map { it.medicationId }
        val allSchedules = getSchedulesForMedications(medIdsForSchedules)

        for (medication in medsNeedingSchedules) {
            val schedules = allSchedules[medication.medicationId] ?: emptyList()
            for (schedule in schedules) {
                if (!DateTimeUtils.isTodayScheduled(schedule.diasSemana)) continue
                val logId = "${medication.medicationId}_${schedule.scheduleId}_$today"
                val log = MedicationLog(
                    logId = logId,
                    medicationId = medication.medicationId,
                    scheduleId = schedule.scheduleId,
                    familyId = familyId,
                    userId = uid,
                    fecha = today,
                    horaProgramada = schedule.horaProgramada,
                    ventanaFin = schedule.ventanaFin,
                    estado = "pendiente"
                )
                newLogs.add(log)
            }
        }

        if (newLogs.isNotEmpty()) {
            saveLogs(newLogs)
        }

        return (existingLogs + newLogs)
            .filter { it.medicationId in medicationIds }
            .sortedBy { it.horaProgramada }
    }

    suspend fun saveLog(log: MedicationLog) {
        db.collection("medication_log")
            .document(log.logId)
            .set(log).await()
    }

    suspend fun saveLogs(logs: List<MedicationLog>) {
        if (logs.isEmpty()) return
        for (chunk in logs.chunked(20)) {
            val batch = db.batch()
            for (log in chunk) {
                val ref = db.collection("medication_log").document(log.logId)
                batch.set(ref, log)
            }
            batch.commit().await()
        }
    }

    suspend fun markAsTaken(logId: String, horaReal: String, userId: String, fueraDeHorario: Boolean) {
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "tomado",
                "horaReal" to horaReal,
                "userId" to userId,
                "fueraDeHorario" to fueraDeHorario
            )
        ).await()
    }

    suspend fun resetLog(logId: String) {
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "pendiente",
                "horaReal" to null,
                "fueraDeHorario" to false,
                "razon" to null
            )
        ).await()
    }

    suspend fun updateLogRazon(logId: String, razon: String) {
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "olvidado",
                "razon" to razon
            )
        ).await()
    }

    suspend fun getLogById(logId: String): MedicationLog? {
        return try {
            Log.d("FirebaseRepo", "getLogById: $logId")
            val doc = db.collection("medication_log").document(logId).get().await()
            doc.toObject(MedicationLog::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getLogById failed", e)
            null
        }
    }

    // ─── PATIENTS ───────────────────────────────────────

    suspend fun getPatients(familiaId: String): List<Patient> {
        return try {
            val result = db.collection("patients")
                .whereEqualTo("familyId", familiaId)
                .get().await()
            result.toObjects(Patient::class.java)
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun savePatient(patient: Patient) {
        db.collection("patients").document(patient.patientId).set(patient).await()
    }

    // ─── STOCK (legacy) ─────────────────────────────────

    suspend fun updateStock(medicationId: String, disponible: Boolean) {
        db.collection("medications").document(medicationId).update(
            mapOf("stockDisponible" to disponible)
        ).await()
    }

    suspend fun updateStockCantidad(medicationId: String, cantidad: Double) {
        db.collection("medications").document(medicationId).update(
            mapOf("stockCantidad" to cantidad)
        ).await()
    }

    // ─── TREATMENTS ─────────────────────────────────────

    suspend fun getPersonalTreatments(uid: String): List<Treatment> {
        return try {
            val result = db.collection("treatments")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await()
            result.toObjects(Treatment::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getPersonalTreatments failed", e)
            emptyList()
        }
    }

    suspend fun getTreatments(familyId: String = ""): List<Treatment> {
        val uid = getCurrentUserId() ?: return emptyList()  // ← AÑADIR
        return try {
            val query = if (familyId.isNotBlank()) {
                db.collection("treatments").whereEqualTo("familyId", familyId)
            } else {
                db.collection("treatments")
                    .whereEqualTo("userId", uid)    // ← AÑADIR
                    .whereEqualTo("familyId", "")  // ← AÑADIR
            }
            val result = query.get().await()
            result.toObjects(Treatment::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getTreatments failed", e)
            emptyList()
        }
    }

    suspend fun getAllTreatments(): List<Treatment> {
        val uid = getCurrentUserId() ?: return emptyList()  // ← AÑADIR
        return try {
            val result = db.collection("treatments")
                .whereEqualTo("userId", uid)  // ← AÑADIR
                .get().await()
            result.toObjects(Treatment::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllTreatments failed", e)
            emptyList()
        }
    }

    suspend fun getTreatment(treatmentId: String): Treatment? {
        return try {
            val doc = db.collection("treatments").document(treatmentId).get().await()
            doc.toObject(Treatment::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getTreatment failed", e)
            null
        }
    }

    suspend fun saveTreatment(treatment: Treatment) {
        db.collection("treatments")
            .document(treatment.treatmentId)
            .set(treatment).await()
    }

    suspend fun deleteTreatment(treatmentId: String) {
        try {
            db.collection("treatments").document(treatmentId).delete().await()
            val meds = getTreatmentMedications(treatmentId)
            meds.forEach { med -> deleteTreatmentMedication(med.medicationId) }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteTreatment failed", e)
        }
    }

    // ─── TREATMENT MEDICATIONS ──────────────────────────

    suspend fun getTreatmentMedications(treatmentId: String): List<TreatmentMedication> {
        return try {
            val result = db.collection("treatment_medications")
                .whereEqualTo("treatmentId", treatmentId)
                .get().await()
            result.toObjects(TreatmentMedication::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getTreatmentMedications failed", e)
            emptyList()
        }
    }

    suspend fun saveTreatmentMedication(medication: TreatmentMedication) {
        db.collection("treatment_medications")
            .document(medication.medicationId)
            .set(medication, SetOptions.merge()).await()
    }

    suspend fun deleteTreatmentMedication(medicationId: String, familyId: String? = null) {
        try {
            db.collection("treatment_medications").document(medicationId).delete().await()
            val schedules = getSchedules(medicationId, familyId)
            schedules.forEach { s -> deleteSchedule(s.scheduleId) }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteTreatmentMedication failed", e)
        }
    }

    suspend fun updateTreatmentMedication(
        medicationId: String,
        nombre: String,
        tipo: String,
        stockActual: Double,
        stockMinimo: Double
    ) {
        db.collection("treatment_medications").document(medicationId).update(
            mapOf(
                "nombre" to nombre.trim(),
                "tipo" to tipo,
                "stockActual" to stockActual,
                "stockMinimo" to stockMinimo
            )
        ).await()
    }

    suspend fun updateTreatmentMedicationStock(medicationId: String, stockActual: Double) {
        try {
            db.collection("treatment_medications").document(medicationId).update(
                mapOf("stockActual" to stockActual)
            ).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateTreatmentMedicationStock failed", e)
        }
    }

    suspend fun updateTreatmentMedicationFamilyId(medicationId: String, familyId: String) {
        try {
            db.collection("treatment_medications").document(medicationId)
                .update("familyId", familyId).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateTreatmentMedicationFamilyId failed", e)
        }
    }

    suspend fun updateTreatmentFamilyId(treatmentId: String, familyId: String) {
        try {
            db.collection("treatments").document(treatmentId)
                .update("familyId", familyId).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateTreatmentFamilyId failed", e)
        }
    }

    // ─── TREATMENT LOGS ─────────────────────────────────

    suspend fun getOrCreateDailyTreatmentLogs(treatmentId: String, familyId: String = ""): List<MedicationLog> {
        val today = DateTimeUtils.getTodayString()
        val medications = getTreatmentMedications(treatmentId)
        if (medications.isEmpty()) return emptyList()

        val medicationIds = medications.map { it.medicationId }
        val uid = getCurrentUserId() ?: throw Exception("No autenticado")

        val existingLogs = try {
            var query = db.collection("medication_log")
                .whereEqualTo("fecha", today)
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", familyId)
            if (familyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)  // ← AÑADIR
            }
            query.get().await().toObjects(MedicationLog::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getOrCreateDailyTreatmentLogs query failed", e)
            emptyList()
        }

        val existingMedIds = existingLogs.map { it.medicationId }.toSet()
        val newLogs = mutableListOf<MedicationLog>()

        val medsNeedingSchedules = medications.filter { it.medicationId !in existingMedIds }
        val medIdsForSchedules = medsNeedingSchedules.map { it.medicationId }
        val allSchedules = getSchedulesForMedications(medIdsForSchedules)

        for (med in medsNeedingSchedules) {
            val schedules = allSchedules[med.medicationId] ?: emptyList()
            for (schedule in schedules) {
                if (!DateTimeUtils.isTodayScheduled(schedule.diasSemana)) continue
                val logId = "${med.medicationId}_${schedule.scheduleId}_$today"
                val log = MedicationLog(
                    logId = logId,
                    medicationId = med.medicationId,
                    scheduleId = schedule.scheduleId,
                    treatmentId = treatmentId,
                    familyId = familyId,
                    userId = uid,
                    fecha = today,
                    horaProgramada = schedule.horaProgramada,
                    ventanaFin = schedule.ventanaFin,
                    estado = "pendiente"
                )
                newLogs.add(log)
            }
        }

        if (newLogs.isNotEmpty()) {
            saveLogs(newLogs)
        }

        return (existingLogs + newLogs).sortedBy { it.horaProgramada }
    }

    suspend fun getTreatmentLogsForDate(
        treatmentId: String, fecha: String, familyId: String = ""
    ): List<MedicationLog> {
        return try {
            val uid = getCurrentUserId() ?: return emptyList()  // ← AÑADIR
            var query = db.collection("medication_log")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("fecha", fecha)
                .whereEqualTo("familyId", familyId)
            if (familyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)  // ← AÑADIR
            }
            query.get().await()
                .toObjects(MedicationLog::class.java).sortedBy { it.horaProgramada }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getTreatmentLogsForDateRange(
        treatmentId: String, startDate: String, endDate: String, familyId: String = ""
    ): List<MedicationLog> {
        return try {
            val uid = getCurrentUserId() ?: return emptyList()  // ← AÑADIR
            var query = db.collection("medication_log")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", familyId)
                .whereGreaterThanOrEqualTo("fecha", startDate)
                .whereLessThanOrEqualTo("fecha", endDate)
            if (familyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)  // ← AÑADIR
            }
            query.get().await()
                .toObjects(MedicationLog::class.java)
                .sortedBy { "${it.fecha} ${it.horaProgramada}" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ─── STOCK MOVEMENTS ────────────────────────────────

    suspend fun addStockMovement(movement: StockMovement) {
        db.collection("stock_movements")
            .document(movement.movementId)
            .set(movement).await()
    }

    suspend fun getStockMovements(treatmentId: String): List<StockMovement> {
        return try {
            val result = db.collection("stock_movements")
                .whereEqualTo("treatmentId", treatmentId)
                .get().await()
            val movements = result.toObjects(StockMovement::class.java)
            movements.sortedByDescending { "${it.fecha} ${it.hora}" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ─── NOTIFICATIONS ────────────────────────────────

    suspend fun getUserNotifications(userId: String, familyId: String = ""): List<AppNotification> {
        return try {
            // Query without orderBy to avoid requiring composite indexes
            val personal = db.collection("notifications")
                .whereEqualTo("userId", userId)
                .limit(200)
                .get().await()
                .toObjects(AppNotification::class.java)
            if (familyId.isNotBlank()) {
                val familyNotifs = db.collection("notifications")
                    .whereEqualTo("familyId", familyId)
                    .limit(200)
                    .get().await()
                    .toObjects(AppNotification::class.java)
                val seen = personal.map { it.id }.toSet()
                return (personal + familyNotifs.filter { it.id !in seen })
                    .sortedByDescending { "${it.fecha} ${it.hora}" }
            }
            personal.sortedByDescending { "${it.fecha} ${it.hora}" }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getUserNotifications failed", e)
            emptyList()
        }
    }

    suspend fun saveNotification(notification: AppNotification) {
        try {
            db.collection("notifications")
                .document(notification.id)
                .set(notification).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveNotification failed", e)
        }
    }

    suspend fun markNotificationAsRead(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId)
                .update("leido", true).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "markNotificationAsRead failed", e)
        }
    }

    suspend fun deleteNotification(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId).delete().await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteNotification failed", e)
        }
    }


}
