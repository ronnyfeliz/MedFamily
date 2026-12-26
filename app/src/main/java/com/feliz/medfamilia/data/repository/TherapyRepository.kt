package com.feliz.medfamilia.data.repository

import android.util.Log
import com.feliz.medfamilia.data.model.AppNotification
import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyCostMode
import com.feliz.medfamilia.data.model.TherapyPayment
import com.feliz.medfamilia.data.model.TherapySession
import com.feliz.medfamilia.data.model.TherapySessionReversion
import com.feliz.medfamilia.data.model.TherapySessionStatus
import com.feliz.medfamilia.data.model.TherapyShareRequest
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.TherapyEngine
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.util.UUID

class TherapyRepository(
    val coreRepository: FirebaseRepository = FirebaseRepository()
) {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    private fun currentUid(): String? = auth.currentUser?.uid

    private suspend fun fetchAllPaged(
        baseQuery: Query,
        pageSize: Long = 500L,
        onBatchFetched: (Int) -> Unit = {}
    ): List<DocumentSnapshot> {
        val docs = mutableListOf<DocumentSnapshot>()
        val seen = mutableSetOf<String>()
        var lastDoc: DocumentSnapshot? = null
        while (true) {
            val paged = if (lastDoc != null) baseQuery.startAfter(lastDoc).limit(pageSize) else baseQuery.limit(pageSize)
            val snap = paged.get().await()
            if (snap.isEmpty) break
            var added = 0
            for (d in snap.documents) {
                if (seen.add(d.id)) {
                    docs += d
                    added++
                }
            }
            onBatchFetched(docs.size)
            lastDoc = snap.documents.lastOrNull()
            if (snap.documents.size < pageSize || added == 0) break
        }
        return docs
    }

    private suspend fun requirePermission(
        familyId: String,
        actionLabel: String,
        predicate: (FamilyPermissions) -> Boolean
    ): EffectiveFamilyPermissionContext {
        val uid = currentUid() ?: throw SecurityException("Usuario no autenticado.")
        if (familyId.isBlank()) {
            return EffectiveFamilyPermissionContext(
                familyId = "",
                uid = uid,
                profile = FamilyPermissionProfile.PRIMARY_ADMIN,
                effectiveRole = FamilyGovernancePolicy.ROLE_ADMIN,
                permissions = FamilyPermissions.fullPersonal(),
                isPrimaryAdmin = true
            )
        }
        val ctx = coreRepository.getEffectiveFamilyPermissions(familyId, uid)
        if (!ctx.isPrimaryAdmin && (ctx.isSuspended || !predicate(ctx.permissions))) {
            throw SecurityException("Sin permiso familiar para $actionLabel.")
        }
        return ctx
    }

    private suspend fun notifyTherapyParticipants(
        therapy: Therapy,
        message: String,
        type: String,
        sessionId: String = "",
        requiresCostView: Boolean = false
    ) {
        val uid = currentUid() ?: return
        val targetRoute = "therapy_detail/${therapy.therapyId}"
        val nowMillis = System.currentTimeMillis()
        val today = DateTimeUtils.getTodayString()
        val nowTime = DateTimeUtils.getCurrentTimeString()

        if (therapy.familyId.isBlank()) {
            val ownerUid = therapy.ownerId.ifBlank { therapy.createdBy.ifBlank { therapy.userId } }.ifBlank { uid }
            val notif = AppNotification(
                id = UUID.randomUUID().toString(),
                userId = ownerUid,
                familyId = "",
                therapyId = therapy.therapyId,
                sessionId = sessionId,
                patientId = therapy.patientId,
                type = type,
                targetRoute = targetRoute,
                mensaje = message,
                fecha = today,
                hora = nowTime,
                leido = false,
                createdAt = nowMillis
            )
            runCatching { coreRepository.saveNotification(notif) }
            return
        }

        val familyIdsToNotify = (listOf(therapy.familyId) + therapy.sharedWithFamilyIds).distinct().filter { it.isNotBlank() }
        for (fid in familyIdsToNotify) {
            val fam = runCatching { coreRepository.getFamily(fid) }.getOrNull() ?: continue
            val members = runCatching { coreRepository.getFamilyMembers(fid) }.getOrDefault(emptyList())
            val recipients = FamilyPermissionsPolicy.filterAuthorizedTherapyRecipients(
                family = fam,
                members = members,
                therapy = therapy,
                actorUid = uid,
                requiresCostView = requiresCostView
            )
            recipients.forEach { m ->
                val notif = AppNotification(
                    id = UUID.randomUUID().toString(),
                    userId = m.uid,
                    familyId = fid,
                    therapyId = therapy.therapyId,
                    sessionId = sessionId,
                    patientId = therapy.patientId,
                    type = type,
                    targetRoute = targetRoute,
                    mensaje = message,
                    fecha = today,
                    hora = nowTime,
                    leido = false,
                    createdAt = nowMillis
                )
                runCatching { coreRepository.saveNotification(notif) }
            }
        }
    }

    suspend fun getAccessibleTherapies(includeArchived: Boolean = false): List<Therapy> {
        val uid = currentUid() ?: return emptyList()
        val collected = mutableListOf<Therapy>()
        try {
            val personalSnap = db.collection("therapies")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await()
            collected += personalSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }

            val permsMap = coreRepository.getAllMyFamilyPermissions()
            for ((fid, ctx) in permsMap) {
                val canView = ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyView)
                if (!canView) continue
                val famSnap = db.collection("therapies")
                    .whereEqualTo("familyId", fid)
                    .get().await()
                collected += famSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }

                val sharedSnap = db.collection("therapies")
                    .whereArrayContains("sharedWithFamilyIds", fid)
                    .get().await()
                collected += sharedSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }
            }
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getAccessibleTherapies failed", e)
        }
        return collected
            .filter { it.deletedAt == null && (includeArchived || !it.archived) }
            .distinctBy { it.therapyId }
            .sortedByDescending { it.updatedAt }
    }

    suspend fun getTherapy(therapyId: String): Therapy? {
        if (therapyId.isBlank()) return null
        return try {
            val doc = db.collection("therapies").document(therapyId).get().await()
            doc.toObject(Therapy::class.java)?.copy(therapyId = doc.id)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getTherapy failed for $therapyId", e)
            null
        }
    }

    suspend fun saveTherapy(
        therapy: Therapy,
        regeneratePendingSessions: Boolean = false
    ): Result<Therapy> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val isNew = therapy.therapyId.isBlank()
            if (therapy.familyId.isNotBlank()) {
                if (isNew) {
                    requirePermission(therapy.familyId, "crear terapias") { it.therapyCreate }
                } else {
                    requirePermission(therapy.familyId, "modificar terapias") { it.therapyEdit }
                }
            } else if (!isNew) {
                val existing = getTherapy(therapy.therapyId)
                val existingOwner = existing?.ownerId?.ifBlank { existing.userId }.orEmpty()
                if (existing != null && existingOwner.isNotBlank() && existingOwner != uid) {
                    throw SecurityException("Solo el propietario puede modificar esta terapia personal.")
                }
            }

            if (therapy.nombre.isBlank()) {
                throw IllegalArgumentException("El nombre de la terapia es obligatorio.")
            }

            val ref = if (isNew) db.collection("therapies").document() else db.collection("therapies").document(therapy.therapyId)
            val existing = if (!isNew) getTherapy(therapy.therapyId) else null
            val now = System.currentTimeMillis()
            val normStart = therapy.startDate.ifBlank { DateTimeUtils.getTodayString() }
            val estWeeks = if (!therapy.unlimitedSessions && therapy.totalSessionsPlanned > 0) {
                TherapyEngine.calculateProgramDurationWeeks(therapy.totalSessionsPlanned, therapy.weeklyFrequency)
            } else {
                therapy.programDurationWeeks
            }
            val estCost = TherapyEngine.calculateEstimatedTotalCost(therapy)
            val saved = therapy.copy(
                therapyId = ref.id,
                userId = existing?.userId?.ifBlank { uid } ?: uid,
                ownerId = existing?.ownerId?.ifBlank { uid } ?: uid,
                createdBy = existing?.createdBy?.ifBlank { uid } ?: uid,
                startDate = normStart,
                programDurationWeeks = estWeeks,
                estimatedTotalCost = estCost,
                createdAt = existing?.createdAt?.takeIf { it > 0L } ?: now,
                updatedAt = now
            )

            ref.set(saved).await()

            val existingSessions = if (isNew) emptyList() else getSessionsForTherapyPaged(saved.therapyId)
            var currentSessions = existingSessions
            if (!isNew && regeneratePendingSessions) {
                // Solo elimina sesiones futuras pendientes NO modificadas manualmente para evitar duplicados al re-programar
                val toReplace = existingSessions.filter {
                    TherapyEngine.parseSessionStatus(it.status) == TherapySessionStatus.PENDING &&
                        !it.customModified
                }
                toReplace.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { s -> batch.delete(db.collection("therapy_sessions").document(s.sessionId)) }
                    batch.commit().await()
                }
                currentSessions = existingSessions.filterNot { rem -> toReplace.any { it.sessionId == rem.sessionId } }
            }

            if (isNew || regeneratePendingSessions || currentSessions.isEmpty()) {
                val generated = TherapyEngine.generateSessions(
                    therapy = saved,
                    existingSessions = currentSessions
                )
                generated.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { session ->
                        batch.set(db.collection("therapy_sessions").document(session.sessionId), session)
                    }
                    batch.commit().await()
                }
            }

            coreRepository.saveAuditLog(
                action = if (isNew) "create_therapy" else "update_therapy",
                entityType = "therapy",
                entityId = saved.therapyId,
                entityName = saved.nombre,
                familyId = saved.familyId,
                details = "Tipo: ${saved.therapyType} · Sesiones: ${if (saved.unlimitedSessions) "Sin límite" else saved.totalSessionsPlanned}"
            )
            if (!isNew && regeneratePendingSessions) {
                notifyTherapyParticipants(
                    therapy = saved,
                    message = "Se actualizó la programación de horarios de ${saved.nombre}.",
                    type = "therapy_schedule_change"
                )
            }
            Result.success(saved)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "saveTherapy failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateTherapyStatus(
        therapyId: String,
        newStatus: TherapyStatus,
        reason: String = ""
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(therapyId) ?: return Result.failure(IllegalStateException("Terapia no encontrada."))
            requirePermission(therapy.familyId, "actualizar el estado de la terapia") { it.therapyEdit }
            val today = DateTimeUtils.getTodayString()
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to System.currentTimeMillis()
            )
            if (newStatus == TherapyStatus.FINISHED || newStatus == TherapyStatus.CANCELLED) {
                updates["actualEndDate"] = today
            }
            db.collection("therapies").document(therapyId).update(updates).await()
            coreRepository.saveAuditLog(
                action = "update_therapy_status",
                entityType = "therapy",
                entityId = therapyId,
                entityName = therapy.nombre,
                familyId = therapy.familyId,
                beforeState = therapy.status,
                afterState = newStatus.name,
                reason = reason,
                details = "Estado cambiado a ${newStatus.label}"
            )
            if (newStatus == TherapyStatus.FINISHED) {
                notifyTherapyParticipants(
                    therapy = therapy,
                    message = "La terapia '${therapy.nombre}' ha sido marcada como Finalizada.",
                    type = "therapy_finished"
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "updateTherapyStatus failed", e)
            Result.failure(e)
        }
    }

    suspend fun softDeleteTherapy(therapyId: String, reason: String = ""): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(therapyId) ?: return Result.failure(IllegalStateException("Terapia no encontrada."))
            if (therapy.familyId.isNotBlank()) {
                requirePermission(therapy.familyId, "eliminar terapias") { it.therapyDelete }
            } else if (therapy.userId != uid && therapy.ownerId != uid) {
                throw SecurityException("No autorizado para archivar esta terapia.")
            }
            db.collection("therapies").document(therapyId).update(
                mapOf(
                    "archived" to true,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid,
                    "updatedAt" to System.currentTimeMillis()
                )
            ).await()
            coreRepository.saveAuditLog(
                action = "archive_therapy",
                entityType = "therapy",
                entityId = therapyId,
                entityName = therapy.nombre,
                familyId = therapy.familyId,
                reason = reason,
                details = "Terapia archivada; sesiones, pagos e historial conservados."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "softDeleteTherapy failed", e)
            Result.failure(e)
        }
    }

    suspend fun getSoftDeletedTherapies(): List<Therapy> {
        val uid = currentUid() ?: return emptyList()
        val collected = mutableListOf<Therapy>()
        try {
            val personalSnap = db.collection("therapies")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await()
            collected += personalSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }

            val permsMap = coreRepository.getAllMyFamilyPermissions()
            for ((fid, ctx) in permsMap) {
                val canView = ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyView)
                if (!canView) continue
                val famSnap = db.collection("therapies")
                    .whereEqualTo("familyId", fid)
                    .get().await()
                collected += famSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }

                val sharedSnap = db.collection("therapies")
                    .whereArrayContains("sharedWithFamilyIds", fid)
                    .get().await()
                collected += sharedSnap.documents.mapNotNull { it.toObject(Therapy::class.java)?.copy(therapyId = it.id) }
            }
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getSoftDeletedTherapies failed", e)
        }
        return collected
            .filter { it.deletedAt != null || it.archived }
            .distinctBy { it.therapyId }
            .sortedByDescending { it.deletedAt ?: it.updatedAt }
    }

    suspend fun restoreTherapy(therapyId: String): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val therapy = getTherapy(therapyId) ?: return Result.failure(IllegalArgumentException("Terapia no encontrada."))
        return try {
            val allowed = if (therapy.familyId.isBlank()) {
                therapy.ownerId == uid || therapy.userId == uid || therapy.createdBy == uid
            } else {
                val ctx = coreRepository.getAllMyFamilyPermissions()[therapy.familyId]
                ctx != null && !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.therapyDelete || ctx.permissions.therapyEdit)
            }
            if (!allowed) {
                return Result.failure(SecurityException("No tienes permisos para restaurar esta terapia."))
            }
            db.collection("therapies").document(therapyId).update(
                mapOf(
                    "archived" to false,
                    "deletedAt" to null,
                    "deletedBy" to "",
                    "updatedAt" to System.currentTimeMillis()
                )
            ).await()
            coreRepository.saveAuditLog(
                action = "restore_therapy",
                entityType = "therapy",
                entityId = therapyId,
                entityName = therapy.nombre,
                familyId = therapy.familyId,
                details = "Terapia restaurada desde papelera; sesiones e historial conservados."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "restoreTherapy failed", e)
            Result.failure(e)
        }
    }

    suspend fun getSessionsForTherapyPaged(
        therapyId: String,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapySession> {
        if (therapyId.isBlank()) return emptyList()
        return try {
            val q = db.collection("therapy_sessions").whereEqualTo("therapyId", therapyId)
            val docs = fetchAllPaged(q, onBatchFetched = onBatchFetched)
            docs.mapNotNull { it.toObject(TherapySession::class.java)?.copy(sessionId = it.id) }
                .distinctBy { it.sessionId }
                .sortedWith(compareBy({ it.scheduledDate }, { it.startTime }, { it.sessionNumber }))
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getSessionsForTherapyPaged failed", e)
            emptyList()
        }
    }

    suspend fun getAllAccessibleSessionsPaged(
        therapies: List<Therapy>,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapySession> {
        if (therapies.isEmpty()) return emptyList()
        return coroutineScope {
            val therapyIds = therapies.map { it.therapyId }.filter { it.isNotBlank() }.distinct()
            val results = therapyIds.chunked(30).map { chunk ->
                async {
                    runCatching {
                        val q = db.collection("therapy_sessions").whereIn("therapyId", chunk)
                        fetchAllPaged(q, onBatchFetched = onBatchFetched)
                            .mapNotNull { it.toObject(TherapySession::class.java)?.copy(sessionId = it.id) }
                    }.getOrElse {
                        // Fallback seguro por terapia si algún índice compuesto/IN fallara
                        chunk.flatMap { tid -> getSessionsForTherapyPaged(tid, onBatchFetched) }
                    }
                }
            }.awaitAll().flatten()
            results.distinctBy { it.sessionId }
                .sortedWith(compareBy({ it.scheduledDate }, { it.startTime }, { it.sessionNumber }))
        }
    }

    suspend fun generateMoreUnlimitedSessions(therapy: Therapy, extraWeeks: Int = 12): Result<Int> {
        return try {
            requirePermission(therapy.familyId, "programar sesiones") { it.therapyScheduleSessions }
            val existing = getSessionsForTherapyPaged(therapy.therapyId)
            val newOnes = TherapyEngine.generateSessions(
                therapy = therapy,
                existingSessions = existing,
                horizonWeeksForUnlimited = extraWeeks
            )
            newOnes.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { s -> batch.set(db.collection("therapy_sessions").document(s.sessionId), s) }
                batch.commit().await()
            }
            Result.success(newOnes.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveIndividualSession(
        session: TherapySession,
        notifyScheduleChange: Boolean = true
    ): Result<TherapySession> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(session.therapyId)
                ?: return Result.failure(IllegalStateException("Terapia asociada no encontrada."))
            requirePermission(therapy.familyId, "programar o modificar sesiones") { it.therapyScheduleSessions }

            val existing = if (session.sessionId.isNotBlank()) {
                db.collection("therapy_sessions").document(session.sessionId).get().await()
                    .toObject(TherapySession::class.java)
            } else null

            val ref = if (session.sessionId.isNotBlank()) {
                db.collection("therapy_sessions").document(session.sessionId)
            } else {
                db.collection("therapy_sessions").document()
            }

            val scheduleChanged = existing != null &&
                (existing.scheduledDate != session.scheduledDate || existing.startTime != session.startTime)

            val saved = session.copy(
                sessionId = ref.id,
                familyId = therapy.familyId,
                userId = therapy.userId.ifBlank { uid },
                patientId = therapy.patientId,
                patientName = therapy.patientName,
                therapyName = therapy.nombre,
                therapyType = therapy.therapyType,
                customModified = true,
                originalDate = if (scheduleChanged && existing?.originalDate.isNullOrBlank()) existing?.scheduledDate.orEmpty() else session.originalDate,
                originalStartTime = if (scheduleChanged && existing?.originalStartTime.isNullOrBlank()) existing?.startTime.orEmpty() else session.originalStartTime,
                status = if (scheduleChanged && TherapyEngine.parseSessionStatus(session.status) == TherapySessionStatus.PENDING) {
                    TherapySessionStatus.RESCHEDULED.name
                } else session.status,
                createdAt = existing?.createdAt?.takeIf { it > 0L } ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            ref.set(saved).await()

            if (notifyScheduleChange && existing != null) {
                val msg = if (scheduleChanged) {
                    "Sesión #${saved.sessionNumber} de ${therapy.nombre} reprogramada para ${saved.scheduledDate} ${saved.startTime}."
                } else {
                    "Actualización de sesión #${saved.sessionNumber} de ${therapy.nombre}."
                }
                coreRepository.saveAuditLog(
                    action = if (scheduleChanged) "reschedule_therapy_session" else "update_therapy_session",
                    entityType = "therapy_session",
                    entityId = saved.sessionId,
                    entityName = "${therapy.nombre} #${saved.sessionNumber}",
                    familyId = therapy.familyId,
                    beforeState = "${existing.scheduledDate} ${existing.startTime}",
                    afterState = "${saved.scheduledDate} ${saved.startTime}"
                )
                notifyTherapyParticipants(
                    therapy = therapy,
                    message = msg,
                    type = if (scheduleChanged) "therapy_rescheduled" else "therapy_schedule_change",
                    sessionId = saved.sessionId
                )
            }
            Result.success(saved)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "saveIndividualSession failed", e)
            Result.failure(e)
        }
    }

    suspend fun markSessionAttendance(
        sessionId: String,
        targetStatus: TherapySessionStatus,
        actualDurationMinutes: Int? = null,
        notCompletedReason: String = "",
        notCompletedNotes: String = "",
        activitiesPerformed: String = "",
        therapistObservations: String = "",
        evolutionObserved: String = "",
        recommendations: String = "",
        incidents: String = "",
        objectivesWorked: String = "",
        nextActivities: String = ""
    ): Result<TherapySession> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val ref = db.collection("therapy_sessions").document(sessionId)
            val existing = ref.get().await().toObject(TherapySession::class.java)?.copy(sessionId = sessionId)
                ?: return Result.failure(IllegalStateException("Sesión no encontrada."))
            val therapy = getTherapy(existing.therapyId)
                ?: return Result.failure(IllegalStateException("Terapia asociada no encontrada."))

            if (targetStatus == TherapySessionStatus.COMPLETED) {
                requirePermission(therapy.familyId, "marcar sesiones como realizadas") { it.therapyMarkCompleted }
            } else {
                requirePermission(therapy.familyId, "marcar sesiones como no realizadas") { it.therapyMarkNotCompleted }
            }

            val userName = coreRepository.getUserName(uid).ifBlank { "Usuario" }
            val nowDate = DateTimeUtils.getTodayString()
            val nowTime = DateTimeUtils.getCurrentTimeString()
            val nowMillis = System.currentTimeMillis()

            val updated = existing.copy(
                status = targetStatus.name,
                completedDate = nowDate,
                completedTime = nowTime,
                recordedByUid = uid,
                recordedByName = userName,
                actualDurationMinutes = actualDurationMinutes ?: existing.actualDurationMinutes,
                notCompletedReason = if (targetStatus == TherapySessionStatus.NOT_COMPLETED || targetStatus == TherapySessionStatus.CANCELLED) {
                    notCompletedReason
                } else "",
                notCompletedNotes = notCompletedNotes,
                activitiesPerformed = activitiesPerformed.ifBlank { existing.activitiesPerformed },
                therapistObservations = therapistObservations.ifBlank { existing.therapistObservations },
                evolutionObserved = evolutionObserved.ifBlank { existing.evolutionObserved },
                recommendations = recommendations.ifBlank { existing.recommendations },
                incidents = incidents.ifBlank { existing.incidents },
                objectivesWorked = objectivesWorked.ifBlank { existing.objectivesWorked },
                nextActivities = nextActivities.ifBlank { existing.nextActivities },
                updatedAt = nowMillis
            )
            ref.set(updated).await()

            coreRepository.saveAuditLog(
                action = "mark_therapy_session_${targetStatus.name.lowercase()}",
                entityType = "therapy_session",
                entityId = sessionId,
                entityName = "${therapy.nombre} #${updated.sessionNumber}",
                familyId = therapy.familyId,
                beforeState = existing.status,
                afterState = targetStatus.name,
                reason = notCompletedReason,
                details = "Paciente: ${therapy.patientName} · Registrado por: $userName"
            )

            if (targetStatus == TherapySessionStatus.NOT_COMPLETED) {
                notifyTherapyParticipants(
                    therapy = therapy,
                    message = "Sesión #${updated.sessionNumber} de ${therapy.nombre} marcada como NO REALIZADA (${notCompletedReason.ifBlank { "Sin motivo" }}).",
                    type = "therapy_not_completed",
                    sessionId = sessionId
                )
            } else if (targetStatus == TherapySessionStatus.COMPLETED) {
                val allSessions = getSessionsForTherapyPaged(therapy.therapyId)
                val payments = getPaymentsForTherapyPaged(therapy.therapyId)
                val financials = TherapyEngine.calculateFinancials(therapy, allSessions, payments)
                if (financials.costMode != TherapyCostMode.FREE && financials.realizedUnpaidCost > 0.0) {
                    notifyTherapyParticipants(
                        therapy = therapy,
                        message = "Sesión #${updated.sessionNumber} de ${therapy.nombre} realizada. Saldo pendiente de pago: ${TherapyEngine.formatMoney(financials.currency, financials.pendingTotalCost)}.",
                        type = "therapy_payment_pending",
                        sessionId = sessionId,
                        requiresCostView = true
                    )
                }
                val progress = TherapyEngine.calculateProgress(therapy, allSessions)
                if (progress.hasReached100Percent &&
                    TherapyEngine.parseTherapyStatus(therapy.status) == TherapyStatus.ACTIVE
                ) {
                    updateTherapyStatus(therapy.therapyId, TherapyStatus.FINISHED, "Completadas todas las sesiones programadas")
                }
            }

            Result.success(updated)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "markSessionAttendance failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateSessionClinicalNotes(session: TherapySession): Result<TherapySession> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(session.therapyId)
                ?: return Result.failure(IllegalStateException("Terapia no encontrada."))
            requirePermission(therapy.familyId, "editar notas clínicas de sesión") {
                it.therapyMarkCompleted || it.therapyEdit
            }
            val updated = session.copy(updatedAt = System.currentTimeMillis())
            db.collection("therapy_sessions").document(updated.sessionId).set(updated).await()
            coreRepository.saveAuditLog(
                action = "update_therapy_session_notes",
                entityType = "therapy_session",
                entityId = updated.sessionId,
                entityName = "${therapy.nombre} #${updated.sessionNumber}",
                familyId = therapy.familyId,
                details = "Actualización de evolución, actividades y observaciones por ${coreRepository.getUserName(uid)}"
            )
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revertSessionStatus(
        sessionId: String,
        reason: String
    ): Result<TherapySession> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val ref = db.collection("therapy_sessions").document(sessionId)
            val existing = ref.get().await().toObject(TherapySession::class.java)?.copy(sessionId = sessionId)
                ?: return Result.failure(IllegalStateException("Sesión no encontrada."))
            val therapy = getTherapy(existing.therapyId)
                ?: return Result.failure(IllegalStateException("Terapia asociada no encontrada."))

            requirePermission(therapy.familyId, "revertir registros de sesiones") { it.therapyRevertSession }

            val curSt = TherapyEngine.parseSessionStatus(existing.status)
            if (curSt == TherapySessionStatus.PENDING || curSt == TherapySessionStatus.RESCHEDULED) {
                throw IllegalStateException("La sesión ya se encuentra en estado pendiente o reprogramada.")
            }

            val userName = coreRepository.getUserName(uid).ifBlank { "Usuario" }
            val nowDate = DateTimeUtils.getTodayString()
            val nowTime = DateTimeUtils.getCurrentTimeString()
            val nowMillis = System.currentTimeMillis()
            val targetStatus = if (existing.originalDate.isNotBlank()) TherapySessionStatus.RESCHEDULED else TherapySessionStatus.PENDING

            val revRecord = TherapySessionReversion(
                reversionId = UUID.randomUUID().toString(),
                therapyId = therapy.therapyId,
                sessionId = sessionId,
                sessionNumber = existing.sessionNumber,
                familyId = therapy.familyId,
                userId = uid,
                previousStatus = curSt.label,
                newStatus = targetStatus.label,
                revertedByUid = uid,
                revertedByName = userName,
                revertedDate = nowDate,
                revertedTime = nowTime,
                reason = reason.trim(),
                timestamp = nowMillis
            )
            db.collection("therapy_session_reversions").document(revRecord.reversionId).set(revRecord).await()

            val revertedSession = existing.copy(
                status = targetStatus.name,
                completedDate = "",
                completedTime = "",
                notCompletedReason = "",
                notCompletedNotes = "",
                revertedCount = existing.revertedCount + 1,
                lastRevertedAt = nowMillis,
                lastRevertedBy = userName,
                updatedAt = nowMillis
            )
            ref.set(revertedSession).await()

            coreRepository.saveAuditLog(
                action = "revert_therapy_session",
                entityType = "therapy_session",
                entityId = sessionId,
                entityName = "${therapy.nombre} #${existing.sessionNumber}",
                familyId = therapy.familyId,
                beforeState = curSt.label,
                afterState = targetStatus.label,
                reason = reason.trim(),
                details = "Reversión realizada por $userName el $nowDate $nowTime"
            )

            notifyTherapyParticipants(
                therapy = therapy,
                message = "Reversión en sesión #${existing.sessionNumber} de ${therapy.nombre} (${curSt.label} -> ${targetStatus.label}) por $userName.",
                type = "therapy_reversion",
                sessionId = sessionId
            )

            Result.success(revertedSession)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "revertSessionStatus failed", e)
            Result.failure(e)
        }
    }

    suspend fun getPaymentsForTherapyPaged(
        therapyId: String,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapyPayment> {
        if (therapyId.isBlank()) return emptyList()
        return try {
            val therapy = getTherapy(therapyId)
            if (therapy != null && therapy.familyId.isNotBlank()) {
                val ctx = coreRepository.getEffectiveFamilyPermissions(therapy.familyId)
                if (!ctx.isPrimaryAdmin && (ctx.isSuspended || !ctx.permissions.therapyViewCosts)) {
                    return emptyList()
                }
            }
            val q = db.collection("therapy_payments").whereEqualTo("therapyId", therapyId)
            fetchAllPaged(q, onBatchFetched = onBatchFetched)
                .mapNotNull { it.toObject(TherapyPayment::class.java)?.copy(paymentId = it.id) }
                .distinctBy { it.paymentId }
                .sortedWith(compareBy({ it.paymentDate }, { it.paymentTime }, { it.createdAt }))
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getPaymentsForTherapyPaged failed", e)
            emptyList()
        }
    }

    suspend fun getPaymentsForTherapiesPaged(
        therapies: List<Therapy>,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapyPayment> {
        if (therapies.isEmpty()) return emptyList()
        val permCache = mutableMapOf<String, Boolean>()
        val allowedTherapyIds = therapies.filter { therapy ->
            if (therapy.familyId.isBlank()) true
            else permCache.getOrPut(therapy.familyId) {
                val ctx = coreRepository.getEffectiveFamilyPermissions(therapy.familyId)
                ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.therapyViewCosts)
            }
        }.map { it.therapyId }.filter { it.isNotBlank() }.distinct()
        if (allowedTherapyIds.isEmpty()) return emptyList()

        return coroutineScope {
            allowedTherapyIds.chunked(30).map { chunk ->
                async {
                    runCatching {
                        val q = db.collection("therapy_payments").whereIn("therapyId", chunk)
                        fetchAllPaged(q, onBatchFetched = onBatchFetched)
                            .mapNotNull { it.toObject(TherapyPayment::class.java)?.copy(paymentId = it.id) }
                    }.getOrElse {
                        chunk.flatMap { tid -> getPaymentsForTherapyPaged(tid, onBatchFetched) }
                    }
                }
            }.awaitAll().flatten()
                .distinctBy { it.paymentId }
                .sortedWith(compareBy({ it.paymentDate }, { it.paymentTime }, { it.createdAt }))
        }
    }

    suspend fun registerTherapyPayment(payment: TherapyPayment): Result<TherapyPayment> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(payment.therapyId)
                ?: return Result.failure(IllegalStateException("Terapia asociada no encontrada."))
            requirePermission(therapy.familyId, "registrar pagos de terapias") { it.therapyManagePayments }
            if (payment.amountPaid <= 0.0) {
                throw IllegalArgumentException("El monto pagado debe ser mayor que 0.")
            }

            val recorderName = coreRepository.getUserName(uid).ifBlank { "Usuario" }
            val ref = if (payment.paymentId.isNotBlank()) {
                db.collection("therapy_payments").document(payment.paymentId)
            } else {
                db.collection("therapy_payments").document()
            }
            val saved = payment.copy(
                paymentId = ref.id,
                familyId = therapy.familyId,
                userId = therapy.userId.ifBlank { uid },
                patientId = therapy.patientId,
                therapyName = therapy.nombre,
                paymentDate = payment.paymentDate.ifBlank { DateTimeUtils.getTodayString() },
                paymentTime = payment.paymentTime.ifBlank { DateTimeUtils.getCurrentTimeString() },
                recordedByUid = uid,
                recordedByName = recorderName,
                createdAt = System.currentTimeMillis()
            )
            ref.set(saved).await()

            coreRepository.saveAuditLog(
                action = "register_therapy_payment",
                entityType = "therapy_payment",
                entityId = saved.paymentId,
                entityName = therapy.nombre,
                familyId = therapy.familyId,
                details = "Pago ${TherapyEngine.formatMoney(therapy.currency, saved.amountPaid)} (${saved.paymentMethod}) · Recibo: ${saved.receiptNumber.ifBlank { "N/A" }} · Responsable: ${saved.paidByName}"
            )
            notifyTherapyParticipants(
                therapy = therapy,
                message = "Pago registrado para ${therapy.nombre}: ${TherapyEngine.formatMoney(therapy.currency, saved.amountPaid)} (${saved.paymentMethod}).",
                type = "therapy_payment_registered",
                sessionId = saved.sessionId,
                requiresCostView = true
            )
            Result.success(saved)
        } catch (e: Exception) {
            Log.e("TherapyRepo", "registerTherapyPayment failed", e)
            Result.failure(e)
        }
    }

    suspend fun getReversionsForTherapyPaged(
        therapyId: String,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapySessionReversion> {
        if (therapyId.isBlank()) return emptyList()
        return try {
            val q = db.collection("therapy_session_reversions").whereEqualTo("therapyId", therapyId)
            fetchAllPaged(q, onBatchFetched = onBatchFetched)
                .mapNotNull { it.toObject(TherapySessionReversion::class.java)?.copy(reversionId = it.id) }
                .distinctBy { it.reversionId }
                .sortedBy { it.timestamp }
        } catch (e: Exception) {
            Log.e("TherapyRepo", "getReversionsForTherapyPaged failed", e)
            emptyList()
        }
    }

    suspend fun getReversionsForTherapiesPaged(
        therapies: List<Therapy>,
        onBatchFetched: (Int) -> Unit = {}
    ): List<TherapySessionReversion> {
        if (therapies.isEmpty()) return emptyList()
        val therapyIds = therapies.map { it.therapyId }.filter { it.isNotBlank() }.distinct()
        return coroutineScope {
            therapyIds.chunked(30).map { chunk ->
                async {
                    runCatching {
                        val q = db.collection("therapy_session_reversions").whereIn("therapyId", chunk)
                        fetchAllPaged(q, onBatchFetched = onBatchFetched)
                            .mapNotNull { it.toObject(TherapySessionReversion::class.java)?.copy(reversionId = it.id) }
                    }.getOrElse {
                        chunk.flatMap { tid -> getReversionsForTherapyPaged(tid, onBatchFetched) }
                    }
                }
            }.awaitAll().flatten()
                .distinctBy { it.reversionId }
                .sortedBy { it.timestamp }
        }
    }

    // ─── COMPARTICIÓN CON OTRA FAMILIA (RESPETANDO POLÍTICAS DE APROBACIÓN) ──

    suspend fun shareTherapyWithFamily(
        therapyId: String,
        targetFamily: Family,
        note: String = ""
    ): Result<String> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val therapy = getTherapy(therapyId) ?: return Result.failure(IllegalStateException("Terapia no encontrada."))
            if (therapy.familyId == targetFamily.familyId || targetFamily.familyId in therapy.sharedWithFamilyIds) {
                throw IllegalStateException("La terapia ya está compartida con ${targetFamily.name}.")
            }
            val targetCtx = coreRepository.getEffectiveFamilyPermissions(targetFamily.familyId, uid)
            val requesterName = coreRepository.getUserName(uid).ifBlank { "Usuario" }
            val canAutoShare = targetCtx.isPrimaryAdmin || (!targetCtx.isSuspended && targetCtx.permissions.treatLinkToFamily && targetCtx.permissions.therapyCreate)

            if (!targetFamily.requireJoinApproval && canAutoShare) {
                db.collection("therapies").document(therapyId)
                    .update("sharedWithFamilyIds", FieldValue.arrayUnion(targetFamily.familyId)).await()
                coreRepository.saveAuditLog(
                    action = "share_therapy_family",
                    entityType = "therapy",
                    entityId = therapyId,
                    entityName = therapy.nombre,
                    familyId = targetFamily.familyId,
                    details = "Terapia compartida directamente con familia ${targetFamily.name}"
                )
                return Result.success("Terapia compartida con ${targetFamily.name}.")
            }

            // Solicitud formal que requiere aprobación administrativa de la familia destino
            val reqRef = db.collection("therapy_share_requests").document()
            val req = TherapyShareRequest(
                requestId = reqRef.id,
                therapyId = therapyId,
                therapyName = therapy.nombre,
                sourceFamilyId = therapy.familyId,
                targetFamilyId = targetFamily.familyId,
                targetFamilyName = targetFamily.name,
                requestedByUid = uid,
                requestedByName = requesterName,
                patientName = therapy.patientName,
                status = "PENDING",
                note = note.trim()
            )
            reqRef.set(req).await()
            val admins = coreRepository.getFamilyMembers(targetFamily.familyId).filter { m ->
                val c = FamilyPermissionsPolicy.resolveEffectivePermissions(targetFamily, m)
                c.isPrimaryAdmin || (!c.isSuspended && (c.permissions.familyManagePermissions || c.permissions.therapyCreate))
            }
            admins.forEach { admin ->
                coreRepository.saveNotification(
                    AppNotification(
                        id = UUID.randomUUID().toString(),
                        userId = admin.uid,
                        familyId = targetFamily.familyId,
                        therapyId = therapyId,
                        type = "family",
                        targetRoute = "therapy_detail/$therapyId",
                        mensaje = "$requesterName solicita incorporar la terapia '${therapy.nombre}' a ${targetFamily.name}.",
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
            Result.success("Solicitud enviada para aprobación de ${targetFamily.name}.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPendingShareRequestsForFamilies(familyIds: List<String>): List<TherapyShareRequest> {
        val result = mutableListOf<TherapyShareRequest>()
        for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
            runCatching {
                val snap = db.collection("therapy_share_requests")
                    .whereEqualTo("targetFamilyId", fid)
                    .whereEqualTo("status", "PENDING")
                    .get().await()
                result += snap.documents.mapNotNull { it.toObject(TherapyShareRequest::class.java)?.copy(requestId = it.id) }
            }
        }
        return result.distinctBy { it.requestId }.sortedByDescending { it.createdAt }
    }

    suspend fun respondToShareRequest(
        request: TherapyShareRequest,
        approve: Boolean
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            requirePermission(request.targetFamilyId, "aprobar incorporación de terapias") {
                it.therapyCreate || it.treatLinkToFamily || it.familyManagePermissions
            }
            val newStatus = if (approve) "APPROVED" else "REJECTED"
            db.collection("therapy_share_requests").document(request.requestId).update(
                mapOf(
                    "status" to newStatus,
                    "reviewedByUid" to uid,
                    "reviewedAt" to System.currentTimeMillis()
                )
            ).await()
            if (approve) {
                db.collection("therapies").document(request.therapyId)
                    .update("sharedWithFamilyIds", FieldValue.arrayUnion(request.targetFamilyId)).await()
            }
            coreRepository.saveAuditLog(
                action = if (approve) "approve_therapy_share" else "reject_therapy_share",
                entityType = "therapy_share_request",
                entityId = request.requestId,
                entityName = request.therapyName,
                familyId = request.targetFamilyId,
                details = "Solicitud de ${request.requestedByName}: $newStatus"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
