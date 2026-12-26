package com.feliz.medfamilia.data.repository

import android.content.Context
import android.util.Log
import com.feliz.medfamilia.data.model.*
import com.feliz.medfamilia.domain.dosing.DoseScheduleResolver
import com.feliz.medfamilia.util.DateTimeUtils
import com.feliz.medfamilia.util.FamilyGovernancePolicy
import com.feliz.medfamilia.util.FamilyPermissionsPolicy
import com.feliz.medfamilia.util.FamilySuccessionPolicy
import com.feliz.medfamilia.util.NotificationHelper
import com.feliz.medfamilia.util.SettingsManager
import com.feliz.medfamilia.util.TreatmentPolicies
import com.feliz.medfamilia.util.TreatmentShareDecision
import com.feliz.medfamilia.util.TreatmentSharePolicy
import com.feliz.medfamilia.util.TreatmentTimeCalculator
import com.feliz.medfamilia.util.UserDisplayNameResolver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val dailyLogSyncMutex = Mutex()

class FamilySoleOwnerException(val familyName: String) :
    Exception("Eres el unico integrante de la familia. Debes eliminar la familia o cancelar la operacion.")

class FamilyCapacityFullException(
    message: String = "${FamilyGovernancePolicy.FULL_FAMILY_TITLE}: ${FamilyGovernancePolicy.FULL_FAMILY_MESSAGE}"
) : Exception(message)

class InvalidInvitationException(message: String) : Exception(message)

/** Datos preparados para resolver medicamentos personales antes de compartir un tratamiento. */
data class TreatmentSharePrep(
    val treatment: Treatment,
    val targetFamilyId: String,
    val activeTreatmentMeds: List<TreatmentMedication>,
    val archivedTreatmentMeds: List<TreatmentMedication>,
    val sourceInventoryById: Map<String, Medication>,
    val targetFamilyMeds: List<Medication>,
    val medsNeedingResolution: List<TreatmentMedication>,
    val scheduleIdsByTmId: Map<String, List<String>>,
    val pendingLogIdsByTmId: Map<String, List<String>>,
    val canCreateInTargetFamily: Boolean
)

private data class FamilySuccessionResult(
    val family: Family,
    val members: List<FamilyMember>,
    val leaving: FamilyMember,
    val successorUid: String
)

private data class FamilyRemovalResult(
    val family: Family,
    val target: FamilyMember
)

class FirebaseRepository {

    companion object {
        private const val USER_NAME_CACHE_TTL_MS = 2 * 60 * 1000L
        private val userNameCache = ConcurrentHashMap<String, Pair<Long, String>>()

        fun invalidateUserNameCache(userId: String = "") {
            if (userId.isBlank()) {
                userNameCache.clear()
            } else {
                userNameCache.remove(userId.trim())
            }
        }
    }

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    // â”€â”€â”€ AUTH â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    fun getCurrentUserId(): String? = auth.currentUser?.uid

    fun isLoggedIn(): Boolean = auth.currentUser != null

    /**
     * Registra una accion sensible en la coleccion de auditoria.
     * No interrumpe la operacion principal: los fallos solo se registran en log.
     */
    suspend fun saveAuditLog(
        action: String,
        entityType: String,
        entityId: String,
        entityName: String,
        familyId: String = "",
        details: String = "",
        reason: String = "",
        beforeState: String = "",
        afterState: String = "",
        result: String = "ok"
    ) {
        try {
            val uid = getCurrentUserId() ?: return
            val userName = runCatching { getUserName(uid) }.getOrDefault("")
            val entry = AuditLog(
                auditId = UUID.randomUUID().toString(),
                userId = uid,
                userName = userName,
                familyId = familyId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                entityName = entityName,
                details = details,
                reason = reason,
                beforeState = beforeState,
                afterState = afterState,
                result = result,
                timestamp = System.currentTimeMillis()
            )
            db.collection("audit_logs").document(entry.auditId).set(entry).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveAuditLog failed for $entityType/$entityId", e)
        }
    }

    suspend fun getAuditLogs(familyId: String = "", limit: Long = 100): List<AuditLog> =
        getAuditLogsResult(familyId = familyId, limit = limit).getOrDefault(emptyList())

    suspend fun getAuditLogsResult(familyId: String = "", limit: Long = 100): Result<List<AuditLog>> {
        return try {
            val uid = getCurrentUserId() ?: return Result.success(emptyList())
            val snap = if (familyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(familyId, uid)
                if (ctx.isPrimaryAdmin || ctx.permissions.familyViewAuditLog) {
                    db.collection("audit_logs").whereEqualTo("familyId", familyId).limit(limit).get().await()
                } else {
                    db.collection("audit_logs")
                        .whereEqualTo("userId", uid)
                        .whereEqualTo("familyId", familyId)
                        .limit(limit)
                        .get().await()
                }
            } else {
                // En el ambito personal solo se pueden consultar las acciones
                // propias; las reglas de Firestore no permiten leer las ajenas.
                db.collection("audit_logs")
                    .whereEqualTo("userId", uid)
                    .limit(limit)
                    .get().await()
            }
            val parsed = snap.documents.mapNotNull { doc ->
                val raw = doc.data ?: return@mapNotNull null
                com.feliz.medfamilia.util.AuditLogParser.parseMap(doc.id, raw)
            }
            Result.success(com.feliz.medfamilia.util.AuditLogParser.normalizeAndSort(parsed))
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAuditLogs failed", e)
            Result.failure(e)
        }
    }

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

    // â”€â”€â”€ FAMILY â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun getFamily(familyId: String): Family? {
        return try {
            val doc = db.collection("families").document(familyId).get().await()
            doc.toObject(Family::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getFamily failed", e)
            null
        }
    }

    suspend fun getFamilyMembers(familyId: String): List<FamilyMember> {
        return try {
            val result = db.collection("families").document(familyId)
                .collection("members").get().await()
            val rawMembers = result.documents.mapNotNull { doc ->
                doc.toObject(FamilyMember::class.java)?.let { member ->
                    val uid = member.uid.ifBlank { doc.id }
                    member.copy(uid = uid)
                }
            }
            val uids = rawMembers.map { it.uid }.filter { it.isNotBlank() }.distinct()
            val resolvedProfiles = if (uids.isNotEmpty()) {
                runCatching { getUserNames(uids) }.getOrDefault(emptyMap())
            } else emptyMap()
            rawMembers.map { member ->
                val resolvedName = UserDisplayNameResolver.resolveDisplayName(
                    candidateName = member.name,
                    knownUid = member.uid,
                    resolvedProfiles = resolvedProfiles
                )
                member.copy(name = resolvedName)
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getFamilyMembers failed", e)
            emptyList()
        }
    }

    suspend fun emitChatSystemEvent(
        familyId: String,
        actorUid: String,
        actorName: String,
        actionType: String,
        text: String,
        eventKey: String,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (familyId.isBlank() || actorUid.isBlank() || text.isBlank()) return
        val safeKey = eventKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80).ifBlank { timestampMillis.toString() }
        val msgId = "sys_$safeKey"
        val dateKey = java.time.Instant.ofEpochMilli(timestampMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toString()
        val msg = com.feliz.medfamilia.data.model.ChatMessage(
            messageId = msgId,
            familyId = familyId,
            senderId = actorUid,
            senderName = actorName.ifBlank { "Sistema" },
            type = com.feliz.medfamilia.data.model.ChatMessageType.SYSTEM.name,
            text = text,
            createdAt = timestampMillis,
            dateKey = dateKey,
            systemAction = actionType,
            systemEventKey = safeKey
        )
        runCatching {
            val ref = db.collection("family_chats").document(familyId).collection("messages").document(msgId)
            db.runTransaction { tx ->
                if (!tx.get(ref).exists()) {
                    tx.set(ref, msg)
                }
            }.await()
        }
    }

    suspend fun addFamilyMember(familyId: String, member: FamilyMember) {
        val actorUid = getCurrentUserId() ?: ""
        val now = System.currentTimeMillis()
        val targetName = member.name.ifBlank { runCatching { getUserName(member.uid) }.getOrDefault("Integrante") }
        val normalized = member.copy(
            joinedAt = if (member.joinedAt > 0L) member.joinedAt else now,
            name = targetName,
            addedBy = member.addedBy.ifBlank { actorUid }
        )
        db.collection("families").document(familyId)
            .collection("members").document(member.uid).set(normalized).await()
        if (actorUid.isNotBlank()) {
            val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador").ifBlank { "Administrador" }
            emitChatSystemEvent(
                familyId = familyId,
                actorUid = actorUid,
                actorName = actorName,
                actionType = "MEMBER_ADDED",
                text = "$actorName agregó a $targetName a la familia",
                eventKey = "add_member_${member.uid}_${now / 1000L}",
                timestampMillis = now
            )
        }
    }

    /**
     * Expulsion de un integrante. El creador original queda protegido: ningun
     * administrador designado puede expulsarlo. Los registros historicos no se
     * tocan y la autoria permanece intacta.
     */
    suspend fun removeFamilyMember(familyId: String, uid: String, reason: String = "") {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        if (actorUid == uid) {
            leaveFamily(familyId, reason)
            return
        }
        val familyRef = db.collection("families").document(familyId)
        val members = getFamilyMembers(familyId)
        val result = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            if (family.deleted) throw Exception("La familia ya no esta activa.")
            val actor = members.firstOrNull { it.uid == actorUid }
                ?: throw Exception("No perteneces a la familia.")
            val target = members.firstOrNull { it.uid == uid }
                ?: throw Exception("El integrante ya no pertenece a la familia.")
            if (!FamilySuccessionPolicy.canRemoveMember(family, actorUid, actor, target)) {
                throw SecurityException("No tienes autoridad para expulsar a este integrante.")
            }
            val nextCount = (members.size - 1).coerceAtLeast(0)
            tx.delete(familyRef.collection("members").document(uid))
            tx.update(familyRef, mapOf(
                "activeMemberCount" to nextCount,
                "updatedAt" to System.currentTimeMillis()
            ))
            FamilyRemovalResult(family, target)
        }.await()

        updateUserFamilyId(uid, "", removedFamilyId = familyId)
        // Solo los tratamientos creados por el integrante saliente se
        // convierten en privados; los demas conservan a su creador original.
        detachTreatmentsFromFamily(familyId, result.family, onlyOwnerUid = uid)
        val targetName = UserDisplayNameResolver.resolveDisplayName(
            candidateName = result.target.name,
            knownUid = uid,
            resolvedProfiles = mapOf(uid to runCatching { getUserName(uid) }.getOrDefault(""))
        )
        // El integrante removido ya no puede leer notificaciones familiares:
        // se le entrega una notificacion personal con un destino autorizado.
        saveNotification(
            AppNotification(
                id = UUID.randomUUID().toString(),
                userId = uid,
                familyId = "",
                type = "family",
                targetRoute = "notifications",
                mensaje = "Fuiste removido de la familia ${result.family.name}. " +
                    "Tus tratamientos creados quedaron privados y tus registros historicos se conservan.",
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                leido = false,
                createdAt = System.currentTimeMillis()
            )
        )
        saveAuditLog(
            action = "remove_member",
            entityType = "family_member",
            entityId = uid,
            entityName = targetName,
            familyId = familyId,
            reason = reason,
            details = "Integrante expulsado de la familia; registros historicos y autoria conservados."
        )
        notifyFamilyMembers(
            familyId = familyId,
            message = "$targetName fue removido de la familia. Sus registros historicos se conservan.",
            type = "family",
            targetRoute = "family",
            excludeUid = actorUid
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador").ifBlank { "Administrador" }
        emitChatSystemEvent(
            familyId = familyId,
            actorUid = actorUid,
            actorName = actorName,
            actionType = "MEMBER_REMOVED",
            text = "$actorName retiró a $targetName de la familia",
            eventKey = "remove_member_${uid}_${System.currentTimeMillis() / 1000L}"
        )
    }

    /**
     * Salida voluntaria con sucesion administrativa automatica.
     *
     * Si el propietario sale, la propiedad se transfiere a otro administrador
     * (el de mayor antiguedad) o, si no existe, al integrante mas antiguo. La
     * operacion es atomica para familia y chat. Si es el unico integrante se
     * lanza FamilySoleOwnerException para que la UI ofrezca eliminar o cancelar.
     */
    suspend fun leaveFamily(familyId: String, reason: String = "") {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val familyRef = db.collection("families").document(familyId)
        val members = getFamilyMembers(familyId)
        val nowLeave = System.currentTimeMillis()
        val preResolvedMemberName = members.firstOrNull { it.uid == uid }?.name?.ifBlank {
            runCatching { getUserName(uid) }.getOrDefault("")
        }.orEmpty().ifBlank { "Un integrante" }
        val leaveSysEventId = "sys_leave_${uid}_${nowLeave}"
        val leaveSysMsgRef = db.collection("family_chats").document(familyId).collection("messages").document(leaveSysEventId)
        val leaveSysDateKey = java.time.Instant.ofEpochMilli(nowLeave)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toString()
        // Se leen antes de salir: despues de borrar la membresia el usuario ya
        // no puede consultar los tratamientos compartidos de otros autores.
        val treatmentsToDetach = getAllFamilyTreatments(familyId)
        val result = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val chatDocExists = tx.get(db.collection("family_chats").document(familyId)).exists()
            if (family.deleted) throw Exception("La familia ya no esta activa.")
            val me = members.firstOrNull { it.uid == uid }
                ?: throw Exception("No perteneces a la familia.")
            val remaining = FamilySuccessionPolicy.activeMembers(members).filter { it.uid != uid }
            if (remaining.isEmpty()) {
                throw FamilySoleOwnerException(family.name)
            }
            val ownerLeaving = FamilySuccessionPolicy.isOwner(family, uid)
            val ownerPresent = FamilySuccessionPolicy.activeMembers(members)
                .any { it.uid == FamilySuccessionPolicy.ownerId(family) }
            // Si el propietario sale (o su membresia ya no existe), se transfiere
            // la propiedad. Si solo sale el ultimo administrador, se promueve a
            // otro integrante conservando al propietario actual.
            val transferOwnership = ownerLeaving || !ownerPresent
            val needsSuccession = transferOwnership ||
                FamilySuccessionPolicy.shouldTransferOnLeave(family, members, uid)
            val successor = if (needsSuccession) {
                FamilySuccessionPolicy.selectOwnerSuccessor(members, uid)
                    ?: throw FamilySoleOwnerException(family.name)
            } else ""
            if (successor.isNotBlank()) {
                if (transferOwnership) {
                    // Un unico propietario principal: familia y chat cambian juntos.
                    tx.update(familyRef, mapOf(
                        "ownerId" to successor,
                        "chatOwnerId" to successor,
                        "activeMemberCount" to remaining.size.coerceAtLeast(0),
                        "updatedAt" to System.currentTimeMillis()
                    ))
                } else {
                    tx.update(familyRef, mapOf(
                        "activeMemberCount" to remaining.size.coerceAtLeast(0),
                        "updatedAt" to System.currentTimeMillis()
                    ))
                }
                tx.update(
                    familyRef.collection("members").document(successor),
                    mapOf("role" to "admin")
                )
            } else {
                tx.update(familyRef, mapOf(
                    "activeMemberCount" to remaining.size.coerceAtLeast(0),
                    "updatedAt" to System.currentTimeMillis()
                ))
            }
            if (chatDocExists && family.chatActive) {
                val leavingNameFinal = me.name.ifBlank { preResolvedMemberName }
                tx.set(
                    leaveSysMsgRef,
                    com.feliz.medfamilia.data.model.ChatMessage(
                        messageId = leaveSysEventId,
                        familyId = familyId,
                        senderId = uid,
                        senderName = leavingNameFinal,
                        type = com.feliz.medfamilia.data.model.ChatMessageType.SYSTEM.name,
                        text = "$leavingNameFinal abandonó la familia",
                        createdAt = nowLeave,
                        dateKey = leaveSysDateKey,
                        systemAction = "MEMBER_LEFT",
                        systemEventKey = leaveSysEventId
                    )
                )
            }
            tx.delete(familyRef.collection("members").document(uid))
            FamilySuccessionResult(family, members, me, successor)
        }.await()

        // Solo sus propios tratamientos se desvinculan; los de otros autores
        // permanecen en la familia bajo la propiedad de su creador.
        detachTreatmentsFromFamily(
            familyId = familyId,
            family = result.family,
            onlyOwnerUid = uid,
            knownTreatments = treatmentsToDetach
        )
        updateUserFamilyId(uid, "", removedFamilyId = familyId)

        val memberName = UserDisplayNameResolver.resolveDisplayName(
            candidateName = result.leaving.name,
            knownUid = uid,
            resolvedProfiles = mapOf(uid to runCatching { getUserName(uid) }.getOrDefault(""))
        )
        saveAuditLog(
            action = "leave_family",
            entityType = "family_member",
            entityId = uid,
            entityName = memberName,
            familyId = familyId,
            reason = reason,
            beforeState = "rol=${result.leaving.role}; propietario=${uid == FamilySuccessionPolicy.ownerId(result.family)}",
            afterState = "fuera de la familia",
            details = "Salida voluntaria; registros historicos, autoria y auditorias conservados."
        )
        if (result.successorUid.isNotBlank()) {
            val successorName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = runCatching { getUserName(result.successorUid) }.getOrDefault(""),
                knownUid = result.successorUid
            )
            val ownerPresent = FamilySuccessionPolicy.activeMembers(result.members)
                .any { it.uid == FamilySuccessionPolicy.ownerId(result.family) }
            val ownershipTransferred = FamilySuccessionPolicy.isOwner(result.family, uid) || !ownerPresent
            saveAuditLog(
                action = if (ownershipTransferred) "transfer_admin" else "promote_admin",
                entityType = "family",
                entityId = familyId,
                entityName = result.family.name,
                familyId = familyId,
                reason = reason,
                beforeState = "propietario anterior: $memberName",
                afterState = if (ownershipTransferred)
                    "nuevo propietario: $successorName; chat incluido"
                else "nuevo administrador: $successorName; propiedad sin cambios",
                details = if (ownershipTransferred)
                    "Sucesion administrativa automatica al salir $memberName. Nuevo propietario: $successorName."
                else
                    "Ultimo administrador saliente. $successorName fue promovido a administrador; la propiedad se conserva."
            )
            notifyFamilyMembers(
                familyId = familyId,
                message = if (ownershipTransferred)
                    "$memberName salio de la familia. $successorName es ahora el propietario administrativo."
                else
                    "$memberName salio de la familia. $successorName ahora es administrador.",
                type = "family",
                targetRoute = "family",
                // El autor de la salida ya no pertenece a la familia; las reglas
                // no le permiten crear notificaciones familiares. Se entregan
                // como personales para que cada integrante pueda leerlas.
                deliverAsPersonal = true
            )
        }
    }

    /** Transferencia voluntaria de propiedad realizada por el propietario. */
    suspend fun transferFamilyOwnership(familyId: String, targetUid: String, reason: String = "") {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val familyRef = db.collection("families").document(familyId)
        val members = getFamilyMembers(familyId)
        val result = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            if (family.deleted) throw Exception("La familia ya no esta activa.")
            if (!FamilySuccessionPolicy.isOwner(family, actorUid)) {
                throw SecurityException("Solo el propietario puede transferir la administracion.")
            }
            val target = members.firstOrNull { it.uid == targetUid }
                ?: throw Exception("El integrante destino no pertenece a la familia.")
            tx.update(familyRef, mapOf(
                "ownerId" to targetUid,
                "chatOwnerId" to targetUid
            ))
            tx.update(familyRef.collection("members").document(targetUid), mapOf("role" to "admin"))
            FamilyRemovalResult(family, target)
        }.await()
        val targetName = UserDisplayNameResolver.resolveDisplayName(
            candidateName = result.target.name,
            knownUid = targetUid,
            resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("")
        saveAuditLog(
            action = "transfer_admin",
            entityType = "family",
            entityId = familyId,
            entityName = result.family.name,
            familyId = familyId,
            reason = reason,
            beforeState = "propietario anterior: $actorName",
            afterState = "nuevo propietario: $targetName; chat incluido",
            details = "Transferencia voluntaria de administracion familiar y del chat a $targetName."
        )
        notifyFamilyMembers(
            familyId = familyId,
            message = "La administracion de la familia y del chat fue transferida a $targetName.",
            type = "family",
            targetRoute = "family",
            excludeUid = actorUid
        )
    }

    /**
     * Eliminacion LOGICA de la familia.
     *
     * Desactiva el grupo y su chat, revoca accesos y convierte los tratamientos
     * compartidos en privados del creador original. No borra historiales,
     * administraciones, reportes ni auditorias.
     */
    suspend fun deleteFamily(familyId: String, reason: String = "") {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val family = getFamily(familyId) ?: throw Exception("Familia no encontrada")
        if (family.deleted) return
        if (!TreatmentPolicies.canDeleteFamily(family, actorUid)) {
            throw SecurityException("Solo el propietario puede eliminar la familia.")
        }
        val members = getFamilyMembers(familyId)
        val familyRef = db.collection("families").document(familyId)

        // Notificar antes de revocar el acceso.
        notifyFamilyMembers(
            familyId = familyId,
            message = "La familia ${family.name} fue desactivada. Tus registros historicos y tratamientos privados se conservan.",
            type = "family",
            targetRoute = "notifications",
            deliverAsPersonal = true
        )

        // Primero se marca la familia como eliminada (borrado logico). A partir
        // de ese momento las reglas permiten al propietario desvincular los
        // tratamientos compartidos sin apropiarse de la autoria de otros.
        val batch = db.batch()
        batch.update(familyRef, mapOf(
            "deleted" to true,
            "deletionReason" to reason,
            "deletedAt" to System.currentTimeMillis(),
            "deletedBy" to actorUid,
            "chatActive" to false,
            "activeMemberCount" to 0,
            "inviteRevoked" to true,
            "updatedAt" to System.currentTimeMillis()
        ))
        batch.commit().await()

        rewriteTreatmentsForFamilyDeletion(familyId, family)

        // Con la familia marcada como eliminada, se revocan los accesos y se
        // eliminan las membresias operativas conservando el historial medico.
        val cleanup = db.batch()
        for (member in members) {
            cleanup.set(
                db.collection("users").document(member.uid),
                mapOf("familyId" to ""),
                SetOptions.merge()
            )
            cleanup.delete(familyRef.collection("members").document(member.uid))
        }
        cleanup.commit().await()

        getCurrentUserId()?.let { uid ->
            runCatching { updateUserFamilyId(uid, "", removedFamilyId = familyId) }
        }

        saveAuditLog(
            action = "delete_family",
            entityType = "family",
            entityId = familyId,
            entityName = family.name,
            familyId = familyId,
            reason = reason,
            beforeState = "deleted=false; miembros=${members.size}",
            afterState = "deleted=true; chatActive=false",
            details = "Familia desactivada logicamente. Tratamientos compartidos desvinculados y convertidos en privados; historiales medicos conservados."
        )
    }

    /**
     * Desvincula tratamientos de una familia sin duplicarlos ni crear registros.
     * El tratamiento conserva id, creador, propietario, fechas e historial.
     */
    private suspend fun getAllFamilyTreatments(familyId: String): List<Treatment> {
        return try {
            db.collection("treatments")
                .whereEqualTo("familyId", familyId)
                .get().await()
                .toObjects(Treatment::class.java)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllFamilyTreatments query failed", e)
            emptyList()
        }
    }

    private suspend fun detachTreatmentsFromFamily(
        familyId: String,
        family: Family,
        onlyOwnerUid: String? = null,
        knownTreatments: List<Treatment>? = null
    ) {
        val treatments = knownTreatments ?: getAllFamilyTreatments(familyId)
        for (t in treatments) {
            // La autoria original determina que tratamientos se desvinculan al
            // salir un integrante y a quien pertenecen como registros privados.
            val creatorUid = t.createdBy.ifBlank { TreatmentPolicies.ownerId(t) }
            if (onlyOwnerUid != null && creatorUid != onlyOwnerUid) continue
            val policyOwner = creatorUid.ifBlank { family.createdBy }
            val detached = TreatmentPolicies.privatize(
                t.copy(
                    ownerId = policyOwner,
                    createdBy = t.createdBy.ifBlank { policyOwner }
                )
            )
            try {
                // Consultar registros dependientes con familyId explícito ANTES de cambiar
                // el tratamiento padre a personal, evitando PERMISSION_DENIED silenciosos.
                val snapshot = snapshotTreatmentRecordsForDetach(t.treatmentId, familyId)
                db.collection("treatments").document(t.treatmentId).update(
                    mapOf(
                        "familyId" to detached.familyId,
                        "userId" to detached.userId,
                        "ownerId" to detached.ownerId,
                        "createdBy" to detached.createdBy
                    )
                ).await()
                // La relacion familiar tambien se retira de los registros
                // dependientes: el historial y configuracion se conservan, pero dejan
                // de estar expuestos a los integrantes de la familia anterior.
                val report = applyDetachSnapshot(snapshot)
                if (report.hasFailures || snapshot.queryErrors.isNotEmpty()) {
                    Log.w(
                        "FirebaseRepo",
                        "detachTreatmentRecords partial for ${t.treatmentId}: queryErrors=${snapshot.queryErrors} " +
                            "tm=${report.tmUpdated}/${report.tmFailed} sched=${report.scheduleUpdated}/${report.scheduleFailed} " +
                            "log=${report.logUpdated}/${report.logFailed} mov=${report.movUpdated}/${report.movFailed}"
                    )
                }
                saveAuditLog(
                    action = "unlink_treatment",
                    entityType = "treatment",
                    entityId = t.treatmentId,
                    entityName = t.nombre,
                    familyId = familyId,
                    beforeState = "compartido con la familia ${family.name}",
                    afterState = "privado de su creador",
                    details = "Tratamiento desvinculado de la familia; ${report.tmUpdated} med(s), ${report.scheduleUpdated} horario(s), ${report.logUpdated} registro(s) conservados sin duplicar."
                )
            } catch (e: Exception) {
                Log.e("FirebaseRepo", "detach treatment ${t.treatmentId} failed", e)
            }
        }
    }

    private data class DetachSnapshot(
        val treatmentId: String,
        val previousFamilyId: String,
        val tmRefs: List<com.google.firebase.firestore.DocumentReference> = emptyList(),
        val scheduleRefs: List<com.google.firebase.firestore.DocumentReference> = emptyList(),
        val logRefs: List<com.google.firebase.firestore.DocumentReference> = emptyList(),
        val movementRefsToDetach: List<com.google.firebase.firestore.DocumentReference> = emptyList(),
        val movKeptInFamily: Int = 0,
        val queryErrors: List<String> = emptyList()
    )

    private data class DetachRecordsReport(
        val tmUpdated: Int = 0,
        val tmFailed: Int = 0,
        val scheduleUpdated: Int = 0,
        val scheduleFailed: Int = 0,
        val logUpdated: Int = 0,
        val logFailed: Int = 0,
        val movUpdated: Int = 0,
        val movKeptInFamily: Int = 0,
        val movFailed: Int = 0
    ) {
        val hasFailures: Boolean
            get() = tmFailed > 0 || scheduleFailed > 0 || logFailed > 0 || movFailed > 0
    }

    /**
     * Consulta los registros dependientes de un tratamiento usando siempre `whereEqualTo("familyId", previousFamilyId)`
     * para cumplir las reglas de Firestore. No modifica documentos ni toca `medications` o existencias.
     */
    private suspend fun snapshotTreatmentRecordsForDetach(
        treatmentId: String,
        previousFamilyId: String
    ): DetachSnapshot {
        val cleanTid = treatmentId.trim()
        val cleanFam = previousFamilyId.trim()
        if (cleanTid.isEmpty() || cleanFam.isEmpty()) {
            return DetachSnapshot(cleanTid, cleanFam)
        }
        val queryErrors = mutableListOf<String>()

        val treatMedDocs = try {
            db.collection("treatment_medications")
                .whereEqualTo("treatmentId", cleanTid)
                .whereEqualTo("familyId", cleanFam)
                .get().await()
                .documents
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "snapshot treatment_medications failed for $cleanTid/$cleanFam", e)
            queryErrors += "medicamentos: ${e.message}"
            emptyList()
        }

        val tmIdsSet = treatMedDocs.mapNotNull { doc ->
            doc.getString("medicationId")?.trim()?.ifBlank { doc.id } ?: doc.id.takeIf { it.isNotBlank() }
        }.toSet()

        val logDocs = try {
            db.collection("medication_log")
                .whereEqualTo("treatmentId", cleanTid)
                .whereEqualTo("familyId", cleanFam)
                .get().await()
                .documents
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "snapshot medication_log failed for $cleanTid/$cleanFam", e)
            queryErrors += "registros: ${e.message}"
            emptyList()
        }

        val movDocs = try {
            db.collection("stock_movements")
                .whereEqualTo("treatmentId", cleanTid)
                .whereEqualTo("familyId", cleanFam)
                .get().await()
                .documents
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "snapshot stock_movements failed for $cleanTid/$cleanFam", e)
            queryErrors += "movimientos: ${e.message}"
            emptyList()
        }

        // Conserva en la familia los movimientos cuya ficha en inventario sigue siendo familiar,
        // para no ocultar el historial físico del inventario de la familia.
        val invScopeCache = mutableMapOf<String, String?>()
        val movRefsToDetach = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        var movKeptInFamily = 0
        movDocs.forEach { doc ->
            val movMedId = doc.getString("medicationId").orEmpty().trim()
            val keepInFamily = if (movMedId.isNotBlank() && movMedId !in tmIdsSet) {
                val invFam = invScopeCache.getOrPut(movMedId) {
                    try {
                        val medSnap = db.collection("medications").document(movMedId).get().await()
                        if (medSnap.exists()) medSnap.getString("familyId")?.trim().orEmpty() else ""
                    } catch (e: Exception) {
                        // Si no se puede confirmar el ámbito (ej. permiso restringido), conservar en familia.
                        cleanFam
                    }
                }
                invFam == cleanFam
            } else false
            if (keepInFamily) {
                movKeptInFamily++
            } else {
                movRefsToDetach += doc.reference
            }
        }

        val scheduleRefs = mutableListOf<com.google.firebase.firestore.DocumentReference>()
        tmIdsSet.forEach { medId ->
            try {
                db.collection("medication_schedule")
                    .whereEqualTo("medicationId", medId)
                    .whereEqualTo("familyId", cleanFam)
                    .get().await()
                    .documents
                    .forEach { scheduleRefs += it.reference }
            } catch (e: Exception) {
                Log.e("FirebaseRepo", "snapshot medication_schedule failed for $medId/$cleanFam", e)
                queryErrors += "horarios ($medId): ${e.message}"
            }
        }

        return DetachSnapshot(
            treatmentId = cleanTid,
            previousFamilyId = cleanFam,
            tmRefs = treatMedDocs.map { it.reference }.distinctBy { it.path },
            scheduleRefs = scheduleRefs.distinctBy { it.path },
            logRefs = logDocs.map { it.reference }.distinctBy { it.path },
            movementRefsToDetach = movRefsToDetach.distinctBy { it.path },
            movKeptInFamily = movKeptInFamily,
            queryErrors = queryErrors
        )
    }

    private suspend fun updateFamilyIdToPersonal(
        refs: List<com.google.firebase.firestore.DocumentReference>,
        label: String
    ): Pair<Int, Int> {
        if (refs.isEmpty()) return 0 to 0
        var updated = 0
        var failed = 0
        refs.chunked(400).forEach { chunk ->
            try {
                val batch = db.batch()
                chunk.forEach { ref -> batch.update(ref, "familyId", "") }
                batch.commit().await()
                updated += chunk.size
            } catch (batchErr: Exception) {
                Log.w("FirebaseRepo", "Batch detach $label failed, retrying per doc: ${batchErr.message}")
                chunk.forEach { ref ->
                    try {
                        ref.update("familyId", "").await()
                        updated++
                    } catch (docErr: Exception) {
                        Log.e("FirebaseRepo", "Detach $label failed for ${ref.path}", docErr)
                        failed++
                    }
                }
            }
        }
        return updated to failed
    }

    /**
     * Limpia únicamente el campo `familyId` en los registros previamente consultados para que
     * recuperen su visibilidad personal sin borrar medicamentos, dosis, horarios ni historial.
     */
    private suspend fun applyDetachSnapshot(snapshot: DetachSnapshot): DetachRecordsReport {
        val (tmOk, tmFail) = updateFamilyIdToPersonal(snapshot.tmRefs, "treatment_medications")
        val (schOk, schFail) = updateFamilyIdToPersonal(snapshot.scheduleRefs, "medication_schedule")
        val (logOk, logFail) = updateFamilyIdToPersonal(snapshot.logRefs, "medication_log")
        val (movOk, movFail) = updateFamilyIdToPersonal(snapshot.movementRefsToDetach, "stock_movements")
        return DetachRecordsReport(
            tmUpdated = tmOk,
            tmFailed = tmFail,
            scheduleUpdated = schOk,
            scheduleFailed = schFail,
            logUpdated = logOk,
            logFailed = logFail,
            movUpdated = movOk,
            movKeptInFamily = snapshot.movKeptInFamily,
            movFailed = movFail
        )
    }

    private suspend fun rewriteTreatmentsForFamilyDeletion(familyId: String, family: Family) {
        detachTreatmentsFromFamily(familyId, family)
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
            val normalized = FamilyGovernancePolicy.normalizeInviteCode(code)
            if (normalized.isBlank()) return null
            // 1. Buscar primero en el índice de códigos normalizados.
            val codeDoc = db.collection("family_invite_codes").document(normalized).get().await()
            if (codeDoc.exists()) {
                val revoked = codeDoc.getBoolean("revoked") ?: false
                val famId = codeDoc.getString("familyId").orEmpty()
                if (!revoked && famId.isNotBlank()) {
                    val fam = getFamily(famId)
                    if (fam != null && !fam.deleted && !fam.inviteRevoked) return fam
                }
                return null
            }
            // 2. Retrocompatibilidad con familias antiguas no migradas.
            val result = db.collection("families")
                .whereEqualTo("inviteCode", normalized)
                .limit(1)
                .get().await()
            result.toObjects(Family::class.java).firstOrNull { !it.deleted && !it.inviteRevoked }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "lookupFamilyByInviteCode failed", e)
            null
        }
    }

    suspend fun updateInviteCode(familyId: String, newCode: String) {
        val norm = FamilyGovernancePolicy.normalizeInviteCode(newCode)
        db.collection("families").document(familyId)
            .update("inviteCode", norm).await()
    }

    private suspend fun discoverCandidateFamilyIds(uid: String, user: User): List<String> {
        val baseIds = (listOf(user.familyId) + user.familyIds).filter { it.isNotBlank() }
        val ownedByCreator = runCatching {
            db.collection("families").whereEqualTo("createdBy", uid).get().await()
                .documents.map { it.id }
        }.getOrDefault(emptyList())
        val ownedByOwner = runCatching {
            db.collection("families").whereEqualTo("ownerId", uid).get().await()
                .documents.map { it.id }
        }.getOrDefault(emptyList())
        return (baseIds + ownedByCreator + ownedByOwner)
            .filter { it.isNotBlank() }
            .distinct()
    }

    suspend fun getUserFamilies(): List<Family> {
        val uid = getCurrentUserId() ?: return emptyList()
        val user = getUser(uid) ?: return emptyList()
        val candidateIds = discoverCandidateFamilyIds(uid, user)
        if (candidateIds.isEmpty()) return emptyList()

        val activeFamilies = mutableListOf<Family>()
        for (fid in candidateIds) {
            val fam = getFamily(fid) ?: continue
            if (fam.deleted) continue
            val isMember = runCatching {
                db.collection("families").document(fid)
                    .collection("members").document(uid)
                    .get().await().exists()
            }.getOrDefault(false)
            if (isMember) {
                activeFamilies += fam
            }
        }
        val missingCachedIds = activeFamilies.map { it.familyId }
            .filter { it.isNotBlank() && it !in user.familyIds }
        if (missingCachedIds.isNotEmpty()) {
            runCatching {
                db.collection("users").document(uid)
                    .set(
                        mapOf("familyIds" to FieldValue.arrayUnion(*missingCachedIds.toTypedArray())),
                        SetOptions.merge()
                    ).await()
            }
        }
        return activeFamilies.distinctBy { it.familyId }
            .sortedByDescending { it.familyId == user.familyId }
    }

    suspend fun setActiveFamily(familyId: String) {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val memberExists = db.collection("families").document(familyId)
            .collection("members").document(uid).get().await().exists()
        if (!memberExists) throw SecurityException("No perteneces a esa familia.")
        db.collection("users").document(uid)
            .set(
                mapOf(
                    "familyId" to familyId,
                    "familyIds" to FieldValue.arrayUnion(familyId)
                ),
                SetOptions.merge()
            ).await()
    }

    suspend fun createFamily(
        name: String,
        description: String = "",
        maxMembers: Int = FamilyGovernancePolicy.DEFAULT_MAX_MEMBERS,
        requireJoinApproval: Boolean = false
    ): Family {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        FamilyGovernancePolicy.validateFamilyName(name)?.let { throw IllegalArgumentException(it) }
        FamilyGovernancePolicy.validateFamilyDescription(description)?.let { throw IllegalArgumentException(it) }
        FamilyGovernancePolicy.validateMaxMembers(maxMembers, 1)?.let { throw IllegalArgumentException(it) }

        val trimmedName = name.trim()
        val trimmedDescription = description.trim()
        val creatorName = runCatching { getUserName(uid) }.getOrDefault("").ifBlank { "Administrador" }
        val familyRef = db.collection("families").document()
        val familyId = familyRef.id
        val userRef = db.collection("users").document(uid)

        repeat(6) { attempt ->
            val now = System.currentTimeMillis()
            val publicId = FamilyGovernancePolicy.generatePublicFamilyId()
            val inviteCode = FamilyGovernancePolicy.generateInviteCode()
            val inviteToken = FamilyGovernancePolicy.generateInviteToken()
            val inviteLink = FamilyGovernancePolicy.buildInviteLink(inviteToken)

            val publicIdRef = db.collection("family_public_ids").document(publicId)
            val codeRef = db.collection("family_invite_codes").document(inviteCode)
            val inviteRef = db.collection("family_invites").document(inviteToken)
            val memberRef = familyRef.collection("members").document(uid)

            val family = Family(
                familyId = familyId,
                publicId = publicId,
                name = trimmedName,
                description = trimmedDescription,
                createdBy = uid,
                ownerId = uid,
                inviteCode = inviteCode,
                inviteToken = inviteToken,
                inviteLink = inviteLink,
                inviteExpiresAt = null,
                inviteRevoked = false,
                maxMembers = maxMembers,
                activeMemberCount = 1,
                requireJoinApproval = requireJoinApproval,
                createdAt = now,
                updatedAt = now,
                chatOwnerId = uid,
                chatActive = true
            )
            val invitation = FamilyInvitation(
                inviteId = inviteToken,
                familyId = familyId,
                familyPublicId = publicId,
                familyName = trimmedName,
                code = inviteCode,
                token = inviteToken,
                link = inviteLink,
                createdByUid = uid,
                createdByName = creatorName,
                createdAt = now,
                expiresAt = null,
                revoked = false,
                maxUses = 0,
                usedCount = 0,
                status = "ACTIVE"
            )
            val member = FamilyMember(
                uid = uid,
                role = FamilyGovernancePolicy.ROLE_ADMIN,
                name = creatorName,
                joinedAt = now,
                addedBy = uid
            )

            try {
                db.runTransaction { tx ->
                    val pubSnap = tx.get(publicIdRef)
                    val codeSnap = tx.get(codeRef)
                    val invSnap = tx.get(inviteRef)
                    val userSnap = tx.get(userRef)

                    if (pubSnap.exists() || codeSnap.exists() || invSnap.exists()) {
                        throw IllegalStateException("COLLISION_RETRY")
                    }

                    @Suppress("UNCHECKED_CAST")
                    val existingIds = (userSnap.get("familyIds") as? List<String>).orEmpty()
                        .filter { it.isNotBlank() }
                    val mergedIds = (existingIds + familyId).distinct()

                    tx.set(familyRef, family)
                    tx.set(memberRef, member)
                    tx.set(
                        publicIdRef,
                        mapOf(
                            "publicId" to publicId,
                            "familyId" to familyId,
                            "createdBy" to uid,
                            "createdAt" to now
                        )
                    )
                    tx.set(
                        codeRef,
                        mapOf(
                            "code" to inviteCode,
                            "inviteId" to inviteToken,
                            "familyId" to familyId,
                            "revoked" to false,
                            "createdByUid" to uid,
                            "createdAt" to now
                        )
                    )
                    tx.set(inviteRef, invitation)
                    tx.set(
                        userRef,
                        mapOf(
                            "familyId" to familyId,
                            "familyIds" to mergedIds
                        ),
                        SetOptions.merge()
                    )
                }.await()

                saveAuditLog(
                    action = "create_family",
                    entityType = "family",
                    entityId = familyId,
                    entityName = trimmedName,
                    familyId = familyId,
                    afterState = "publicId=$publicId; maxMembers=$maxMembers; owner=$uid",
                    details = "Familia creada con identificador único ($publicId), código seguro, enlace exclusivo y límite de $maxMembers integrantes."
                )
                return family
            } catch (e: IllegalStateException) {
                if (e.message != "COLLISION_RETRY" || attempt == 5) throw e
            }
        }
        throw Exception("No se pudo generar identificadores únicos para la familia. Intenta nuevamente.")
    }

    /**
     * Migración compatible e idempotente para familias antiguas creadas antes de
     * la incorporación de publicId, enlace exclusivo y capacidad configurable.
     * No modifica integrantes existentes ni elimina datos históricos.
     */
    suspend fun ensureFamilyGovernanceMigrated(
        familyId: String,
        knownMembers: List<FamilyMember>? = null
    ): Family? {
        val uid = getCurrentUserId() ?: return getFamily(familyId)
        val family = getFamily(familyId) ?: return null
        if (family.deleted) return family
        val members = knownMembers ?: getFamilyMembers(familyId)
        val actualCount = members.size.coerceAtLeast(1)

        if (!FamilyGovernancePolicy.needsLegacyMigration(family, actualCount)) {
            return family
        }
        val myRole = members.firstOrNull { it.uid == uid }?.role.orEmpty()
        if (!FamilyGovernancePolicy.isAdminRole(myRole)) {
            // Solo un administrador actualiza el documento oficial; la UI igual muestra conteo real.
            return family.copy(
                maxMembers = FamilyGovernancePolicy.effectiveMaxMembers(family),
                activeMemberCount = actualCount
            )
        }

        val familyRef = db.collection("families").document(familyId)
        val now = System.currentTimeMillis()
        val actorName = runCatching { getUserName(uid) }.getOrDefault("").ifBlank { "Administrador" }

        var chosenPublicId = family.publicId
        var chosenCode = FamilyGovernancePolicy.normalizeInviteCode(family.inviteCode)
            .takeIf { it.isNotBlank() && it != family.familyId }
            ?: FamilyGovernancePolicy.generateInviteCode()
        var chosenToken = family.inviteToken.takeIf { it.isNotBlank() && it != family.familyId }
            ?: FamilyGovernancePolicy.generateInviteToken()
        var chosenLink = family.inviteLink.ifBlank { FamilyGovernancePolicy.buildInviteLink(chosenToken) }
        val chosenMax = FamilyGovernancePolicy.effectiveMaxMembers(family).coerceAtLeast(actualCount)

        for (attempt in 0 until 5) {
            if (chosenPublicId.isBlank() || (attempt > 0 && family.publicId.isBlank())) {
                chosenPublicId = FamilyGovernancePolicy.generatePublicFamilyId()
            }
            if (attempt > 0 && (family.inviteCode.isBlank() || family.inviteCode == family.familyId)) {
                chosenCode = FamilyGovernancePolicy.generateInviteCode()
            }
            if (attempt > 0 && (family.inviteToken.isBlank() || family.inviteToken == family.familyId)) {
                chosenToken = FamilyGovernancePolicy.generateInviteToken()
                chosenLink = FamilyGovernancePolicy.buildInviteLink(chosenToken)
            }

            val publicIdRef = db.collection("family_public_ids").document(chosenPublicId)
            val codeRef = db.collection("family_invite_codes").document(chosenCode)
            val inviteRef = db.collection("family_invites").document(chosenToken)

            try {
                db.runTransaction { tx ->
                    val pubSnap = tx.get(publicIdRef)
                    val codeSnap = tx.get(codeRef)
                    val invSnap = tx.get(inviteRef)

                    if (pubSnap.exists() && pubSnap.getString("familyId") != familyId) {
                        throw IllegalStateException("COLLISION_RETRY")
                    }
                    if (codeSnap.exists() && codeSnap.getString("familyId") != familyId) {
                        throw IllegalStateException("COLLISION_RETRY")
                    }
                    if (invSnap.exists() && invSnap.getString("familyId") != familyId) {
                        throw IllegalStateException("COLLISION_RETRY")
                    }

                    tx.update(
                        familyRef,
                        mapOf(
                            "publicId" to chosenPublicId,
                            "inviteCode" to chosenCode,
                            "inviteToken" to chosenToken,
                            "inviteLink" to chosenLink,
                            "maxMembers" to chosenMax,
                            "activeMemberCount" to actualCount,
                            "updatedAt" to now
                        )
                    )
                    if (!pubSnap.exists()) {
                        tx.set(
                            publicIdRef,
                            mapOf(
                                "publicId" to chosenPublicId,
                                "familyId" to familyId,
                                "createdBy" to (family.createdBy.ifBlank { uid }),
                                "createdAt" to now
                            )
                        )
                    }
                    if (!codeSnap.exists()) {
                        tx.set(
                            codeRef,
                            mapOf(
                                "code" to chosenCode,
                                "inviteId" to chosenToken,
                                "familyId" to familyId,
                                "revoked" to family.inviteRevoked,
                                "createdByUid" to uid,
                                "createdAt" to now
                            )
                        )
                    }
                    if (!invSnap.exists()) {
                        tx.set(
                            inviteRef,
                            FamilyInvitation(
                                inviteId = chosenToken,
                                familyId = familyId,
                                familyPublicId = chosenPublicId,
                                familyName = family.name,
                                code = chosenCode,
                                token = chosenToken,
                                link = chosenLink,
                                createdByUid = uid,
                                createdByName = actorName,
                                createdAt = now,
                                expiresAt = family.inviteExpiresAt,
                                revoked = family.inviteRevoked,
                                maxUses = 0,
                                usedCount = 0,
                                status = if (family.inviteRevoked) "REVOKED" else "ACTIVE"
                            )
                        )
                    }
                }.await()

                return getFamily(familyId)
            } catch (e: IllegalStateException) {
                if (e.message != "COLLISION_RETRY") {
                    Log.e("FirebaseRepo", "ensureFamilyGovernanceMigrated failed", e)
                    break
                } else if (attempt == 4) {
                    Log.e("FirebaseRepo", "ensureFamilyGovernanceMigrated retry exhausted", e)
                }
            } catch (e: Exception) {
                Log.e("FirebaseRepo", "ensureFamilyGovernanceMigrated failed", e)
                break
            }
        }
        return getFamily(familyId)
    }

    suspend fun updateFamilyProfile(
        familyId: String,
        name: String,
        description: String,
        avatarMode: String,
        avatarUrl: String,
        avatarStyle: String,
        avatarSeed: String,
        avatarColorHex: String
    ): Family {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        FamilyGovernancePolicy.validateFamilyName(name)?.let { throw IllegalArgumentException(it) }
        FamilyGovernancePolicy.validateFamilyDescription(description)?.let { throw IllegalArgumentException(it) }

        val cleanMode = com.feliz.medfamilia.util.FamilyAvatarPolicy.normalizeMode(avatarMode)
        val cleanUrl = if (cleanMode == com.feliz.medfamilia.util.FamilyAvatarPolicy.MODE_IMAGE) avatarUrl.trim() else ""
        val cleanStyle = if (cleanMode == com.feliz.medfamilia.util.FamilyAvatarPolicy.MODE_IMAGE) avatarStyle.trim() else ""
        val cleanSeed = if (cleanMode == com.feliz.medfamilia.util.FamilyAvatarPolicy.MODE_IMAGE) avatarSeed.trim() else ""
        val cleanColor = avatarColorHex.trim().uppercase(java.util.Locale.ROOT)
        com.feliz.medfamilia.util.FamilyAvatarPolicy.validateSelection(
            avatarMode = cleanMode,
            avatarUrl = cleanUrl,
            avatarStyle = cleanStyle,
            avatarSeed = cleanSeed,
            avatarColorHex = cleanColor
        ).getOrThrow()

        val trimmedName = name.trim()
        val trimmedDesc = description.trim()
        val familyRef = db.collection("families").document(familyId)
        val memberRef = familyRef.collection("members").document(actorUid)
        val now = System.currentTimeMillis()

        val previous = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val actor = tx.get(memberRef).toObject(FamilyMember::class.java)
            if (!com.feliz.medfamilia.util.FamilyAvatarPolicy.canEditFamilyIdentity(family, actor, actorUid, now)) {
                throw SecurityException("Solo el creador o un administrador designado puede editar la información de esta familia.")
            }
            if (family.deleted) throw Exception("La familia no está activa.")

            tx.update(
                familyRef,
                mapOf(
                    "name" to trimmedName,
                    "description" to trimmedDesc,
                    "avatarMode" to cleanMode,
                    "avatarUrl" to cleanUrl,
                    "avatarStyle" to cleanStyle,
                    "avatarSeed" to cleanSeed,
                    "avatarColorHex" to cleanColor,
                    "updatedAt" to now
                )
            )
            family
        }.await()

        runCatching {
            db.collection("family_chats").document(familyId).set(
                mapOf(
                    "familyId" to familyId,
                    "familyName" to trimmedName,
                    "updatedAt" to now
                ),
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
        }.onFailure {
            Log.w("FirebaseRepo", "Sync family_chats name after updateFamilyProfile failed: ${it.message}")
        }

        saveAuditLog(
            action = "update_family_profile",
            entityType = "family",
            entityId = familyId,
            entityName = trimmedName,
            familyId = familyId,
            beforeState = "nombre=${previous.name}; avatarMode=${previous.avatarMode}",
            afterState = "nombre=$trimmedName; avatarMode=$cleanMode",
            details = "Identidad y avatar de la familia actualizados."
        )
        return getFamily(familyId) ?: previous.copy(
            name = trimmedName,
            description = trimmedDesc,
            avatarMode = cleanMode,
            avatarUrl = cleanUrl,
            avatarStyle = cleanStyle,
            avatarSeed = cleanSeed,
            avatarColorHex = cleanColor,
            updatedAt = now
        )
    }

    suspend fun updateFamilySettings(
        familyId: String,
        name: String,
        description: String,
        maxMembers: Int,
        requireJoinApproval: Boolean,
        requireTreatmentShareApproval: Boolean? = null,
        allowSelfTreatmentShareApproval: Boolean? = null
    ): Family {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        FamilyGovernancePolicy.validateFamilyName(name)?.let { throw IllegalArgumentException(it) }
        FamilyGovernancePolicy.validateFamilyDescription(description)?.let { throw IllegalArgumentException(it) }

        val members = getFamilyMembers(familyId)
        val trimmedName = name.trim()
        val trimmedDesc = description.trim()
        val familyRef = db.collection("families").document(familyId)
        val memberRef = familyRef.collection("members").document(actorUid)
        val now = System.currentTimeMillis()

        val previous = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val actor = tx.get(memberRef).toObject(FamilyMember::class.java)
            if (!com.feliz.medfamilia.util.FamilyAvatarPolicy.canEditFamilyIdentity(family, actor, actorUid, now)) {
                throw SecurityException("Solo el creador o un administrador designado puede modificar la configuración de esta familia.")
            }
            if (family.deleted) throw Exception("La familia no está activa.")

            val realActive = maxOf(members.size, family.activeMemberCount)
            FamilyGovernancePolicy.validateMaxMembers(maxMembers, realActive)?.let {
                throw IllegalArgumentException(it)
            }

            val actorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, actor, now)
            if (allowSelfTreatmentShareApproval != null &&
                allowSelfTreatmentShareApproval != family.allowSelfTreatmentShareApproval &&
                !actorCtx.isPrimaryAdmin
            ) {
                throw SecurityException("Solo el administrador principal puede habilitar o deshabilitar la auto-aprobación.")
            }

            val resolvedShareApproval = requireTreatmentShareApproval ?: family.requireTreatmentShareApproval
            val resolvedSelfApproval = allowSelfTreatmentShareApproval ?: family.allowSelfTreatmentShareApproval
            tx.update(
                familyRef,
                mapOf(
                    "name" to trimmedName,
                    "description" to trimmedDesc,
                    "maxMembers" to maxMembers,
                    "activeMemberCount" to members.size.coerceAtLeast(1),
                    "requireJoinApproval" to requireJoinApproval,
                    "requireTreatmentShareApproval" to resolvedShareApproval,
                    "allowSelfTreatmentShareApproval" to resolvedSelfApproval,
                    "updatedAt" to now
                )
            )
            family
        }.await()

        runCatching {
            db.collection("family_chats").document(familyId).set(
                mapOf(
                    "familyId" to familyId,
                    "familyName" to trimmedName,
                    "updatedAt" to now
                ),
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
        }

        val prevPolicyLabel = if (previous.requireTreatmentShareApproval) "Aprobación requerida" else "Incorporación automática"
        val newShareVal = requireTreatmentShareApproval ?: previous.requireTreatmentShareApproval
        val newSelfVal = allowSelfTreatmentShareApproval ?: previous.allowSelfTreatmentShareApproval
        val nextPolicyLabel = if (newShareVal) "Aprobación requerida (autoAprobacion=$newSelfVal)" else "Incorporación automática"

        saveAuditLog(
            action = "update_family_settings",
            entityType = "family",
            entityId = familyId,
            entityName = trimmedName,
            familyId = familyId,
            beforeState = "nombre=${previous.name}; limite=${previous.maxMembers}; tratamientos=$prevPolicyLabel",
            afterState = "nombre=$trimmedName; limite=$maxMembers; ingreso=$requireJoinApproval; tratamientos=$nextPolicyLabel",
            details = "Configuración familiar y política de tratamientos actualizadas."
        )
        return getFamily(familyId) ?: previous.copy(
            name = trimmedName,
            description = trimmedDesc,
            maxMembers = maxMembers,
            requireJoinApproval = requireJoinApproval,
            requireTreatmentShareApproval = newShareVal,
            allowSelfTreatmentShareApproval = newSelfVal,
            updatedAt = now
        )
    }

    suspend fun getFamilyInvitations(familyId: String): List<FamilyInvitation> {
        return try {
            val snap = db.collection("family_invites")
                .whereEqualTo("familyId", familyId)
                .get().await()
            val now = System.currentTimeMillis()
            snap.toObjects(FamilyInvitation::class.java)
                .map { inv ->
                    inv.copy(status = FamilyGovernancePolicy.resolveInviteDisplayStatus(inv, now))
                }
                .sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getFamilyInvitations failed", e)
            emptyList()
        }
    }

    suspend fun createOrRegenerateFamilyInvitation(
        familyId: String,
        expiryDays: Int? = 30,
        maxUses: Int = 0,
        revokePreviousActive: Boolean = true
    ): FamilyInvitation {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("").ifBlank { "Administrador" }
        val familyRef = db.collection("families").document(familyId)
        val actorMemberRef = familyRef.collection("members").document(actorUid)

        val previousInvites = if (revokePreviousActive) {
            runCatching {
                db.collection("family_invites")
                    .whereEqualTo("familyId", familyId)
                    .get().await()
                    .toObjects(FamilyInvitation::class.java)
                    .filter { !it.revoked }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        repeat(6) { attempt ->
            val now = System.currentTimeMillis()
            val expiresAt = expiryDays?.takeIf { it > 0 }?.let { now + it * 86_400_000L }
            val newCode = FamilyGovernancePolicy.generateInviteCode()
            val newToken = FamilyGovernancePolicy.generateInviteToken()
            val newLink = FamilyGovernancePolicy.buildInviteLink(newToken)

            val newCodeRef = db.collection("family_invite_codes").document(newCode)
            val newInviteRef = db.collection("family_invites").document(newToken)

            try {
                val created = db.runTransaction { tx ->
                    val fam = tx.get(familyRef).toObject(Family::class.java)
                        ?: throw Exception("Familia no encontrada")
                    val actorRole = tx.get(actorMemberRef).getString("role").orEmpty()
                    if (!FamilyGovernancePolicy.canManageInvitations(actorRole)) {
                        throw SecurityException("Solo los administradores pueden generar o regenerar invitaciones.")
                    }
                    if (fam.deleted) throw Exception("La familia ya no está activa.")
                    if (tx.get(newCodeRef).exists() || tx.get(newInviteRef).exists()) {
                        throw IllegalStateException("COLLISION_RETRY")
                    }

                    // Leer antiguas referencias antes de escribir si corresponde revocar.
                    val oldInviteSnaps = previousInvites.map { prev ->
                        val invDocRef = db.collection("family_invites").document(prev.inviteId)
                        val prevNorm = FamilyGovernancePolicy.normalizeInviteCode(prev.code)
                        val cRef = if (prevNorm.isNotBlank()) db.collection("family_invite_codes").document(prevNorm) else null
                        Triple(invDocRef, tx.get(invDocRef), cRef?.let { Pair(it, tx.get(it)) })
                    }

                    for ((invDocRef, invSnap, codePair) in oldInviteSnaps) {
                        if (invSnap.exists()) {
                            tx.update(
                                invDocRef,
                                mapOf(
                                    "revoked" to true,
                                    "revokedAt" to now,
                                    "revokedByUid" to actorUid,
                                    "revocationReason" to "Reemplazada por nueva invitación",
                                    "status" to "REVOKED"
                                )
                            )
                        }
                        if (codePair != null && codePair.second.exists()) {
                            tx.update(codePair.first, mapOf("revoked" to true, "revokedAt" to now))
                        }
                    }

                    val effectivePublicId = fam.publicId.ifBlank { FamilyGovernancePolicy.generatePublicFamilyId() }
                    val invitation = FamilyInvitation(
                        inviteId = newToken,
                        familyId = familyId,
                        familyPublicId = effectivePublicId,
                        familyName = fam.name,
                        code = newCode,
                        token = newToken,
                        link = newLink,
                        createdByUid = actorUid,
                        createdByName = actorName,
                        createdAt = now,
                        expiresAt = expiresAt,
                        revoked = false,
                        maxUses = maxUses.coerceAtLeast(0),
                        usedCount = 0,
                        status = "ACTIVE"
                    )

                    tx.set(newInviteRef, invitation)
                    tx.set(
                        newCodeRef,
                        mapOf(
                            "code" to newCode,
                            "inviteId" to newToken,
                            "familyId" to familyId,
                            "revoked" to false,
                            "createdByUid" to actorUid,
                            "createdAt" to now
                        )
                    )
                    tx.update(
                        familyRef,
                        mapOf(
                            "publicId" to effectivePublicId,
                            "inviteCode" to newCode,
                            "inviteToken" to newToken,
                            "inviteLink" to newLink,
                            "inviteExpiresAt" to expiresAt,
                            "inviteRevoked" to false,
                            "updatedAt" to now
                        )
                    )
                    invitation
                }.await()

                saveAuditLog(
                    action = if (revokePreviousActive) "regenerate_invite" else "create_invite",
                    entityType = "family_invite",
                    entityId = created.inviteId,
                    entityName = created.familyName,
                    familyId = familyId,
                    afterState = "code=${created.code}; maxUses=${created.maxUses}; expiresAt=${created.expiresAt}",
                    details = "Nueva invitación familiar generada con código y enlace exclusivos."
                )
                return created
            } catch (e: IllegalStateException) {
                if (e.message != "COLLISION_RETRY" || attempt == 5) throw e
            }
        }
        throw Exception("No se pudo generar una invitación única. Intenta nuevamente.")
    }

    suspend fun revokeFamilyInvitation(
        familyId: String,
        inviteId: String,
        revokeAllActive: Boolean = false,
        reason: String = "Revocada por administrador"
    ) {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val familyRef = db.collection("families").document(familyId)
        val actorMemberRef = familyRef.collection("members").document(actorUid)
        val now = System.currentTimeMillis()

        val targets = if (revokeAllActive) {
            db.collection("family_invites")
                .whereEqualTo("familyId", familyId)
                .get().await()
                .toObjects(FamilyInvitation::class.java)
                .filter { !it.revoked }
        } else {
            val single = db.collection("family_invites").document(inviteId).get().await()
                .toObject(FamilyInvitation::class.java)
            listOfNotNull(single)
        }

        db.runTransaction { tx ->
            val fam = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val actorRole = tx.get(actorMemberRef).getString("role").orEmpty()
            if (!FamilyGovernancePolicy.canManageInvitations(actorRole)) {
                throw SecurityException("Solo los administradores pueden revocar invitaciones.")
            }

            val refs = targets.map { target ->
                val invRef = db.collection("family_invites").document(target.inviteId)
                val normCode = FamilyGovernancePolicy.normalizeInviteCode(target.code)
                val cRef = if (normCode.isNotBlank()) db.collection("family_invite_codes").document(normCode) else null
                Triple(target, Pair(invRef, tx.get(invRef)), cRef?.let { Pair(it, tx.get(it)) })
            }

            for ((target, invPair, codePair) in refs) {
                if (target.familyId != familyId) continue
                if (invPair.second.exists()) {
                    tx.update(
                        invPair.first,
                        mapOf(
                            "revoked" to true,
                            "revokedAt" to now,
                            "revokedByUid" to actorUid,
                            "revocationReason" to reason,
                            "status" to "REVOKED"
                        )
                    )
                }
                if (codePair != null && codePair.second.exists()) {
                    tx.update(codePair.first, mapOf("revoked" to true, "revokedAt" to now))
                }
            }

            val revokesPrimary = revokeAllActive ||
                targets.any { it.token == fam.inviteToken || it.inviteId == fam.inviteToken || it.code == fam.inviteCode }
            if (revokesPrimary) {
                tx.update(
                    familyRef,
                    mapOf(
                        "inviteRevoked" to true,
                        "updatedAt" to now
                    )
                )
            }
        }.await()

        saveAuditLog(
            action = "revoke_invite",
            entityType = "family_invite",
            entityId = inviteId,
            entityName = familyId,
            familyId = familyId,
            reason = reason,
            afterState = if (revokeAllActive) "todas las invitaciones revocadas" else "invitacion $inviteId revocada",
            details = "Invitación/enlace familiar revocado."
        )
    }

    suspend fun previewInvitation(rawInput: String): InvitationPreviewResult {
        val uid = getCurrentUserId().orEmpty()
        val parsed = FamilyGovernancePolicy.parseInviteInput(rawInput)
        if (parsed == ParsedInviteInput.EmptyOrInvalid) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.NOT_FOUND,
                title = "Formato inválido",
                message = "Ingresa un código de invitación válido o un enlace de invitación de MedFamily."
            )
        }

        var invitation: FamilyInvitation? = null
        var family: Family? = null

        when (parsed) {
            is ParsedInviteInput.ByToken -> {
                val invDoc = db.collection("family_invites").document(parsed.token).get().await()
                if (invDoc.exists()) {
                    invitation = invDoc.toObject(FamilyInvitation::class.java)
                } else {
                    val q = db.collection("family_invites")
                        .whereEqualTo("token", parsed.token)
                        .limit(1).get().await()
                    invitation = q.toObjects(FamilyInvitation::class.java).firstOrNull()
                }
                if (invitation != null && invitation.familyId.isNotBlank()) {
                    family = getFamily(invitation.familyId)
                }
            }
            is ParsedInviteInput.ByCode -> {
                val codeDoc = db.collection("family_invite_codes").document(parsed.normalizedCode).get().await()
                if (codeDoc.exists()) {
                    val invId = codeDoc.getString("inviteId").orEmpty()
                    val fid = codeDoc.getString("familyId").orEmpty()
                    val codeRevoked = codeDoc.getBoolean("revoked") ?: false
                    if (invId.isNotBlank()) {
                        invitation = db.collection("family_invites").document(invId).get().await()
                            .toObject(FamilyInvitation::class.java)
                    }
                    if (codeRevoked && invitation != null && !invitation.revoked) {
                        invitation = invitation.copy(revoked = true, status = "REVOKED")
                    }
                    if (fid.isNotBlank()) {
                        family = getFamily(fid)
                    }
                } else {
                    // Retrocompatibilidad con familias antiguas cuyo código no esté indexado aún.
                    val q = db.collection("families")
                        .whereEqualTo("inviteCode", parsed.normalizedCode)
                        .limit(1).get().await()
                    family = q.toObjects(Family::class.java).firstOrNull()
                }
            }
            ParsedInviteInput.EmptyOrInvalid -> Unit
        }

        if (family == null) {
            return FamilyGovernancePolicy.validateInvitationEligibility(
                family = null,
                invitation = invitation,
                actualMemberCount = 0,
                userId = uid,
                alreadyMember = false
            )
        }

        val members = getFamilyMembers(family.familyId)
        val realCount = maxOf(members.size, family.activeMemberCount)
        val alreadyMember = uid.isNotBlank() && members.any { it.uid == uid }

        return FamilyGovernancePolicy.validateInvitationEligibility(
            family = family,
            invitation = invitation,
            actualMemberCount = realCount,
            userId = uid,
            alreadyMember = alreadyMember
        )
    }

    /**
     * Aceptación transaccional y concurrente de una invitación.
     * Si dos solicitudes llegan simultáneamente al último espacio disponible,
     * Firestore aborta la segunda y garantiza que no se exceda maxMembers.
     */
    suspend fun acceptInvitation(
        inviteId: String? = null,
        legacyFamilyId: String? = null,
        source: String = "code"
    ): Family {
        val uid = getCurrentUserId() ?: throw SecurityException("Debes iniciar sesión antes de unirte a una familia.")
        val currentUser = auth.currentUser
        if (currentUser != null && !currentUser.isEmailVerified) {
            throw SecurityException("Debes verificar tu correo electrónico antes de unirte a una familia.")
        }

        val userName = runCatching { getUserName(uid) }.getOrDefault("").ifBlank {
            currentUser?.displayName?.ifBlank { currentUser.email.orEmpty() }.orEmpty()
        }.ifBlank { "Integrante" }

        val targetInviteId = inviteId?.trim().orEmpty()
        val inviteRef = if (targetInviteId.isNotBlank()) {
            db.collection("family_invites").document(targetInviteId)
        } else null

        val resolvedFamilyId = if (inviteRef != null) {
            val invSnap = inviteRef.get().await().toObject(FamilyInvitation::class.java)
                ?: throw InvalidInvitationException("La invitación no existe o ya no está disponible.")
            invSnap.familyId
        } else {
            legacyFamilyId?.trim().orEmpty()
        }
        if (resolvedFamilyId.isBlank()) {
            throw InvalidInvitationException("No se pudo identificar la familia de destino.")
        }

        val familyRef = db.collection("families").document(resolvedFamilyId)
        val memberRef = familyRef.collection("members").document(uid)
        val acceptanceRef = inviteRef?.collection("acceptances")?.document(uid)
        val now = System.currentTimeMillis()

        val joinedFamily = db.runTransaction { tx ->
            val familySnap = tx.get(familyRef)
            val family = familySnap.toObject(Family::class.java)
                ?: throw InvalidInvitationException("La familia no existe.")
            val memberSnap = tx.get(memberRef)
            val invite = inviteRef?.let { tx.get(it).toObject(FamilyInvitation::class.java) }

            if (inviteRef != null && invite == null) {
                throw InvalidInvitationException("La invitación no existe.")
            }

            val currentActive = family.activeMemberCount.coerceAtLeast(0)
            val validation = FamilyGovernancePolicy.validateInvitationEligibility(
                family = family,
                invitation = invite,
                actualMemberCount = currentActive,
                userId = uid,
                alreadyMember = memberSnap.exists(),
                nowMillis = now
            )

            when (validation.status) {
                InviteValidationStatus.VALID -> Unit
                InviteValidationStatus.FAMILY_FULL -> throw FamilyCapacityFullException()
                else -> throw InvalidInvitationException(validation.message)
            }

            if (family.requireJoinApproval && source != "approval") {
                throw IllegalStateException("REQUIRE_APPROVAL")
            }

            val newMember = FamilyMember(
                uid = uid,
                role = FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER,
                name = userName,
                joinedAt = now,
                addedBy = invite?.createdByUid ?: family.ownerId,
                inviteId = invite?.inviteId.orEmpty()
            )
            tx.set(memberRef, newMember)
            tx.update(
                familyRef,
                mapOf(
                    "activeMemberCount" to (currentActive + 1),
                    "updatedAt" to now
                )
            )
            if (inviteRef != null && invite != null) {
                val nextUsed = invite.usedCount + 1
                val nextStatus = if (invite.maxUses > 0 && nextUsed >= invite.maxUses) "USED" else "ACTIVE"
                tx.update(
                    inviteRef,
                    mapOf(
                        "usedCount" to nextUsed,
                        "acceptedByUids" to FieldValue.arrayUnion(uid),
                        "lastAcceptedByUid" to uid,
                        "lastAcceptedAt" to now,
                        "status" to nextStatus
                    )
                )
                if (acceptanceRef != null) {
                    tx.set(
                        acceptanceRef,
                        FamilyInvitationAcceptance(
                            acceptanceId = uid,
                            inviteId = invite.inviteId,
                            familyId = resolvedFamilyId,
                            uid = uid,
                            userName = userName,
                            acceptedAt = now,
                            source = source
                        )
                    )
                }
            }
            family.copy(activeMemberCount = currentActive + 1)
        }.await()

        updateUserFamilyId(uid, joinedFamily.familyId)

        saveAuditLog(
            action = "accept_invite",
            entityType = "family_invite",
            entityId = targetInviteId.ifBlank { joinedFamily.familyId },
            entityName = joinedFamily.name,
            familyId = joinedFamily.familyId,
            afterState = "uid=$uid; source=$source; members=${joinedFamily.activeMemberCount}/${FamilyGovernancePolicy.effectiveMaxMembers(joinedFamily)}",
            details = "$userName se incorporó a la familia mediante $source."
        )
        notifyFamilyMembers(
            familyId = joinedFamily.familyId,
            message = "$userName se ha unido a la familia ${joinedFamily.name}.",
            type = "family",
            targetRoute = "family",
            excludeUid = uid
        )
        emitChatSystemEvent(
            familyId = joinedFamily.familyId,
            actorUid = uid,
            actorName = userName,
            actionType = "MEMBER_JOINED",
            text = "$userName se unió a la familia",
            eventKey = "join_${uid}_${now / 1000L}",
            timestampMillis = now
        )
        return joinedFamily
    }

    suspend fun requestToJoinWithInvite(
        familyId: String,
        inviteId: String,
        note: String = ""
    ): FamilyJoinRequest {
        val uid = getCurrentUserId() ?: throw SecurityException("Debes iniciar sesión para solicitar acceso.")
        val user = getUser(uid)
        val family = getFamily(familyId) ?: throw InvalidInvitationException("Familia no encontrada.")
        val requestId = "${familyId}_$uid"
        val req = FamilyJoinRequest(
            requestId = requestId,
            familyId = familyId,
            familyName = family.name,
            inviteId = inviteId,
            uid = uid,
            userName = user?.nombre?.ifBlank { user.username }.orEmpty().ifBlank { "Usuario" },
            userEmail = user?.email.orEmpty(),
            status = "PENDING",
            createdAt = System.currentTimeMillis(),
            note = note.trim()
        )
        db.collection("family_join_requests").document(requestId).set(req).await()
        saveAuditLog(
            action = "request_join_family",
            entityType = "family_join_request",
            entityId = requestId,
            entityName = req.userName,
            familyId = familyId,
            details = "Solicitud de incorporación pendiente de aprobación administrativa."
        )
        return req
    }

    suspend fun getPendingJoinRequests(familyId: String): List<FamilyJoinRequest> {
        return try {
            db.collection("family_join_requests")
                .whereEqualTo("familyId", familyId)
                .get().await()
                .toObjects(FamilyJoinRequest::class.java)
                .filter { it.status == "PENDING" }
                .sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getPendingJoinRequests failed", e)
            emptyList()
        }
    }

    suspend fun reviewJoinRequest(familyId: String, requestId: String, approve: Boolean) {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val reqRef = db.collection("family_join_requests").document(requestId)
        val familyRef = db.collection("families").document(familyId)
        val actorMemberRef = familyRef.collection("members").document(actorUid)
        val now = System.currentTimeMillis()

        val request = reqRef.get().await().toObject(FamilyJoinRequest::class.java)
            ?: throw Exception("Solicitud no encontrada.")
        if (request.familyId != familyId) throw SecurityException("La solicitud no pertenece a esta familia.")

        val memberRef = familyRef.collection("members").document(request.uid)
        val inviteRef = if (request.inviteId.isNotBlank()) {
            db.collection("family_invites").document(request.inviteId)
        } else null

        db.runTransaction { tx ->
            val fam = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val actorRole = tx.get(actorMemberRef).getString("role").orEmpty()
            if (!FamilyGovernancePolicy.canManageInvitations(actorRole)) {
                throw SecurityException("Solo los administradores pueden aprobar o rechazar solicitudes.")
            }
            val currentReq = tx.get(reqRef).toObject(FamilyJoinRequest::class.java)
                ?: throw Exception("Solicitud no encontrada.")
            if (currentReq.status != "PENDING") {
                throw IllegalStateException("Esta solicitud ya fue atendida.")
            }

            if (!approve) {
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to "REJECTED",
                        "reviewedByUid" to actorUid,
                        "reviewedAt" to now
                    )
                )
                return@runTransaction
            }

            val existingMember = tx.get(memberRef)
            val invite = inviteRef?.let { tx.get(it).toObject(FamilyInvitation::class.java) }
            val currentActive = fam.activeMemberCount.coerceAtLeast(0)
            val max = FamilyGovernancePolicy.effectiveMaxMembers(fam)
            if (existingMember.exists()) {
                tx.update(reqRef, mapOf("status" to "APPROVED", "reviewedByUid" to actorUid, "reviewedAt" to now))
                return@runTransaction
            }
            if (currentActive >= max) {
                throw FamilyCapacityFullException()
            }

            tx.set(
                memberRef,
                FamilyMember(
                    uid = request.uid,
                    role = FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER,
                    name = request.userName,
                    joinedAt = now,
                    addedBy = actorUid,
                    inviteId = request.inviteId
                )
            )
            tx.update(familyRef, mapOf("activeMemberCount" to (currentActive + 1), "updatedAt" to now))
            tx.update(reqRef, mapOf("status" to "APPROVED", "reviewedByUid" to actorUid, "reviewedAt" to now))
            if (inviteRef != null && invite != null) {
                tx.update(
                    inviteRef,
                    mapOf(
                        "usedCount" to (invite.usedCount + 1),
                        "acceptedByUids" to FieldValue.arrayUnion(request.uid),
                        "lastAcceptedByUid" to request.uid,
                        "lastAcceptedAt" to now
                    )
                )
            }
        }.await()

        if (approve) {
            updateUserFamilyId(request.uid, familyId)
            notifyFamilyMembers(
                familyId = familyId,
                message = "${request.userName} fue admitido en la familia.",
                type = "family",
                targetRoute = "family",
                excludeUid = actorUid
            )
            val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador").ifBlank { "Administrador" }
            emitChatSystemEvent(
                familyId = familyId,
                actorUid = actorUid,
                actorName = actorName,
                actionType = "MEMBER_JOINED",
                text = "${request.userName.ifBlank { "Un integrante" }} se unió a la familia",
                eventKey = "approve_join_${request.uid}_${now / 1000L}",
                timestampMillis = now
            )
        }
        saveAuditLog(
            action = if (approve) "approve_join_request" else "reject_join_request",
            entityType = "family_join_request",
            entityId = requestId,
            entityName = request.userName,
            familyId = familyId,
            details = if (approve) "Solicitud de ingreso aprobada." else "Solicitud de ingreso rechazada."
        )
    }

    suspend fun updateFamilyMemberRole(familyId: String, targetUid: String, newRole: String) {
        val actorUid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()

        val result = db.runTransaction { tx ->
            val family = tx.get(familyRef).toObject(Family::class.java)
                ?: throw Exception("Familia no encontrada")
            val actor = tx.get(actorRef).toObject(FamilyMember::class.java)
                ?: throw SecurityException("No perteneces a la familia.")
            val target = tx.get(targetRef).toObject(FamilyMember::class.java)
                ?: throw Exception("El integrante no existe.")

            if (!FamilyGovernancePolicy.canChangeMemberRole(family, actor, actorUid, target, newRole)) {
                throw SecurityException("No tienes permisos para asignar o modificar este rol administrativo.")
            }

            val (nextProfile, basePerms) = when (newRole) {
                FamilyGovernancePolicy.ROLE_ADMIN ->
                    FamilyPermissionProfile.DESIGNATED_ADMIN to FamilyPermissions.designatedAdmin()
                FamilyGovernancePolicy.ROLE_MEMBER_READONLY ->
                    FamilyPermissionProfile.READ_ONLY to FamilyPermissions.readOnly()
                else ->
                    FamilyPermissionProfile.OPERATIONAL to FamilyPermissions.operational()
            }
            val (_, safePerms) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
                family = family,
                actorUid = actorUid,
                requestedProfile = nextProfile,
                requestedPerms = basePerms
            )
            tx.update(
                targetRef,
                mapOf(
                    "role" to newRole,
                    "permissionProfile" to nextProfile.name,
                    "permissions" to safePerms.toBooleanMap(),
                    "permissionsUpdatedAt" to now,
                    "permissionsUpdatedBy" to actorUid
                )
            )
            Triple(family, target.role, target.name)
        }.await()

        val family = result.first
        val prevRole = result.second
        val targetName = UserDisplayNameResolver.resolveDisplayName(
            candidateName = result.third,
            knownUid = targetUid,
            resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador")
        val actionKey = when {
            newRole == FamilyGovernancePolicy.ROLE_ADMIN -> "designate_admin"
            prevRole == FamilyGovernancePolicy.ROLE_ADMIN -> "revoke_admin"
            else -> "change_member_role"
        }
        saveAuditLog(
            action = actionKey,
            entityType = "family_member",
            entityId = targetUid,
            entityName = targetName,
            familyId = familyId,
            beforeState = prevRole,
            afterState = newRole,
            details = "Rol familiar actualizado por $actorName: ${FamilyGovernancePolicy.roleDisplayLabel(prevRole)} -> ${FamilyGovernancePolicy.roleDisplayLabel(newRole)}."
        )
        // Notifica directamente al integrante afectado
        saveNotification(
            AppNotification(
                id = UUID.randomUUID().toString(),
                userId = targetUid,
                familyId = familyId,
                type = "family",
                targetRoute = "family_permissions/$familyId",
                mensaje = when {
                    newRole == FamilyGovernancePolicy.ROLE_ADMIN ->
                        "$actorName te designó como Administrador en ${family.name}."
                    prevRole == FamilyGovernancePolicy.ROLE_ADMIN ->
                        "$actorName actualizó tu rol en ${family.name} a ${FamilyGovernancePolicy.roleDisplayLabel(newRole)}."
                    else ->
                        "$actorName actualizó tu rol en ${family.name} a ${FamilyGovernancePolicy.roleDisplayLabel(newRole)}."
                },
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                createdAt = now
            )
        )
        // Notifica a los administradores de la familia sobre el cambio administrativo
        runCatching { getFamilyMembers(familyId) }.getOrDefault(emptyList())
            .filter { m ->
                m.uid.isNotBlank() &&
                    m.uid != actorUid &&
                    m.uid != targetUid &&
                    (FamilySuccessionPolicy.isOwner(family, m.uid) ||
                        FamilySuccessionPolicy.isCreator(family, m.uid) ||
                        m.role == FamilyGovernancePolicy.ROLE_ADMIN)
            }
            .forEach { admin ->
                saveNotification(
                    AppNotification(
                        id = UUID.randomUUID().toString(),
                        userId = admin.uid,
                        familyId = familyId,
                        type = "family",
                        targetRoute = "family",
                        mensaje = "$actorName cambió el rol de $targetName a ${FamilyGovernancePolicy.roleDisplayLabel(newRole)} en ${family.name}.",
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        createdAt = now
                    )
                )
            }
        emitChatSystemEvent(
            familyId = familyId,
            actorUid = actorUid,
            actorName = actorName,
            actionType = "MEMBER_ROLE_CHANGED",
            text = "$actorName cambió el rol de $targetName a ${FamilyGovernancePolicy.roleDisplayLabel(newRole)}",
            eventKey = "role_${targetUid}_${now / 1000L}",
            timestampMillis = now
        )
    }

    suspend fun designateFamilyAdmin(
        familyId: String,
        targetUid: String,
        customAdminPerms: FamilyPermissions = FamilyPermissions.designatedAdmin()
    ): Result<FamilyMember> {
        val actorUid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()
        return try {
            val txRes = db.runTransaction { tx ->
                val fam = tx.get(familyRef).toObject(Family::class.java)
                    ?: throw IllegalStateException("Familia no encontrada.")
                if (fam.deleted) throw IllegalStateException("La familia no está activa.")
                val actor = tx.get(actorRef).toObject(FamilyMember::class.java)
                    ?: throw SecurityException("No perteneces a esta familia.")
                val target = tx.get(targetRef).toObject(FamilyMember::class.java)
                    ?: throw IllegalStateException("Integrante no encontrado.")
                if (!FamilyPermissionsPolicy.canDesignateAdmin(fam, actor, target, actorUid, now)) {
                    throw SecurityException("No tienes autorización para designar administradores en esta familia.")
                }
                val (_, safePerms) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
                    family = fam,
                    actorUid = actorUid,
                    requestedProfile = FamilyPermissionProfile.DESIGNATED_ADMIN,
                    requestedPerms = customAdminPerms
                )
                val finalProfile = if (safePerms == FamilyPermissions.designatedAdmin()) {
                    FamilyPermissionProfile.DESIGNATED_ADMIN
                } else {
                    FamilyPermissionProfile.CUSTOM
                }
                tx.update(
                    targetRef,
                    mapOf(
                        "role" to FamilyGovernancePolicy.ROLE_ADMIN,
                        "permissionProfile" to finalProfile.name,
                        "permissions" to safePerms.toBooleanMap(),
                        "permissionsUpdatedAt" to now,
                        "permissionsUpdatedBy" to actorUid
                    )
                )
                val updated = target.copy(
                    role = FamilyGovernancePolicy.ROLE_ADMIN,
                    permissionProfile = finalProfile.name,
                    permissions = safePerms,
                    permissionsUpdatedAt = now,
                    permissionsUpdatedBy = actorUid
                )
                Triple(fam, target, updated)
            }.await()

            val fam = txRes.first
            val targetName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = txRes.second.name,
                knownUid = targetUid,
                resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
            )
            val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador principal")
            saveAuditLog(
                action = "designate_admin",
                entityType = "family_member",
                entityId = targetUid,
                entityName = targetName,
                familyId = familyId,
                beforeState = "rol=${txRes.second.role}; perfil=${txRes.second.permissionProfile}",
                afterState = "rol=admin; perfil=${txRes.third.permissionProfile}",
                details = "$targetName designado como Administrador en ${fam.name} por $actorName."
            )
            saveNotification(
                AppNotification(
                    id = UUID.randomUUID().toString(),
                    userId = targetUid,
                    familyId = familyId,
                    type = "family",
                    targetRoute = "family_permissions/$familyId",
                    mensaje = "$actorName te ha designado como Administrador en ${fam.name}.",
                    fecha = DateTimeUtils.getTodayString(),
                    hora = DateTimeUtils.getCurrentTimeString(),
                    createdAt = now
                )
            )
            emitChatSystemEvent(
                familyId = familyId,
                actorUid = actorUid,
                actorName = actorName,
                actionType = "MEMBER_ROLE_CHANGED",
                text = "$actorName designó a $targetName como Administrador",
                eventKey = "designate_admin_${targetUid}_${now / 1000L}",
                timestampMillis = now
            )
            Result.success(txRes.third)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeFamilyAdmin(
        familyId: String,
        targetUid: String,
        fallbackProfile: FamilyPermissionProfile = FamilyPermissionProfile.OPERATIONAL
    ): Result<FamilyMember> {
        val actorUid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val safeFallback = if (fallbackProfile == FamilyPermissionProfile.READ_ONLY) {
            FamilyPermissionProfile.READ_ONLY
        } else {
            FamilyPermissionProfile.OPERATIONAL
        }
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()
        return try {
            val txRes = db.runTransaction { tx ->
                val fam = tx.get(familyRef).toObject(Family::class.java)
                    ?: throw IllegalStateException("Familia no encontrada.")
                val actor = tx.get(actorRef).toObject(FamilyMember::class.java)
                    ?: throw SecurityException("No perteneces a esta familia.")
                val target = tx.get(targetRef).toObject(FamilyMember::class.java)
                    ?: throw IllegalStateException("Integrante no encontrado.")
                if (!FamilyPermissionsPolicy.canRevokeAdmin(fam, actor, target, actorUid, now)) {
                    throw SecurityException("Solo el administrador principal puede retirar funciones de administración.")
                }
                val preset = FamilyPermissionsPolicy.presetFor(safeFallback)
                val role = if (safeFallback == FamilyPermissionProfile.READ_ONLY) {
                    FamilyGovernancePolicy.ROLE_MEMBER_READONLY
                } else {
                    FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER
                }
                tx.update(
                    targetRef,
                    mapOf(
                        "role" to role,
                        "permissionProfile" to safeFallback.name,
                        "permissions" to preset.toBooleanMap(),
                        "permissionsUpdatedAt" to now,
                        "permissionsUpdatedBy" to actorUid
                    )
                )
                Triple(fam, target, target.copy(role = role, permissionProfile = safeFallback.name, permissions = preset))
            }.await()

            val fam = txRes.first
            val targetName = UserDisplayNameResolver.resolveDisplayName(
                candidateName = txRes.second.name,
                knownUid = targetUid,
                resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
            )
            val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador principal")
            saveAuditLog(
                action = "revoke_admin",
                entityType = "family_member",
                entityId = targetUid,
                entityName = targetName,
                familyId = familyId,
                beforeState = "rol=${txRes.second.role}; perfil=${txRes.second.permissionProfile}",
                afterState = "rol=${txRes.third.role}; perfil=${txRes.third.permissionProfile}",
                details = "Administración retirada a $targetName en ${fam.name} por $actorName."
            )
            saveNotification(
                AppNotification(
                    id = UUID.randomUUID().toString(),
                    userId = targetUid,
                    familyId = familyId,
                    type = "family",
                    targetRoute = "family",
                    mensaje = "$actorName modificó tu nivel en ${fam.name} a ${safeFallback.label}.",
                    fecha = DateTimeUtils.getTodayString(),
                    hora = DateTimeUtils.getCurrentTimeString(),
                    createdAt = now
                )
            )
            emitChatSystemEvent(
                familyId = familyId,
                actorUid = actorUid,
                actorName = actorName,
                actionType = "MEMBER_ROLE_CHANGED",
                text = "$actorName cambió el nivel de $targetName a ${safeFallback.label}",
                eventKey = "revoke_admin_${targetUid}_${now / 1000L}",
                timestampMillis = now
            )
            Result.success(txRes.third)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Resuelve permisos efectivos del usuario en una familia leyendo datos reales de Firestore. */
    suspend fun getEffectiveFamilyPermissions(
        familyId: String,
        uid: String? = getCurrentUserId()
    ): EffectiveFamilyPermissionContext {
        if (familyId.isBlank()) {
            return EffectiveFamilyPermissionContext(
                familyId = "",
                familyName = "",
                uid = uid.orEmpty(),
                profile = FamilyPermissionProfile.PRIMARY_ADMIN,
                effectiveRole = FamilyGovernancePolicy.ROLE_ADMIN,
                permissions = FamilyPermissions.fullPersonal(),
                isCreator = true,
                isOwner = true,
                isPrimaryAdmin = true
            )
        }
        val targetUid = uid?.takeIf { it.isNotBlank() } ?: return FamilyPermissionsPolicy.resolveEffectivePermissions(null, null)
        val family = getFamily(familyId)
        val member = runCatching {
            db.collection("families").document(familyId)
                .collection("members").document(targetUid)
                .get().await().toObject(FamilyMember::class.java)
        }.getOrNull()
        return FamilyPermissionsPolicy.resolveEffectivePermissions(family, member)
    }

    suspend fun getAllMyFamilyPermissions(): Map<String, EffectiveFamilyPermissionContext> {
        val uid = getCurrentUserId() ?: return emptyMap()
        val families = getUserFamilies()
        val result = mutableMapOf<String, EffectiveFamilyPermissionContext>()
        for (fam in families) {
            val member = runCatching {
                db.collection("families").document(fam.familyId)
                    .collection("members").document(uid)
                    .get().await().toObject(FamilyMember::class.java)
            }.getOrNull()
            result[fam.familyId] = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, member)
        }
        return result
    }

    suspend fun requireFamilyPermission(
        familyId: String,
        actionLabel: String,
        predicate: (FamilyPermissions) -> Boolean
    ): EffectiveFamilyPermissionContext {
        val uid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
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
        val ctx = getEffectiveFamilyPermissions(familyId, uid)
        if (ctx.familyName.isBlank() && getFamily(familyId) == null) {
            throw IllegalStateException("La familia no existe.")
        }
        if (ctx.isSuspended) {
            throw SecurityException("Tus permisos en esta familia están suspendidos temporalmente.")
        }
        if (!ctx.isPrimaryAdmin && !predicate(ctx.permissions)) {
            throw SecurityException("No cuentas con permiso en esta familia para: $actionLabel.")
        }
        return ctx
    }

    suspend fun updateMemberPermissions(
        familyId: String,
        targetUid: String,
        requestedProfile: FamilyPermissionProfile,
        requestedPermissions: FamilyPermissions
    ): FamilyMember {
        val actorUid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()

        val result = db.runTransaction { tx ->
            val fam = tx.get(familyRef).toObject(Family::class.java)
                ?: throw IllegalStateException("Familia no encontrada.")
            if (fam.deleted) throw IllegalStateException("La familia ya no está activa.")
            val actorMember = tx.get(actorRef).toObject(FamilyMember::class.java)
                ?: throw SecurityException("No perteneces a esta familia.")
            val targetMember = tx.get(targetRef).toObject(FamilyMember::class.java)
                ?: throw IllegalStateException("Integrante no encontrado en la familia.")

            if (!FamilyPermissionsPolicy.canManageMemberPermissions(fam, actorMember, targetMember, actorUid, now)) {
                throw SecurityException("No tienes autorización para modificar los permisos de este integrante.")
            }

            val (safeProfile, safePerms) = FamilyPermissionsPolicy.enforceNoUnauthorizedEscalation(
                fam, actorUid, requestedProfile, requestedPermissions
            )
            val finalProfile = if (safeProfile == FamilyPermissionProfile.CUSTOM) {
                FamilyPermissionsPolicy.detectMatchingProfile(safePerms)
            } else {
                safeProfile
            }
            val derivedRole = FamilyPermissionsPolicy.deriveLegacyRole(fam, targetUid, finalProfile, safePerms)
            val prevPerms = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, targetMember, now).permissions

            tx.update(
                targetRef,
                mapOf(
                    "role" to derivedRole,
                    "permissionProfile" to finalProfile.name,
                    "permissions" to safePerms.toBooleanMap(),
                    "permissionsUpdatedAt" to now,
                    "permissionsUpdatedBy" to actorUid
                )
            )
            Triple(
                targetMember.copy(
                    role = derivedRole,
                    permissionProfile = finalProfile.name,
                    permissions = safePerms,
                    permissionsUpdatedAt = now,
                    permissionsUpdatedBy = actorUid
                ),
                prevPerms,
                safePerms
            )
        }.await()

        val updatedMember = result.first
        val targetName = UserDisplayNameResolver.resolveDisplayName(
            candidateName = updatedMember.name,
            knownUid = targetUid,
            resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador")
        val famName = runCatching { getFamily(familyId)?.name.orEmpty() }.getOrDefault("la familia").ifBlank { "la familia" }
        val (beforeSum, afterSum) = FamilyPermissionsPolicy.summarizePermissionDiff(result.second, result.third)
        saveAuditLog(
            action = "update_member_permissions",
            entityType = "family_member",
            entityId = targetUid,
            entityName = targetName,
            familyId = familyId,
            beforeState = beforeSum,
            afterState = afterSum,
            details = "Permisos actualizados a perfil ${updatedMember.permissionProfile} para $targetName por $actorName."
        )
        // Notifica directamente al integrante afectado
        saveNotification(
            AppNotification(
                id = UUID.randomUUID().toString(),
                userId = targetUid,
                familyId = familyId,
                type = "family",
                targetRoute = "family_permissions/$familyId",
                mensaje = "$actorName actualizó tus permisos en $famName ($afterSum).",
                fecha = DateTimeUtils.getTodayString(),
                hora = DateTimeUtils.getCurrentTimeString(),
                createdAt = now
            )
        )
        emitChatSystemEvent(
            familyId = familyId,
            actorUid = actorUid,
            actorName = actorName,
            actionType = "MEMBER_PERMS_CHANGED",
            text = "$actorName modificó los permisos de $targetName",
            eventKey = "perms_${targetUid}_${now / 1000L}",
            timestampMillis = now
        )
        return updatedMember
    }

    suspend fun suspendMemberPermissions(
        familyId: String,
        targetUid: String,
        durationHours: Int?,
        reason: String
    ) {
        val actorUid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()
        val untilMillis = durationHours?.takeIf { it > 0 }?.let { now + it * 3_600_000L }

        val targetName = db.runTransaction { tx ->
            val fam = tx.get(familyRef).toObject(Family::class.java)
                ?: throw IllegalStateException("Familia no encontrada.")
            val actor = tx.get(actorRef).toObject(FamilyMember::class.java)
                ?: throw SecurityException("No perteneces a esta familia.")
            val target = tx.get(targetRef).toObject(FamilyMember::class.java)
                ?: throw IllegalStateException("Integrante no encontrado.")
            if (!FamilyPermissionsPolicy.canManageMemberPermissions(fam, actor, target, actorUid, now)) {
                throw SecurityException("No puedes suspender los permisos de este integrante.")
            }
            tx.update(
                targetRef,
                mapOf(
                    "permissionsSuspended" to true,
                    "suspendedUntil" to untilMillis,
                    "suspendedReason" to reason.trim(),
                    "suspendedByUid" to actorUid,
                    "suspendedAt" to now,
                    "permissionsUpdatedAt" to now,
                    "permissionsUpdatedBy" to actorUid
                )
            )
            target.name
        }.await().let { rawName ->
            UserDisplayNameResolver.resolveDisplayName(
                candidateName = rawName,
                knownUid = targetUid,
                resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
            )
        }

        saveAuditLog(
            action = "suspend_permissions",
            entityType = "family_member",
            entityId = targetUid,
            entityName = targetName,
            familyId = familyId,
            reason = reason.trim(),
            beforeState = "suspendido=false",
            afterState = if (untilMillis != null) "suspendido=true (temporal ${durationHours}h)" else "suspendido=true (indefinido)",
            details = "Permisos de $targetName suspendidos temporalmente."
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador").ifBlank { "Administrador" }
        emitChatSystemEvent(
            familyId = familyId,
            actorUid = actorUid,
            actorName = actorName,
            actionType = "MEMBER_PERMS_CHANGED",
            text = "$actorName suspendió los permisos de $targetName",
            eventKey = "susp_perms_${targetUid}_${now / 1000L}",
            timestampMillis = now
        )
    }

    suspend fun restoreMemberPermissions(familyId: String, targetUid: String) {
        val actorUid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
        val familyRef = db.collection("families").document(familyId)
        val actorRef = familyRef.collection("members").document(actorUid)
        val targetRef = familyRef.collection("members").document(targetUid)
        val now = System.currentTimeMillis()

        val targetName = db.runTransaction { tx ->
            val fam = tx.get(familyRef).toObject(Family::class.java)
                ?: throw IllegalStateException("Familia no encontrada.")
            val actor = tx.get(actorRef).toObject(FamilyMember::class.java)
                ?: throw SecurityException("No perteneces a esta familia.")
            val target = tx.get(targetRef).toObject(FamilyMember::class.java)
                ?: throw IllegalStateException("Integrante no encontrado.")
            if (!FamilyPermissionsPolicy.canManageMemberPermissions(fam, actor, target, actorUid, now)) {
                throw SecurityException("No puedes reactivar los permisos de este integrante.")
            }
            tx.update(
                targetRef,
                mapOf(
                    "permissionsSuspended" to false,
                    "suspendedUntil" to null,
                    "suspendedReason" to "",
                    "suspendedByUid" to "",
                    "suspendedAt" to null,
                    "permissionsUpdatedAt" to now,
                    "permissionsUpdatedBy" to actorUid
                )
            )
            target.name
        }.await().let { rawName ->
            UserDisplayNameResolver.resolveDisplayName(
                candidateName = rawName,
                knownUid = targetUid,
                resolvedProfiles = mapOf(targetUid to runCatching { getUserName(targetUid) }.getOrDefault(""))
            )
        }

        saveAuditLog(
            action = "restore_permissions",
            entityType = "family_member",
            entityId = targetUid,
            entityName = targetName,
            familyId = familyId,
            beforeState = "suspendido=true",
            afterState = "suspendido=false",
            details = "Permisos de $targetName restablecidos tras suspensión."
        )
        val actorName = runCatching { getUserName(actorUid) }.getOrDefault("Administrador").ifBlank { "Administrador" }
        emitChatSystemEvent(
            familyId = familyId,
            actorUid = actorUid,
            actorName = actorName,
            actionType = "MEMBER_PERMS_CHANGED",
            text = "$actorName restableció los permisos de $targetName",
            eventKey = "restore_perms_${targetUid}_${now / 1000L}",
            timestampMillis = now
        )
    }

    suspend fun resetMemberPermissions(
        familyId: String,
        targetUid: String,
        targetProfile: FamilyPermissionProfile = FamilyPermissionProfile.OPERATIONAL
    ): FamilyMember {
        restoreMemberPermissionsIfNeededSilently(familyId, targetUid)
        val preset = FamilyPermissionsPolicy.presetFor(targetProfile)
        return updateMemberPermissions(familyId, targetUid, targetProfile, preset)
    }

    private suspend fun restoreMemberPermissionsIfNeededSilently(familyId: String, targetUid: String) {
        val actorUid = getCurrentUserId() ?: return
        runCatching {
            val fam = getFamily(familyId) ?: return
            val actor = db.collection("families").document(familyId).collection("members").document(actorUid).get().await().toObject(FamilyMember::class.java)
            val target = db.collection("families").document(familyId).collection("members").document(targetUid).get().await().toObject(FamilyMember::class.java) ?: return
            if (target.permissionsSuspended && FamilyPermissionsPolicy.canManageMemberPermissions(fam, actor, target, actorUid)) {
                db.collection("families").document(familyId).collection("members").document(targetUid)
                    .update(
                        mapOf(
                            "permissionsSuspended" to false,
                            "suspendedUntil" to null,
                            "suspendedReason" to "",
                            "suspendedByUid" to "",
                            "suspendedAt" to null
                        )
                    ).await()
            }
        }
    }

    suspend fun saveFamily(family: Family) {
        val owner = family.ownerId.ifBlank { family.createdBy }
        val normalized = family.copy(
            ownerId = owner,
            chatOwnerId = family.chatOwnerId.ifBlank { owner },
            createdAt = if (family.createdAt > 0L) family.createdAt else System.currentTimeMillis()
        )
        db.collection("families").document(normalized.familyId).set(normalized).await()
    }

    suspend fun getUser(userId: String): User? {
        return try {
            Log.d("FirebaseRepo", "getUser: $userId")
            val doc = db.collection("users").document(userId).get().await()
            doc.toObject(User::class.java)?.let { parsed ->
                parsed.copy(userId = parsed.userId.ifBlank { doc.id })
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getUser failed", e)
            null
        }
    }

    suspend fun saveUser(user: User) {
        db.collection("users").document(user.userId).set(user).await()
        if (UserDisplayNameResolver.isValidDisplayName(user.nombre, user.userId)) {
            userNameCache[user.userId.trim()] = System.currentTimeMillis() to user.nombre.trim()
        } else {
            invalidateUserNameCache(user.userId)
        }
    }

    suspend fun updateUserFamilyId(
        userId: String,
        familyId: String,
        removedFamilyId: String = ""
    ) {
        if (familyId.isNotBlank()) {
            db.collection("users").document(userId)
                .set(
                    mapOf(
                        "familyId" to familyId,
                        "familyIds" to com.google.firebase.firestore.FieldValue.arrayUnion(familyId)
                    ),
                    SetOptions.merge()
                ).await()
        } else {
            val user = getUser(userId)
            val remaining = user?.familyIds.orEmpty()
                .filter { it.isNotBlank() && it != removedFamilyId }
                .distinct()
            val nextActive = remaining.firstOrNull().orEmpty()
            db.collection("users").document(userId)
                .set(
                    mapOf(
                        "familyId" to nextActive,
                        "familyIds" to remaining
                    ),
                    SetOptions.merge()
                ).await()
        }
    }

    suspend fun getAuthorizedFamiliesForChat(): List<Family> {
        return getUserFamilies().filter { it.chatActive }.distinctBy { it.familyId }
    }

    suspend fun getUserName(userId: String): String {
        val cleanUid = userId.trim()
        if (cleanUid.isEmpty()) return UserDisplayNameResolver.FALLBACK_UNNAMED
        val now = System.currentTimeMillis()
        userNameCache[cleanUid]?.let { (cachedAt, cachedName) ->
            if ((now - cachedAt) < USER_NAME_CACHE_TTL_MS &&
                UserDisplayNameResolver.isValidDisplayName(cachedName, cleanUid)
            ) {
                return cachedName
            }
        }
        return try {
            val doc = db.collection("users").document(cleanUid).get().await()
            if (doc.exists()) {
                val nombre = doc.getString("nombre")?.trim().orEmpty()
                if (UserDisplayNameResolver.isValidDisplayName(nombre, cleanUid)) {
                    userNameCache[cleanUid] = now to nombre
                    nombre
                } else {
                    invalidateUserNameCache(cleanUid)
                    UserDisplayNameResolver.FALLBACK_UNNAMED
                }
            } else {
                invalidateUserNameCache(cleanUid)
                UserDisplayNameResolver.FALLBACK_UNNAMED
            }
        } catch (e: Exception) {
            UserDisplayNameResolver.FALLBACK_UNNAMED
        }
    }

    suspend fun getUserNames(userIds: List<String>): Map<String, String> {
        val cleanIds = userIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return emptyMap()
        val now = System.currentTimeMillis()
        val result = mutableMapOf<String, String>()
        val missingIds = mutableListOf<String>()
        for (uid in cleanIds) {
            val cached = userNameCache[uid]
            if (cached != null &&
                (now - cached.first) < USER_NAME_CACHE_TTL_MS &&
                UserDisplayNameResolver.isValidDisplayName(cached.second, uid)
            ) {
                result[uid] = cached.second
            } else {
                missingIds.add(uid)
            }
        }
        if (missingIds.isEmpty()) return result
        return try {
            val chunks = missingIds.chunked(10)
            for (chunk in chunks) {
                val snapshot = db.collection("users")
                    .whereIn(FieldPath.documentId(), chunk)
                    .get().await()
                for (doc in snapshot.documents) {
                    val uid = doc.id.trim()
                    val nombre = doc.getString("nombre")?.trim().orEmpty()
                    if (UserDisplayNameResolver.isValidDisplayName(nombre, uid)) {
                        userNameCache[uid] = now to nombre
                        result[uid] = nombre
                    } else {
                        invalidateUserNameCache(uid)
                        result[uid] = UserDisplayNameResolver.FALLBACK_UNNAMED
                    }
                }
                for (uid in chunk) {
                    if (uid !in result) {
                        invalidateUserNameCache(uid)
                        result[uid] = UserDisplayNameResolver.FALLBACK_UNNAMED
                    }
                }
            }
            result
        } catch (e: Exception) {
            for (uid in missingIds) {
                result[uid] = UserDisplayNameResolver.FALLBACK_UNNAMED
            }
            result
        }
    }

    // â”€â”€â”€ MEDICATIONS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    private fun logFirestoreError(
        collection: String,
        operation: String,
        error: Throwable,
        contextInfo: String = ""
    ) {
        val code = (error as? FirebaseFirestoreException)?.code?.name ?: "NON_FIRESTORE"
        val suffix = if (contextInfo.isNotBlank()) " [$contextInfo]" else ""
        Log.e(
            "FirebaseRepo",
            "Firestore error | collection=$collection op=$operation type=${error.javaClass.simpleName} code=$code$suffix",
            error
        )
    }

    private fun describeFirestoreError(error: Throwable, fallback: String): String {
        val code = (error as? FirebaseFirestoreException)?.code
        return when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Sin permisos en Firestore para $fallback. Verifica tu membresía o rol familiar."
            FirebaseFirestoreException.Code.FAILED_PRECONDITION ->
                "Consulta de Firestore pendiente de índice o precondición para $fallback."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Servicio de datos temporalmente no disponible. Reintenta en unos segundos."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Tu sesión expiró. Inicia sesión nuevamente."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "No se pudo $fallback."
        }
    }

    private suspend fun resolveMedicationFamilyId(medicationId: String): String? {
        if (medicationId.isBlank()) return null
        val medFam = runCatching {
            val doc = db.collection("medications").document(medicationId).get().await()
            if (doc.exists()) doc.getString("familyId").orEmpty() else null
        }.getOrNull()
        if (medFam != null) return medFam
        return runCatching {
            val doc = db.collection("treatment_medications").document(medicationId).get().await()
            if (doc.exists()) doc.getString("familyId").orEmpty() else null
        }.getOrNull()
    }

    private val legacyShoppingLeakedKeys = listOf(
        "pendingInventoryUnits",
        "categoryEnum",
        "medicationItem"
    )

    private fun legacyShoppingCleanupFields(): Map<String, Any> =
        legacyShoppingLeakedKeys.associateWith { FieldValue.delete() }

    suspend fun getMedications(patientId: String, familyId: String): List<Medication> {
        return getMedicationsDetailed(patientId, familyId).getOrDefault(emptyList())
    }

    suspend fun getMedicationsDetailed(patientId: String, familyId: String): Result<List<Medication>> {
        return try {
            Log.d("FirebaseRepo", "getMedications: $patientId familyId=$familyId")
            if (familyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(familyId)
                val canView = ctx.isPrimaryAdmin || (
                    !ctx.isSuspended && (
                        ctx.permissions.medView ||
                        ctx.permissions.stockView ||
                        ctx.permissions.treatView ||
                        ctx.permissions.shopView
                    )
                )
                if (!canView) {
                    return Result.success(emptyList())
                }
            }
            var query = db.collection("medications")
                .whereEqualTo("patientId", patientId)
                .whereEqualTo("familyId", familyId)
                .whereEqualTo("activo", true)
            if (familyId.isBlank()) {
                val uid = getCurrentUserId() ?: return Result.success(emptyList())
                query = query.whereEqualTo("userId", uid)
            }
            val result = query.get().await()
            Result.success(result.toObjects(Medication::class.java))
        } catch (e: Exception) {
            logFirestoreError("medications", "getMedications", e, "patientId=$patientId familyId=$familyId")
            Result.failure(IllegalStateException(describeFirestoreError(e, "cargar medicamentos"), e))
        }
    }

    suspend fun getAllMedications(patientId: String): List<Medication> {
        return try {
            val uid = getCurrentUserId() ?: return emptyList()
            val combined = mutableListOf<Medication>()
            getMedicationsDetailed(patientId, "").onSuccess { combined.addAll(it) }

            val families = runCatching { getUserFamilies() }.getOrElse { err ->
                logFirestoreError("families", "getUserFamilies", err, "context=getAllMedications")
                emptyList()
            }
            families.forEach { fam ->
                if (fam.familyId.isBlank()) return@forEach
                getMedicationsDetailed(patientId, fam.familyId).onSuccess { combined.addAll(it) }
            }
            combined.distinctBy { it.medicationId }
        } catch (e: Exception) {
            logFirestoreError("medications", "getAllMedications", e, "patientId=$patientId")
            emptyList()
        }
    }

    suspend fun saveMedication(medication: Medication, isNew: Boolean = false) {
        val uid = getCurrentUserId() ?: throw IllegalStateException("Usuario no autenticado")
        if (medication.stockCantidad < 0.0) {
            throw IllegalArgumentException("Las existencias no pueden ser negativas.")
        }
        if (medication.stockMinimo < 0.0) {
            throw IllegalArgumentException("El stock mínimo no puede ser negativo.")
        }
        val existing = if (isNew) {
            null
        } else {
            db.collection("medications").document(medication.medicationId).get().await()
                .toObject(Medication::class.java)
        }
        if (existing != null && existing.familyId.trim() != medication.familyId.trim()) {
            throw SecurityException("No se puede cambiar el ámbito (personal/familiar) de un medicamento existente.")
        }
        val targetFamilyId = existing?.familyId ?: medication.familyId
        requireFamilyPermission(
            targetFamilyId,
            if (existing == null) "crear medicamentos" else "modificar medicamentos"
        ) { p ->
            if (existing == null) p.medCreate || p.stockCreateProduct else p.medEdit || p.stockEditProduct
        }
        val resolvedUserId = existing?.userId?.ifBlank { medication.userId }?.ifBlank { uid }
            ?: medication.userId.ifBlank { uid }
        val dedupCandidates = getMedications(medication.patientId.ifBlank { "paciente_principal" }, targetFamilyId)
        val duplicate = com.feliz.medfamilia.util.CentralInventoryPolicy.findDuplicate(
            candidates = dedupCandidates,
            familyId = targetFamilyId,
            nombre = medication.nombre,
            concentracion = medication.concentracion,
            tipo = medication.tipo,
            ownerUid = resolvedUserId,
            excludeMedicationId = medication.medicationId
        )
        if (duplicate != null) {
            val detail = duplicate.concentracion.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            throw IllegalStateException("Ya existe ${duplicate.nombre}$detail en el inventario centralizado.")
        }
        val now = System.currentTimeMillis()
        val dedupKey = com.feliz.medfamilia.util.CentralInventoryPolicy.buildDedupKey(
            familyId = targetFamilyId,
            nombre = medication.nombre,
            concentracion = medication.concentracion,
            tipo = medication.tipo
        )
        val toSave = medication.copy(
            familyId = targetFamilyId,
            userId = resolvedUserId,
            dedupKey = dedupKey,
            scopePolicyVersion = existing?.scopePolicyVersion
                ?: com.feliz.medfamilia.util.CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION,
            updatedAt = now,
            stockDisponible = if (existing == null) medication.stockCantidad > 0.0 else medication.stockDisponible,
            createdAt = if (medication.createdAt <= 0L) now else medication.createdAt
        )
        db.collection("medications")
            .document(medication.medicationId)
            .set(toSave).await()
        if (existing == null) {
            val qtyStr = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(toSave.stockCantidad)
            val unitSuffix = toSave.inventoryUnit.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            recordAutoStockMovement(
                familyId = toSave.familyId,
                treatmentId = "",
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = "ENTRADA",
                accion = "alta",
                cantidadModificada = toSave.stockCantidad,
                stockAnterior = 0.0,
                stockNuevo = toSave.stockCantidad,
                observaciones = "Registro inicial en inventario ($qtyStr$unitSuffix)."
            )
        } else if (kotlin.math.abs(toSave.stockCantidad - existing.stockCantidad) > 1e-6) {
            val delta = toSave.stockCantidad - existing.stockCantidad
            val isIncrease = delta > 0.0
            recordAutoStockMovement(
                familyId = toSave.familyId,
                treatmentId = "",
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = existing.stockCantidad,
                stockNuevo = toSave.stockCantidad,
                observaciones = if (isIncrease) {
                    "Entrada de existencias al editar medicamento."
                } else {
                    "Salida de existencias al editar medicamento."
                }
            )
        }
        saveAuditLog(
            action = if (existing == null) "create_medication" else "update_medication",
            entityType = "medication",
            entityId = toSave.medicationId,
            entityName = toSave.nombre,
            familyId = toSave.familyId,
            beforeState = existing?.let { "nombre=${it.nombre}; stock=${it.stockCantidad}" } ?: "",
            afterState = "nombre=${toSave.nombre}; stock=${toSave.stockCantidad}",
            details = if (existing == null) "Medicamento creado (${toSave.nombre})." else "Medicamento actualizado (${toSave.nombre})."
        )
    }

    /**
     * ELIMINACION LOGICA de medicamento.
     * - Se conserva el documento original (nombre, relaciones, fechas).
     * - Se marca activo=false para retirarlo de vistas operativas.
     * - NO se borra ningun registro historico de administracion (medication_log).
     * - Se retiran las programaciones para impedir nuevas administraciones.
     */
    suspend fun deleteMedication(medicationId: String) {
        Log.d("FirebaseRepo", "deleteMedication (soft): $medicationId")
        val uid = getCurrentUserId() ?: ""
        var name = ""
        var familyId = ""
        val doc = runCatching { db.collection("medications").document(medicationId).get().await() }.getOrNull()
        val med = doc?.toObject(Medication::class.java)
        name = med?.nombre ?: ""
        familyId = med?.familyId ?: ""
        val prevStock = med?.stockCantidad ?: 0.0
        requireFamilyPermission(familyId, "eliminar medicamentos") { p ->
            p.medDelete || p.stockDeleteProduct
        }
        try {
            db.collection("medications").document(medicationId).update(
                mapOf(
                    "activo" to false,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            ).await()
            val schedules = getSchedules(medicationId, familyId)
            schedules.forEach { schedule ->
                db.collection("medication_schedule").document(schedule.scheduleId).update(
                    mapOf(
                        "archived" to true,
                        "archivedByMedication" to true,
                        "deletedAt" to System.currentTimeMillis(),
                        "deletedBy" to uid
                    )
                ).await()
            }
            recordAutoStockMovement(
                familyId = familyId,
                treatmentId = "",
                medicationId = medicationId,
                medicationName = name,
                tipoMovimiento = "ELIMINACION",
                accion = "eliminacion",
                cantidadModificada = prevStock,
                stockAnterior = prevStock,
                stockNuevo = 0.0,
                observaciones = "Medicamento eliminado/archivado del inventario operativo; historial conservado."
            )
            saveAuditLog(
                action = "soft_delete",
                entityType = "medication",
                entityId = medicationId,
                entityName = name,
                familyId = familyId,
                details = "Medicamento archivado; historial de administraciones conservado.",
                beforeState = "activo=true",
                afterState = "activo=false"
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteMedication failed", e)
            saveAuditLog(
                action = "soft_delete", entityType = "medication", entityId = medicationId,
                entityName = name, familyId = familyId, result = "error: ${e.message}"
            )
        }
    }

    suspend fun restoreMedication(medicationId: String): Boolean {
        return try {
            val doc = db.collection("medications").document(medicationId).get().await()
            val med = doc.toObject(Medication::class.java) ?: return false
            requireFamilyPermission(med.familyId, "restaurar medicamentos") { p ->
                p.medDelete || p.medEdit || p.stockDeleteProduct || p.stockCreateProduct || p.treatEdit
            }
            db.collection("medications").document(medicationId).update(
                mapOf("activo" to true, "deletedAt" to null, "deletedBy" to "")
            ).await()
            // Recupera los horarios archivados con el medicamento.
            getSchedulesIncludingArchived(medicationId, med.familyId)
                .filter { it.archived && it.archivedByMedication }
                .forEach { s ->
                    db.collection("medication_schedule").document(s.scheduleId).update(
                        mapOf(
                            "archived" to false,
                            "archivedByMedication" to false,
                            "deletedAt" to null,
                            "deletedBy" to ""
                        )
                    ).await()
                }
            recordAutoStockMovement(
                familyId = med.familyId,
                treatmentId = "",
                medicationId = medicationId,
                medicationName = med.nombre,
                tipoMovimiento = "ENTRADA",
                accion = "restauracion",
                cantidadModificada = med.stockCantidad,
                stockAnterior = 0.0,
                stockNuevo = med.stockCantidad,
                observaciones = "Medicamento restaurado al inventario activo."
            )
            saveAuditLog(
                action = "restore", entityType = "medication", entityId = medicationId,
                entityName = med.nombre, familyId = med.familyId,
                details = "Medicamento restaurado al listado activo."
            )
            true
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "restoreMedication failed", e)
            false
        }
    }

    suspend fun getArchivedMedications(patientId: String, familyId: String = ""): List<Medication> {
        return try {
            if (familyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(familyId)
                val canView = ctx.isPrimaryAdmin || (
                    !ctx.isSuspended && (
                        ctx.permissions.medView ||
                        ctx.permissions.stockView ||
                        ctx.permissions.treatView ||
                        ctx.permissions.shopView
                    )
                )
                if (!canView) return emptyList()
            }
            var query = db.collection("medications")
                .whereEqualTo("patientId", patientId)
                .whereEqualTo("activo", false)
            query = if (familyId.isNotBlank()) {
                query.whereEqualTo("familyId", familyId)
            } else {
                val uid = getCurrentUserId() ?: return emptyList()
                query.whereEqualTo("familyId", "").whereEqualTo("userId", uid)
            }
            query.get().await().toObjects(Medication::class.java)
        } catch (e: Exception) {
            logFirestoreError("medications", "getArchivedMedications", e, "patientId=$patientId familyId=$familyId")
            emptyList()
        }
    }

    suspend fun getAllArchivedMedications(patientId: String, familyIds: List<String>): List<Medication> {
        val scopes = (listOf("") + familyIds.filter { it.isNotBlank() }).distinct()
        return coroutineScope {
            scopes.map { fid ->
                async { getArchivedMedications(patientId, fid) }
            }.awaitAll().flatten().distinctBy { it.medicationId }
        }
    }

    /**
     * Recupera medicamentos (incluidos los archivados) por id para resolver
     * nombres historicos sin exponer identificadores internos.
     */
    suspend fun getMedicationsByIds(medicationIds: List<String>): Map<String, Medication> {
        if (medicationIds.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, Medication>()
        medicationIds.distinct().forEach { id ->
            if (id.isBlank()) return@forEach
            try {
                val doc = db.collection("medications").document(id).get().await()
                doc.toObject(Medication::class.java)?.let { result[id] = it }
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    Log.d("FirebaseRepo", "getMedicationsByIds: ficha privada inaccesible $id")
                } else {
                    Log.e("FirebaseRepo", "getMedicationsByIds failed for $id", e)
                }
            } catch (e: Exception) {
                Log.e("FirebaseRepo", "getMedicationsByIds failed for $id", e)
            }
        }
        return result
    }

    // â”€â”€â”€ SCHEDULES â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun getSchedules(medicationId: String, familyId: String? = null): List<MedicationSchedule> {
        return getSchedulesIncludingArchived(medicationId, familyId)
            .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
    }

    suspend fun getSchedulesIncludingArchived(medicationId: String, familyId: String? = null): List<MedicationSchedule> {
        if (medicationId.isBlank()) return emptyList()
        return try {
            val resolvedFamilyId = familyId ?: resolveMedicationFamilyId(medicationId)
            if (resolvedFamilyId == null) {
                Log.w("FirebaseRepo", "getSchedulesIncludingArchived skipped: could not resolve familyId for medicationId=$medicationId")
                return emptyList()
            }
            val query = db.collection("medication_schedule")
                .whereEqualTo("medicationId", medicationId)
                .whereEqualTo("familyId", resolvedFamilyId)
            query.get().await().toObjects(MedicationSchedule::class.java)
        } catch (e: Exception) {
            logFirestoreError("medication_schedule", "getSchedulesIncludingArchived", e, "medicationId=$medicationId familyId=${familyId ?: "resolved"}")
            emptyList()
        }
    }

    suspend fun getSchedulesForMedications(
        medicationIds: List<String>,
        familyId: String? = null,
        familyIdByMedId: Map<String, String> = emptyMap()
    ): Map<String, List<MedicationSchedule>> {
        val cleanIds = medicationIds.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return emptyMap()
        return try {
            val groupedByFamily = mutableMapOf<String, MutableList<String>>()
            if (familyId != null) {
                groupedByFamily[familyId] = cleanIds.toMutableList()
            } else {
                for (medId in cleanIds) {
                    val resolvedFid = familyIdByMedId[medId] ?: resolveMedicationFamilyId(medId)
                    if (resolvedFid != null) {
                        groupedByFamily.getOrPut(resolvedFid) { mutableListOf() }.add(medId)
                    } else {
                        Log.w("FirebaseRepo", "getSchedulesForMedications skipped unresolved medicationId=$medId")
                    }
                }
            }
            val result = mutableMapOf<String, List<MedicationSchedule>>()
            groupedByFamily.forEach { (fid, ids) ->
                ids.distinct().chunked(30).forEach { chunk ->
                    val query = db.collection("medication_schedule")
                        .whereEqualTo("familyId", fid)
                        .whereIn("medicationId", chunk)
                        .get().await()
                    val schedules = query.toObjects(MedicationSchedule::class.java)
                        .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                    schedules.groupBy { it.medicationId }.forEach { (medId, list) ->
                        result[medId] = (result[medId].orEmpty() + list).distinctBy { it.scheduleId }
                    }
                }
            }
            result
        } catch (e: Exception) {
            logFirestoreError("medication_schedule", "getSchedulesForMedications", e, "count=${cleanIds.size} familyId=${familyId ?: "grouped"}")
            emptyMap()
        }
    }

    suspend fun saveSchedule(schedule: MedicationSchedule, isNew: Boolean = false) {
        requireFamilyPermission(schedule.familyId, "modificar horarios y dosis") { p ->
            p.medEditSchedulesAndDoses || p.medScheduleReminders || (isNew && p.medCreate)
        }
        requireTreatmentConfigPermission(schedule.medicationId, allowMedCreate = isNew)
        db.collection("medication_schedule")
            .document(schedule.scheduleId)
            .set(schedule).await()
    }

    suspend fun deleteSchedule(scheduleId: String, cascade: Boolean = false, rethrowOnError: Boolean = false) {
        try {
            if (!cascade) {
                val prevSnap = runCatching {
                    db.collection("medication_schedule").document(scheduleId).get().await()
                }.getOrNull()
                val previousMedicationId = prevSnap?.getString("medicationId") ?: ""
                val prevFamId = prevSnap?.getString("familyId") ?: ""
                requireFamilyPermission(prevFamId, "eliminar horarios de dosificación") { p ->
                    p.medEditSchedulesAndDoses || p.medDelete
                }
                requireTreatmentConfigPermission(previousMedicationId)
            }
            val snap = runCatching {
                db.collection("medication_schedule").document(scheduleId).get().await()
            }.getOrNull()
            val medicationId = snap?.getString("medicationId") ?: ""
            val familyId = snap?.getString("familyId") ?: ""
            val hora = snap?.getString("horaProgramada") ?: ""
            val medName = if (medicationId.isNotBlank()) {
                runCatching {
                    db.collection("medications").document(medicationId).get().await().getString("nombre")
                }.getOrNull()
                    ?: runCatching {
                        db.collection("treatment_medications").document(medicationId).get().await().getString("nombre")
                    }.getOrNull()
                    ?: ""
            } else ""
            val uid = getCurrentUserId() ?: ""
            db.collection("medication_schedule").document(scheduleId).update(
                mapOf(
                    "archived" to true,
                    "archivedByMedication" to cascade,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            ).await()
            saveAuditLog(
                action = "soft_delete", entityType = "medication_schedule", entityId = scheduleId,
                entityName = medName, familyId = familyId,
                details = "Horario $hora archivado del plan de dosificación. El historial de administraciones se conserva y el horario puede restaurarse.",
                beforeState = snap?.data?.toString() ?: "",
                afterState = "archived=true"
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteSchedule failed", e)
            if (rethrowOnError) throw e
        }
    }

    suspend fun updateMedication(medicationId: String, nombre: String, tipo: String, stockCantidad: Double) {
        val existing = runCatching {
            db.collection("medications").document(medicationId).get().await().toObject(Medication::class.java)
        }.getOrNull()
        val famId = existing?.familyId.orEmpty()
        requireFamilyPermission(famId, "modificar medicamentos") { p ->
            p.medEdit || p.stockEditProduct
        }
        val updates = mutableMapOf<String, Any>(
            "nombre" to nombre.trim(),
            "tipo" to tipo,
            "stockCantidad" to stockCantidad,
            "updatedAt" to System.currentTimeMillis()
        )
        if (existing != null && kotlin.math.abs(stockCantidad - existing.stockCantidad) > 1e-6) {
            updates["stockDisponible"] = stockCantidad > 0.0
        }
        db.collection("medications").document(medicationId).update(updates).await()
        val prevStock = existing?.stockCantidad ?: 0.0
        val delta = stockCantidad - prevStock
        if (existing == null || kotlin.math.abs(delta) > 1e-6) {
            val isIncrease = delta >= 0.0
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = "",
                medicationId = medicationId,
                medicationName = nombre.trim(),
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = stockCantidad,
                observaciones = if (isIncrease) {
                    "Entrada de stock al actualizar medicamento."
                } else {
                    "Salida de stock al actualizar medicamento."
                }
            )
        }
        saveAuditLog(
            action = "update_medication",
            entityType = "medication",
            entityId = medicationId,
            entityName = nombre.trim(),
            familyId = famId,
            beforeState = existing?.let { "nombre=${it.nombre}; stock=${it.stockCantidad}" } ?: "",
            afterState = "nombre=${nombre.trim()}; stock=$stockCantidad",
            details = "Medicamento ${nombre.trim()} actualizado."
        )
    }

    /**
     * Actualiza un medicamento independiente conservando todos los campos adaptativos
     * (concentración, dosis/unidad, consumo por toma, vía, frecuencia estructurada,
     * stock decimal e instrucciones especiales) sin perder metadatos ni historial.
     */
    /**
     * Comprueba si existe el candado permanente de ámbito en el servidor (`medication_scope_locks/{id}`).
     * Falla cerrado (`true`) si no puede verificarse para evitar cambios inseguros.
     */
    suspend fun isMedicationScopeLocked(medicationId: String): Boolean {
        val cleanId = medicationId.trim()
        if (cleanId.isEmpty()) return false
        return runCatching {
            db.collection("medication_scope_locks").document(cleanId).get().await().exists()
        }.getOrElse { true }
    }

    data class MedicationAssociationsResult(
        val references: com.feliz.medfamilia.util.CentralInventoryPolicy.MedicationTreatmentReferences,
        val treatments: List<com.feliz.medfamilia.util.CentralInventoryPolicy.AssociatedTreatmentInfo>
    )

    /**
     * Obtiene todos los tratamientos (personales y familiares, activos, finalizados o archivados)
     * accesibles por el usuario que utilizan el medicamento indicado del inventario centralizado.
     * Mantiene intactas las referencias aunque la visibilidad del tratamiento sea distinta a la
     * del medicamento.
     */
    suspend fun getMedicationAssociations(
        medicationId: String,
        familyId: String
    ): MedicationAssociationsResult {
        val cleanId = medicationId.trim()
        if (cleanId.isEmpty()) {
            return MedicationAssociationsResult(
                references = com.feliz.medfamilia.util.CentralInventoryPolicy.MedicationTreatmentReferences(),
                treatments = emptyList()
            )
        }
        val uid = getCurrentUserId().orEmpty()
        val cleanFam = familyId.trim()
        val families = runCatching { getUserFamilies() }.getOrDefault(emptyList())
        val familyNamesById = families.associate { it.familyId to it.name }
        val allFamilyIds = (families.map { it.familyId } + listOfNotNull(cleanFam.takeIf { it.isNotEmpty() }))
            .filter { it.isNotBlank() }
            .distinct()

        val activeTreatments = runCatching { getAllTreatments() }.getOrDefault(emptyList())
        val viewableFamilyIds = families.mapNotNull { fam ->
            val ctx = runCatching { getEffectiveFamilyPermissions(fam.familyId, uid) }.getOrNull()
            if (ctx != null && (ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.treatView))) {
                fam.familyId
            } else null
        }
        val archivedTreatments = if (uid.isNotBlank()) {
            val archPersonal = runCatching {
                db.collection("treatments")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("familyId", "")
                    .get().await()
                    .toObjects(Treatment::class.java)
                    .filter { it.archived }
            }.getOrDefault(emptyList())
            val archFamily = viewableFamilyIds.flatMap { fid ->
                runCatching {
                    db.collection("treatments")
                        .whereEqualTo("familyId", fid)
                        .get().await()
                        .toObjects(Treatment::class.java)
                        .filter { it.archived }
                }.getOrDefault(emptyList())
            }
            (archPersonal + archFamily).distinctBy { it.treatmentId }
        } else emptyList()
        val treatmentsById = (activeTreatments + archivedTreatments)
            .distinctBy { it.treatmentId }
            .associateBy { it.treatmentId }
            .toMutableMap()

        val matchedLinks = mutableListOf<TreatmentMedication>()

        // 1. Buscar enlaces centralizados en todas las familias accesibles (y la del medicamento).
        allFamilyIds.forEach { fid ->
            runCatching {
                db.collection("treatment_medications")
                    .whereEqualTo("familyId", fid)
                    .whereEqualTo("inventoryItemId", cleanId)
                    .get().await()
                    .toObjects(TreatmentMedication::class.java)
            }.getOrDefault(emptyList()).let { matchedLinks.addAll(it) }
        }

        // 2. Buscar enlaces en tratamientos personales accesibles (cubre meds personales y
        //    meds familiares vinculados a tratamientos que volvieron a ser personales).
        val personalTreatments = treatmentsById.values.filter { it.familyId.isBlank() }
        personalTreatments.forEach { tr ->
            val tms = getTreatmentMedicationsIncludingArchivedDetailed(tr.treatmentId, "")
                .getOrDefault(emptyList())
            matchedLinks.addAll(tms)
        }

        // 3. Respaldo para enlaces legados con mismo ID que el documento en medications.
        val legacySameId = runCatching {
            db.collection("treatment_medications").document(cleanId).get().await()
                .toObject(TreatmentMedication::class.java)
        }.getOrNull()
        if (legacySameId != null) {
            matchedLinks.add(legacySameId)
        }

        // 4. Completar metadatos de tratamientos referenciados que sí sean legibles por el usuario.
        matchedLinks.map { it.treatmentId.trim() }
            .filter { it.isNotEmpty() && it !in treatmentsById }
            .distinct()
            .forEach { tid ->
                runCatching { getTreatment(tid) }.getOrNull()?.let { treatmentsById[tid] = it }
            }

        val uniqueLinks = matchedLinks.distinctBy { it.medicationId }
        val refs = com.feliz.medfamilia.util.CentralInventoryPolicy.classifyMedicationTreatmentReferences(
            inventoryId = cleanId,
            allLinks = uniqueLinks,
            treatmentsById = treatmentsById
        )
        val assocList = com.feliz.medfamilia.util.CentralInventoryPolicy.buildAssociatedTreatments(
            inventoryId = cleanId,
            allLinks = uniqueLinks,
            treatmentsById = treatmentsById,
            familyNamesById = familyNamesById,
            onlyReadableTreatments = true
        )
        return MedicationAssociationsResult(references = refs, treatments = assocList)
    }

    suspend fun getMedicationTreatmentReferences(
        medicationId: String,
        familyId: String
    ): com.feliz.medfamilia.util.CentralInventoryPolicy.MedicationTreatmentReferences =
        getMedicationAssociations(medicationId, familyId).references

    suspend fun countActiveTreatmentLinksForMedication(
        medicationId: String,
        familyId: String,
        @Suppress("UNUSED_PARAMETER") patientId: String = "paciente_principal"
    ): Int = getMedicationTreatmentReferences(medicationId, familyId).totalCount

    /**
     * Actualiza los detalles de un medicamento existente. Cuando `allowVisibilityChange = true`
     * y cambia `familyId`, valida propietario, ausencia de tratamientos activos vinculados,
     * permisos en origen y destino y no-duplicación antes de aplicar una transición separada
     * de visibilidad (`familyId`, `dedupKey`, `updatedAt`) sin alterar stock ni historial.
     */
    suspend fun updateMedicationDetails(
        medication: Medication,
        allowVisibilityChange: Boolean = false
    ) {
        if (medication.stockCantidad < 0.0) {
            throw IllegalArgumentException("Las existencias no pueden ser negativas.")
        }
        if (medication.stockMinimo < 0.0) {
            throw IllegalArgumentException("El stock mínimo no puede ser negativo.")
        }
        val uid = getCurrentUserId() ?: throw IllegalStateException("Usuario no autenticado")
        val existing = db.collection("medications").document(medication.medicationId).get().await()
            .toObject(Medication::class.java)
        val prevFamId = existing?.familyId.orEmpty().trim()
        val requestedFamId = medication.familyId.trim()
        val scopeChanged = allowVisibilityChange && existing != null && requestedFamId != prevFamId
        val targetFamId = if (scopeChanged) requestedFamId else (existing?.familyId ?: requestedFamId).trim()
        val resolvedOwner = existing?.userId?.ifBlank { uid }
            ?: medication.userId.ifBlank { uid }
        val resolvedPatientId = existing?.patientId?.ifBlank { medication.patientId } ?: "paciente_principal"

        val nonScopeChanged = existing == null ||
            medication.nombre.trim() != existing.nombre.trim() ||
            medication.tipo != existing.tipo ||
            medication.concentracion.trim() != existing.concentracion.trim() ||
            medication.viaAdministracion != existing.viaAdministracion ||
            kotlin.math.abs(medication.dosisPorToma - existing.dosisPorToma) > 1e-6 ||
            medication.dosisUnidad != existing.dosisUnidad ||
            kotlin.math.abs(medication.cantidadPorToma - existing.cantidadPorToma) > 1e-6 ||
            medication.frecuencia != existing.frecuencia ||
            medication.frecuenciaTipo != existing.frecuenciaTipo ||
            medication.intervaloHoras != existing.intervaloHoras ||
            medication.intervaloDias != existing.intervaloDias ||
            medication.diasFrecuencia != existing.diasFrecuencia ||
            medication.motivoUso != existing.motivoUso ||
            medication.restriccionesUso != existing.restriccionesUso ||
            medication.instruccionesEspeciales != existing.instruccionesEspeciales ||
            medication.sinFrecuenciaPeriodica != existing.sinFrecuenciaPeriodica ||
            kotlin.math.abs(medication.stockCantidad - existing.stockCantidad) > 1e-6 ||
            kotlin.math.abs(medication.stockMinimo - existing.stockMinimo) > 1e-6 ||
            medication.inventoryUnit != existing.inventoryUnit ||
            medication.dispenseUnit != existing.dispenseUnit ||
            medication.purchaseUnit != existing.purchaseUnit ||
            kotlin.math.abs(medication.unitsPerPurchase - existing.unitsPerPurchase) > 1e-6

        if (scopeChanged) {
            if (existing.scopePolicyVersion != com.feliz.medfamilia.util.CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION) {
                throw SecurityException(
                    "Por seguridad, los medicamentos creados antes del candado del servidor mantienen su ámbito fijo."
                )
            }
            if (isMedicationScopeLocked(medication.medicationId)) {
                throw IllegalStateException(
                    "Este medicamento ya fue vinculado a un tratamiento y su visibilidad quedó bloqueada permanentemente en el servidor."
                )
            }
            if (existing.userId.isBlank() || existing.userId != uid) {
                throw SecurityException("Solo quien creó el medicamento puede cambiar su visibilidad.")
            }
            val refs = getMedicationTreatmentReferences(
                medicationId = medication.medicationId,
                familyId = prevFamId
            )
            if (refs.activeCount > 0) {
                throw IllegalStateException(
                    "Este medicamento está vinculado a ${refs.activeCount} tratamiento(s) activo(s). Desvincúlalo primero para cambiar su visibilidad."
                )
            }
            if (refs.finalizedCount > 0 || refs.archivedCount > 0) {
                throw IllegalStateException(
                    "Este medicamento tiene referencias en ${refs.finalizedCount + refs.archivedCount} tratamiento(s) finalizado(s) o archivado(s). Para preservar el historial médico, no se cambia su ámbito."
                )
            }
            if (prevFamId.isNotEmpty()) {
                requireFamilyPermission(prevFamId, "cambiar la visibilidad del medicamento") { p ->
                    p.medEdit || p.stockEditProduct
                }
            }
            if (targetFamId.isNotEmpty()) {
                requireFamilyPermission(targetFamId, "compartir medicamentos en la familia destino") { p ->
                    p.medCreate || p.stockCreateProduct
                }
                if (nonScopeChanged) {
                    requireFamilyPermission(targetFamId, "editar medicamentos en la familia destino") { p ->
                        p.medEdit || p.stockEditProduct
                    }
                }
            }
        } else {
            requireFamilyPermission(prevFamId.ifBlank { targetFamId }, "modificar medicamentos") { p ->
                p.medEdit || p.stockEditProduct
            }
        }

        val dedupCandidates = getMedications(resolvedPatientId, targetFamId)
        val duplicate = com.feliz.medfamilia.util.CentralInventoryPolicy.findDuplicate(
            candidates = dedupCandidates,
            familyId = targetFamId,
            nombre = medication.nombre,
            concentracion = medication.concentracion,
            tipo = medication.tipo,
            ownerUid = resolvedOwner,
            excludeMedicationId = medication.medicationId
        )
        if (duplicate != null) {
            val detail = duplicate.concentracion.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            throw IllegalStateException("Ya existe ${duplicate.nombre}$detail en el ámbito destino.")
        }

        val now = System.currentTimeMillis()
        val newDedupKey = com.feliz.medfamilia.util.CentralInventoryPolicy.buildDedupKey(
            familyId = targetFamId,
            nombre = medication.nombre,
            concentracion = medication.concentracion,
            tipo = medication.tipo
        )
        val standaloneSchedules = if (scopeChanged) {
            runCatching { getSchedules(medication.medicationId, prevFamId) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        if (scopeChanged) {
            // Paso 1: transición explícita y acotada de visibilidad (falla limpio si las reglas aún no lo permiten)
            val transitionDedupKey = com.feliz.medfamilia.util.CentralInventoryPolicy.buildDedupKey(
                familyId = targetFamId,
                nombre = existing!!.nombre,
                concentracion = existing.concentracion,
                tipo = existing.tipo
            )
            db.collection("medications").document(medication.medicationId).update(
                mapOf(
                    "familyId" to targetFamId,
                    "dedupKey" to transitionDedupKey,
                    "updatedAt" to now
                )
            ).await()
            // Paso 2: trasladar recordatorios sueltos (si existen) para que no queden huérfanos en el ámbito anterior
            standaloneSchedules.forEach { sched ->
                db.collection("medication_schedule").document(sched.scheduleId)
                    .update("familyId", targetFamId).await()
            }
            saveAuditLog(
                action = "update_medication_visibility",
                entityType = "medication",
                entityId = medication.medicationId,
                entityName = existing.nombre,
                familyId = targetFamId,
                beforeState = "familyId=$prevFamId",
                afterState = "familyId=$targetFamId",
                details = "Visibilidad de ${existing.nombre} cambiada de ${if (prevFamId.isBlank()) "Personal" else prevFamId} a ${if (targetFamId.isBlank()) "Personal" else targetFamId}."
            )
            if (!nonScopeChanged) {
                if (newDedupKey != transitionDedupKey) {
                    db.collection("medications").document(medication.medicationId).update(
                        mapOf("dedupKey" to newDedupKey, "updatedAt" to now + 1L)
                    ).await()
                }
                return
            }
        }

        val writeTs = if (scopeChanged) now + 1L else now
        val prevStock = existing?.stockCantidad ?: 0.0
        val stockChanged = existing != null && kotlin.math.abs(medication.stockCantidad - prevStock) > 1e-6
        val resolvedDisponible = if (stockChanged) medication.stockCantidad > 0.0 else (existing?.stockDisponible ?: medication.stockDisponible)
        val toSave = medication.copy(
            familyId = targetFamId,
            patientId = resolvedPatientId,
            userId = resolvedOwner,
            activo = existing?.activo ?: medication.activo,
            stockDisponible = resolvedDisponible,
            dedupKey = newDedupKey,
            scopePolicyVersion = existing?.scopePolicyVersion ?: 0,
            updatedAt = writeTs,
            createdAt = existing?.createdAt?.takeIf { it > 0L } ?: medication.createdAt.takeIf { it > 0L } ?: writeTs,
            deletedAt = existing?.deletedAt,
            deletedBy = existing?.deletedBy.orEmpty()
        )
        db.collection("medications").document(medication.medicationId).set(toSave).await()
        val delta = toSave.stockCantidad - prevStock
        if (existing == null || kotlin.math.abs(delta) > 1e-6) {
            val isIncrease = delta >= 0.0
            recordAutoStockMovement(
                familyId = targetFamId,
                treatmentId = "",
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = toSave.stockCantidad,
                observaciones = if (isIncrease) {
                    "Entrada de stock al actualizar medicamento."
                } else {
                    "Salida de stock al actualizar medicamento."
                }
            )
        }
        saveAuditLog(
            action = "update_medication",
            entityType = "medication",
            entityId = toSave.medicationId,
            entityName = toSave.nombre,
            familyId = targetFamId,
            beforeState = existing?.let { "nombre=${it.nombre}; stock=${it.stockCantidad}; freq=${it.frecuencia}; familyId=$prevFamId" } ?: "",
            afterState = "nombre=${toSave.nombre}; stock=${toSave.stockCantidad}; freq=${toSave.frecuencia}; familyId=$targetFamId",
            details = "Medicamento ${toSave.nombre} actualizado con campos estructurados."
        )
    }

    /**
     * Marca un medicamento independiente como agotado poniendo su disponibilidad y
     * existencias en 0, conservando intacto el registro y todo su historial.
     */
    suspend fun markMedicationOutOfStock(medicationId: String) {
        val med = runCatching {
            db.collection("medications").document(medicationId).get().await().toObject(Medication::class.java)
        }.getOrNull() ?: throw IllegalStateException("Medicamento no encontrado")
        val famId = med.familyId
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "marcar medicamento como agotado") { p ->
                p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities
            }
        }
        val prevStock = med.stockCantidad
        db.collection("medications").document(medicationId).update(
            mapOf(
                "stockDisponible" to false,
                "stockCantidad" to 0.0,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
        recordAutoStockMovement(
            familyId = famId,
            treatmentId = "",
            medicationId = medicationId,
            medicationName = med.nombre,
            tipoMovimiento = "SALIDA",
            accion = "agotado_manual",
            cantidadModificada = prevStock.coerceAtLeast(0.0),
            stockAnterior = prevStock,
            stockNuevo = 0.0,
            observaciones = "Marcado como agotado tras confirmación manual. Registro e historial conservados."
        )
        saveAuditLog(
            action = "mark_out_of_stock",
            entityType = "medication",
            entityId = medicationId,
            entityName = med.nombre,
            familyId = famId,
            beforeState = "stockDisponible=${med.stockDisponible}; stockCantidad=$prevStock",
            afterState = "stockDisponible=false; stockCantidad=0.0",
            details = "Medicamento marcado como agotado tras confirmación."
        )
    }

    data class MedicationRestockOutcome(
        val medicationId: String,
        val medicationName: String,
        val familyId: String,
        val previousStock: Double,
        val addedQuantity: Double,
        val newStock: Double,
        val inventoryUnit: String,
        val movementId: String
    )

    /**
     * Reposición atómica del inventario centralizado (`medications/{id}`):
     * suma `addedQuantity` al stock real, reactiva `stockDisponible = true`, registra
     * el movimiento `ENTRADA`/`reposicion` con ID determinístico `requestId` (evita
     * sumas o movimientos duplicados en reintentos/doble toque) y deja actualizados
     * todos los tratamientos que referencien este medicamento.
     */
    suspend fun restockMedicationAtomic(
        medicationId: String,
        addedQuantity: Double,
        note: String = "",
        requestId: String = UUID.randomUUID().toString()
    ): MedicationRestockOutcome {
        val cleanQty = com.feliz.medfamilia.util.MedicationRestockPolicy.round2(addedQuantity)
        if (!com.feliz.medfamilia.util.MedicationRestockPolicy.isValidQuantity(cleanQty)) {
            throw IllegalArgumentException("La cantidad a reponer debe ser mayor que cero.")
        }
        val uid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
        val preSnap = db.collection("medications").document(medicationId).get().await()
            .toObject(Medication::class.java)
            ?: throw IllegalStateException("Medicamento no encontrado en el inventario.")
        val famId = preSnap.familyId
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "reponer existencias de inventario") { p ->
                p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities
            }
        }
        val cleanReqId = requestId.trim().ifBlank { UUID.randomUUID().toString() }
        val actorName = UserDisplayNameResolver.resolveDisplayName(
            runCatching { getUserName(uid) }.getOrNull().orEmpty(),
            uid
        )
        val today = DateTimeUtils.getTodayString()
        val nowTime = DateTimeUtils.getCurrentTimeString()
        val nowMillis = System.currentTimeMillis()
        val cleanNote = note.trim()
        val medRef = db.collection("medications").document(medicationId)
        val movRef = db.collection("stock_movements").document(cleanReqId)

        var prevStock = 0.0
        var newStock = 0.0
        var medName = preSnap.nombre
        var invUnit = preSnap.inventoryUnit.ifBlank {
            com.feliz.medfamilia.util.MedicationFormSpec.profileFor(preSnap.tipo).defaultInventoryUnit
        }
        db.runTransaction { tx ->
            val snap = tx.get(medRef)
            if (!snap.exists()) throw IllegalStateException("Medicamento no encontrado en el inventario.")
            prevStock = (snap.getDouble("stockCantidad") ?: 0.0).coerceAtLeast(0.0)
            newStock = com.feliz.medfamilia.util.MedicationRestockPolicy.round2(prevStock + cleanQty)
            val prevUpd = snap.getLong("updatedAt") ?: 0L
            val nextUpd = maxOf(nowMillis, prevUpd + 1L)
            medName = snap.getString("nombre").orEmpty().ifBlank { "Medicamento" }
            val medTipo = snap.getString("tipo").orEmpty().ifBlank { "pastilla" }
            invUnit = snap.getString("inventoryUnit").orEmpty().ifBlank {
                com.feliz.medfamilia.util.MedicationFormSpec.profileFor(medTipo).defaultInventoryUnit
            }
            val obs = buildString {
                append("Reposición de inventario (+${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(cleanQty)} $invUnit).")
                if (cleanNote.isNotBlank()) append(" $cleanNote")
            }
            tx.update(
                medRef,
                mapOf(
                    "stockCantidad" to newStock,
                    "stockDisponible" to true,
                    "updatedAt" to nextUpd
                )
            )
            // Sin tx.get(movRef) porque resource == null en stock_movements/{uuid} se deniega en reglas;
            // si cleanReqId ya existe, tx.set cae en update (bloqueado por reglas) y aborta toda la transacción.
            tx.set(
                movRef,
                StockMovement(
                    movementId = cleanReqId,
                    familyId = snap.getString("familyId").orEmpty(),
                    treatmentId = "",
                    medicationId = medicationId,
                    medicationName = medName,
                    fecha = today,
                    hora = nowTime,
                    accion = "reposicion",
                    cantidadModificada = cleanQty,
                    usuarioResponsable = actorName,
                    estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock),
                    estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(newStock),
                    userId = uid,
                    tipoMovimiento = "ENTRADA",
                    observaciones = obs,
                    timestampMillis = nowMillis,
                    itemType = "MEDICATION",
                    unit = invUnit,
                    stockBefore = prevStock,
                    stockAfter = newStock
                )
            )
        }.await()

        saveAuditLog(
            action = "restock_medication",
            entityType = "medication",
            entityId = medicationId,
            entityName = medName,
            familyId = famId,
            reason = cleanNote,
            beforeState = "stockCantidad=$prevStock",
            afterState = "stockCantidad=$newStock; stockDisponible=true",
            details = "Reposición de +${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(cleanQty)} $invUnit (movimiento $cleanReqId)."
        )
        return MedicationRestockOutcome(
            medicationId = medicationId,
            medicationName = medName,
            familyId = famId,
            previousStock = prevStock,
            addedQuantity = cleanQty,
            newStock = newStock,
            inventoryUnit = invUnit,
            movementId = cleanReqId
        )
    }

    /**
     * Reposición atómica para medicamentos legados sin `inventoryItemId`;
     * si el enlace apunta al inventario centralizado, delega directamente en `restockMedicationAtomic`.
     */
    suspend fun restockTreatmentMedicationAtomic(
        treatmentMedicationId: String,
        addedQuantity: Double,
        note: String = "",
        requestId: String = UUID.randomUUID().toString()
    ): MedicationRestockOutcome {
        val cleanQty = com.feliz.medfamilia.util.MedicationRestockPolicy.round2(addedQuantity)
        if (!com.feliz.medfamilia.util.MedicationRestockPolicy.isValidQuantity(cleanQty)) {
            throw IllegalArgumentException("La cantidad a reponer debe ser mayor que cero.")
        }
        val uid = getCurrentUserId() ?: throw SecurityException("Usuario no autenticado.")
        val existing = db.collection("treatment_medications").document(treatmentMedicationId).get().await()
            .toObject(TreatmentMedication::class.java)
            ?: throw IllegalStateException("Medicamento de tratamiento no encontrado.")
        val linkedInvId = existing.inventoryItemId.trim()
        if (linkedInvId.isNotBlank()) {
            return restockMedicationAtomic(
                medicationId = linkedInvId,
                addedQuantity = cleanQty,
                note = note,
                requestId = requestId
            )
        }
        val famId = existing.familyId
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "reponer existencias de inventario") { p ->
                p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities
            }
        }
        val cleanReqId = requestId.trim().ifBlank { UUID.randomUUID().toString() }
        val actorName = UserDisplayNameResolver.resolveDisplayName(
            runCatching { getUserName(uid) }.getOrNull().orEmpty(),
            uid
        )
        val today = DateTimeUtils.getTodayString()
        val nowTime = DateTimeUtils.getCurrentTimeString()
        val nowMillis = System.currentTimeMillis()
        val cleanNote = note.trim()
        val tmRef = db.collection("treatment_medications").document(treatmentMedicationId)
        val movRef = db.collection("stock_movements").document(cleanReqId)

        var prevStock = 0.0
        var newStock = 0.0
        var medName = existing.nombre
        var invUnit = existing.inventoryUnit.ifBlank {
            com.feliz.medfamilia.util.MedicationFormSpec.profileFor(existing.tipo).defaultInventoryUnit
        }
        db.runTransaction { tx ->
            val snap = tx.get(tmRef)
            if (!snap.exists()) throw IllegalStateException("Medicamento de tratamiento no encontrado.")
            prevStock = (snap.getDouble("stockActual") ?: 0.0).coerceAtLeast(0.0)
            newStock = com.feliz.medfamilia.util.MedicationRestockPolicy.round2(prevStock + cleanQty)
            medName = snap.getString("nombre").orEmpty().ifBlank { "Medicamento" }
            val medTipo = snap.getString("tipo").orEmpty().ifBlank { "pastilla" }
            invUnit = snap.getString("inventoryUnit").orEmpty().ifBlank {
                com.feliz.medfamilia.util.MedicationFormSpec.profileFor(medTipo).defaultInventoryUnit
            }
            val obs = buildString {
                append("Reposición de inventario en tratamiento (+${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(cleanQty)} $invUnit).")
                if (cleanNote.isNotBlank()) append(" $cleanNote")
            }
            tx.update(tmRef, mapOf("stockActual" to newStock))
            tx.set(
                movRef,
                StockMovement(
                    movementId = cleanReqId,
                    familyId = snap.getString("familyId").orEmpty(),
                    treatmentId = snap.getString("treatmentId").orEmpty(),
                    medicationId = treatmentMedicationId,
                    medicationName = medName,
                    fecha = today,
                    hora = nowTime,
                    accion = "reposicion",
                    cantidadModificada = cleanQty,
                    usuarioResponsable = actorName,
                    estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock),
                    estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(newStock),
                    userId = uid,
                    tipoMovimiento = "ENTRADA",
                    observaciones = obs,
                    timestampMillis = nowMillis,
                    itemType = "MEDICATION",
                    unit = invUnit,
                    stockBefore = prevStock,
                    stockAfter = newStock
                )
            )
        }.await()

        return MedicationRestockOutcome(
            medicationId = treatmentMedicationId,
            medicationName = medName,
            familyId = famId,
            previousStock = prevStock,
            addedQuantity = cleanQty,
            newStock = newStock,
            inventoryUnit = invUnit,
            movementId = cleanReqId
        )
    }

    suspend fun updateSchedule(scheduleId: String, dosis: Double, horaProgramada: String, ventanaFin: String, diasSemana: List<String>) {
        val existing = runCatching { getScheduleById(scheduleId) }.getOrNull()
        requireFamilyPermission(existing?.familyId.orEmpty(), "modificar horarios y dosis") { p ->
            p.medEditSchedulesAndDoses || p.medScheduleReminders
        }
        db.collection("medication_schedule").document(scheduleId).update(
            mapOf(
                "dosis" to dosis,
                "horaProgramada" to horaProgramada,
                "ventanaFin" to ventanaFin,
                "diasSemana" to diasSemana
            )
        ).await()
        saveAuditLog(
            action = "update_schedule",
            entityType = "medication_schedule",
            entityId = scheduleId,
            entityName = horaProgramada,
            familyId = existing?.familyId.orEmpty(),
            beforeState = existing?.let { "dosis=${it.dosis}; hora=${it.horaProgramada}" } ?: "",
            afterState = "dosis=$dosis; hora=$horaProgramada",
            details = "Horario/dosis actualizado ($horaProgramada)."
        )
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

    // ─── LOGS ──────────────────────────────────────────────

    /**
     * Rellena el nombre histórico en registros antiguos que aún no lo tengan.
     * Así el historial nunca depende de que el medicamento siga activo.
     */
    suspend fun backfillLogSnapshots(logs: List<MedicationLog>) {
        val missing = logs.filter { it.medicationName.isBlank() && it.medicationId.isNotBlank() }
        if (missing.isEmpty()) return
        val ids = missing.map { it.medicationId }.distinct()
        val names = mutableMapOf<String, Pair<String, String>>()
        getMedicationsByIds(ids).forEach { (id, med) -> names[id] = med.nombre to med.tipo }
        getTreatmentMedicationsByIds(ids).forEach { (id, med) ->
            if (id !in names) names[id] = med.nombre to med.tipo
        }
        missing.forEach { log ->
            val data = names[log.medicationId] ?: return@forEach
            if (data.first.isBlank()) return@forEach
            runCatching {
                db.collection("medication_log").document(log.logId).update(
                    mapOf("medicationName" to data.first, "medicationType" to data.second)
                ).await()
            }
        }
    }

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
            val logs = result.toObjects(MedicationLog::class.java)
            backfillLogSnapshots(logs)
            logs.filter { it.medicationId in medicationIds }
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
            val loaded = result.toObjects(MedicationLog::class.java)
            backfillLogSnapshots(loaded)
            loaded
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getOrCreateDailyLogs query failed, propagating error to prevent log override", e)
            throw e
        }

        val existingById = existingLogs.associateBy { it.logId }
        val existingMedTimeKeys = existingLogs.mapNotNull { log ->
            val t = com.feliz.medfamilia.util.MedicationNotificationPolicy.normalizeHhMm(log.horaProgramada)
            if (log.medicationId.isBlank() || t.isBlank()) null else "${log.medicationId}|$t"
        }.toMutableSet()
        val newLogs = mutableListOf<MedicationLog>()

        val medsAvailable = medications.filter { it.stockDisponible }
        val allSchedules = getSchedulesForMedications(medsAvailable.map { it.medicationId }, familyId = familyId)
        val todayLocal = java.time.LocalDate.now()

        for (medication in medsAvailable) {
            val schedules = allSchedules[medication.medicationId] ?: emptyList()
            for (schedule in schedules) {
                if (!com.feliz.medfamilia.util.RecordVisibility.isActive(schedule)) continue
                if (!com.feliz.medfamilia.util.MedicationFormSpec.shouldRemindOnDate(schedule, todayLocal)) continue
                val normTime = com.feliz.medfamilia.util.MedicationNotificationPolicy.normalizeHhMm(schedule.horaProgramada)
                val logId = "${medication.medicationId}_${schedule.scheduleId}_$today"
                val medTimeKey = "${medication.medicationId}|$normTime"
                if (logId in existingById || medTimeKey in existingMedTimeKeys) continue
                existingMedTimeKeys += medTimeKey
                val log = MedicationLog(
                    logId = logId,
                    medicationId = medication.medicationId,
                    scheduleId = schedule.scheduleId,
                    familyId = familyId,
                    userId = uid,
                    fecha = today,
                    horaProgramada = schedule.horaProgramada,
                    ventanaFin = schedule.ventanaFin,
                    estado = "pendiente",
                    medicationName = medication.nombre,
                    medicationType = medication.tipo,
                    scheduledAtMillis = com.feliz.medfamilia.util.DoseAutoClosurePolicy
                        .computeScheduledAtMillis(today, schedule.horaProgramada) ?: 0L
                )
                newLogs.add(log)
            }
        }

        val merged = saveLogsIfAbsent(
            candidates = newLogs,
            existingLogs = existingLogs,
            fecha = today,
            familyId = familyId,
            treatmentId = "",
            uid = uid
        )

        return merged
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

    /**
     * Inserta registros diarios nuevos de forma **atómica y condicional en Firestore**
     * mediante `runTransaction { tx.get(docRef); if (!snap.exists()) tx.set(docRef, cand) }`.
     *
     * Garantías:
     * - Si el documento no existe, solo una transacción logra crearlo.
     * - Si ya existe (`pendiente`, `tomado`, `olvidado` o revertido), jamás se modifica ni sobrescribe;
     *   se devuelve el documento autoritativo del servidor.
     * - Ante conexión intermitente (`UNAVAILABLE` / `DEADLINE_EXCEEDED`), contención (`ABORTED`)
     *   o permisos insuficientes (`PERMISSION_DENIED`), nunca cae a un `set()` incondicional:
     *   reconcilia con lectura autoritativa y permite reintentos idempotentes al reconectar.
     * - Requiere las reglas candidatas `firestore_medlog_tx_candidate.rules` (donde `allow get`
     *   permite `resource == null` para usuarios autenticados sin abrir `allow list` ni escritura).
     */
    private suspend fun saveLogsIfAbsent(
        candidates: List<MedicationLog>,
        existingLogs: List<MedicationLog>,
        fecha: String,
        familyId: String,
        treatmentId: String,
        uid: String
    ): List<MedicationLog> {
        if (candidates.isEmpty()) return existingLogs
        return dailyLogSyncMutex.withLock {
            suspend fun fetchCurrentLogs(forceServer: Boolean): List<MedicationLog> {
                var q: Query = db.collection("medication_log")
                    .whereEqualTo("fecha", fecha)
                    .whereEqualTo("familyId", familyId)
                if (treatmentId.isNotBlank()) q = q.whereEqualTo("treatmentId", treatmentId)
                if (familyId.isBlank()) q = q.whereEqualTo("userId", uid)
                val source = if (forceServer) com.google.firebase.firestore.Source.SERVER
                else com.google.firebase.firestore.Source.DEFAULT
                return q.get(source).await().toObjects(MedicationLog::class.java)
            }

            // Pre-chequeo en servidor para deduplicar también por (medicationId, horaProgramada)
            // cuando ya existe otro logId para la misma toma del día.
            val freshExisting = runCatching { fetchCurrentLogs(forceServer = true) }
                .getOrElse { err ->
                    Log.w("FirebaseRepo", "saveLogsIfAbsent server pre-check unavailable, using loaded logs: ${err.message}")
                    existingLogs
                }
            val authoritativeById = LinkedHashMap<String, MedicationLog>()
            val existingMedTimeKeys = mutableSetOf<String>()
            freshExisting.forEach { log ->
                if (log.logId.isNotBlank()) authoritativeById[log.logId] = log
                val t = com.feliz.medfamilia.util.MedicationNotificationPolicy.normalizeHhMm(log.horaProgramada)
                if (log.medicationId.isNotBlank() && t.isNotBlank()) {
                    existingMedTimeKeys += "${log.medicationId}|$t"
                }
            }

            val actuallyMissing = candidates.filter { cand ->
                if (cand.logId.isBlank()) return@filter false
                val t = com.feliz.medfamilia.util.MedicationNotificationPolicy.normalizeHhMm(cand.horaProgramada)
                val medTimeKey = "${cand.medicationId}|$t"
                cand.logId !in authoritativeById && medTimeKey !in existingMedTimeKeys
            }
            if (actuallyMissing.isEmpty()) {
                return@withLock authoritativeById.values.toList()
            }

            var sawErrorOrConflict = false
            val resolvedTxLogs = mutableListOf<MedicationLog>()
            for (cand in actuallyMissing) {
                val docRef = db.collection("medication_log").document(cand.logId)
                try {
                    val txResult = db.runTransaction { tx ->
                        val snap = tx.get(docRef)
                        if (snap.exists()) {
                            // Documento ya existente: conservarlo exactamente como está en servidor.
                            val existing = snap.toObject(MedicationLog::class.java)
                            if (existing != null) {
                                if (existing.logId.isBlank()) existing.copy(logId = snap.id) else existing
                            } else {
                                null
                            }
                        } else {
                            tx.set(docRef, cand)
                            cand
                        }
                    }.await()
                    if (txResult != null) {
                        resolvedTxLogs += txResult
                    } else {
                        sawErrorOrConflict = true
                        Log.w("FirebaseRepo", "saveLogsIfAbsent: snap existed but failed to deserialize for logId=${cand.logId}")
                    }
                } catch (e: FirebaseFirestoreException) {
                    sawErrorOrConflict = true
                    val tag = when (e.code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED,
                        FirebaseFirestoreException.Code.ABORTED,
                        FirebaseFirestoreException.Code.ALREADY_EXISTS -> "saveLogsIfAbsent.txConflictOrDenied"
                        FirebaseFirestoreException.Code.UNAVAILABLE,
                        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "saveLogsIfAbsent.txOfflineOrTimeout"
                        else -> "saveLogsIfAbsent.txError"
                    }
                    logFirestoreError(
                        "medication_log",
                        tag,
                        e,
                        "logId=${cand.logId} familyId=$familyId treatmentId=$treatmentId code=${e.code}"
                    )
                } catch (e: Exception) {
                    sawErrorOrConflict = true
                    logFirestoreError(
                        "medication_log",
                        "saveLogsIfAbsent.txUnexpectedError",
                        e,
                        "logId=${cand.logId} familyId=$familyId treatmentId=$treatmentId"
                    )
                }
            }

            if (sawErrorOrConflict) {
                val reconciledServer = runCatching { fetchCurrentLogs(forceServer = true) }
                    .getOrElse {
                        runCatching { fetchCurrentLogs(forceServer = false) }
                            .getOrElse { authoritativeById.values.toList() + resolvedTxLogs }
                    }
                backfillLogSnapshots(reconciledServer)
                return@withLock com.feliz.medfamilia.util.DailyTreatmentDosePlanner
                    .reconcileWithAuthoritativeLogs(
                        authoritativeLogs = reconciledServer,
                        candidates = resolvedTxLogs
                    )
            }

            return@withLock com.feliz.medfamilia.util.DailyTreatmentDosePlanner
                .reconcileWithAuthoritativeLogs(
                    authoritativeLogs = authoritativeById.values.toList() + resolvedTxLogs,
                    candidates = emptyList()
                )
        }
    }

    suspend fun markAsTaken(
        logId: String,
        horaReal: String,
        userId: String,
        fueraDeHorario: Boolean,
        razonFueraHorario: String? = null
    ) {
        val current = getLogById(logId)
        val famId = current?.familyId.orEmpty()
        requireFamilyPermission(famId, "marcar medicamentos como TOMADOS") { p -> p.medMarkTaken }
        val cleanReason = com.feliz.medfamilia.util.DoseJustificationPolicy
            .validateOffScheduleReason(fueraDeHorario, razonFueraHorario)
            .getOrThrow()
        ensureTreatmentOperationalForLog(logId)
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "tomado",
                "horaReal" to horaReal,
                "userId" to userId,
                "fueraDeHorario" to fueraDeHorario,
                "razon" to cleanReason
            )
        ).await()
        saveAuditLog(
            action = "mark_taken",
            entityType = "medication_log",
            entityId = logId,
            entityName = current?.medicationName.orEmpty().ifBlank { "Medicamento" },
            familyId = famId,
            beforeState = "estado=${current?.estado ?: "pendiente"}",
            afterState = "estado=tomado ($horaReal)${if (fueraDeHorario) " [fuera de horario]" else ""}",
            reason = cleanReason.orEmpty(),
            details = buildString {
                append("Medicamento ${current?.medicationName.orEmpty()} registrado como TOMADO.")
                if (fueraDeHorario && !cleanReason.isNullOrBlank()) {
                    append(" Motivo fuera de horario: $cleanReason.")
                }
            }
        )
    }

    class DoseAlreadyMarkedException(val markedByUid: String) :
        IllegalStateException("Esta dosis ya fue registrada por otro usuario.")

    class DoseExpiredException :
        IllegalStateException("Ya pasaron 24 h desde la hora programada. Esta dosis no se puede marcar, editar ni deshacer.")

    /**
     * Cierra automáticamente (sin descontar stock ni crear movimientos de inventario)
     * las dosis nuevas que superaron las 24 h desde su hora programada.
     * Nunca modifica dosis antiguas (`scheduledAtMillis < AUTO_CLOSURE_ACTIVATION_MILLIS`).
     */
    suspend fun autoCloseOverdueLogs(logs: List<MedicationLog>): List<MedicationLog> {
        val uid = getCurrentUserId() ?: return logs
        val nowMs = System.currentTimeMillis()
        val eligible = logs.filter { com.feliz.medfamilia.util.DoseAutoClosurePolicy.isEligibleForAutoClosure(it, nowMs) }
        if (eligible.isEmpty()) return logs

        val closedById = mutableMapOf<String, MedicationLog>()
        for (candidate in eligible) {
            try {
                var closedLog: MedicationLog? = null
                var closedReason = ""
                db.runTransaction { tx ->
                    val logRef = db.collection("medication_log").document(candidate.logId)
                    val logSnap = tx.get(logRef)
                    if (!logSnap.exists()) return@runTransaction
                    val estadoRaw = logSnap.getString("estado").orEmpty().lowercase()
                    val schedMs = logSnap.getLong("scheduledAtMillis") ?: 0L
                    if (estadoRaw != "pendiente" ||
                        schedMs < com.feliz.medfamilia.util.DoseAutoClosurePolicy.AUTO_CLOSURE_ACTIVATION_MILLIS ||
                        nowMs < schedMs + com.feliz.medfamilia.util.DoseAutoClosurePolicy.TWENTY_FOUR_HOURS_MS
                    ) return@runTransaction

                    val trId = logSnap.getString("treatmentId").orEmpty()
                    val fechaLog = logSnap.getString("fecha").orEmpty()
                    if (trId.isNotBlank()) {
                        val trSnap = tx.get(db.collection("treatments").document(trId))
                        if (!trSnap.exists()) return@runTransaction
                        val trObj = trSnap.toObject(Treatment::class.java) ?: return@runTransaction
                        if (!com.feliz.medfamilia.util.DoseAutoClosurePolicy.isTreatmentEligibleOnDate(
                                estado = trObj.estado,
                                archived = trObj.archived,
                                suspendedFrom = trObj.suspendedFrom,
                                suspendedUntil = trObj.suspendedUntil,
                                suspendedIndefinite = trObj.suspendedIndefinite,
                                suspensions = trObj.suspensions,
                                fecha = fechaLog
                            )
                        ) return@runTransaction
                    }

                    val medId = logSnap.getString("medicationId").orEmpty()
                    val isTm = trId.isNotBlank()
                    val medSnap = if (medId.isNotBlank()) {
                        tx.get(db.collection(if (isTm) "treatment_medications" else "medications").document(medId))
                    } else null
                    val liveStock = if (medSnap != null && medSnap.exists()) {
                        if (isTm) medSnap.getDouble("stockActual") ?: 0.0
                        else medSnap.getDouble("stockCantidad") ?: 0.0
                    } else null
                    val standaloneUnavail = if (medSnap != null && medSnap.exists() && !isTm) {
                        medSnap.getBoolean("stockDisponible") == false
                    } else false

                    closedReason = com.feliz.medfamilia.util.DoseAutoClosurePolicy.resolveAutoClosureReason(
                        stockAmount = liveStock,
                        isStandaloneUnavailable = standaloneUnavail
                    )
                    tx.update(
                        logRef,
                        mapOf(
                            "estado" to "olvidado",
                            "razon" to closedReason,
                            "missedSource" to com.feliz.medfamilia.util.DoseAutoClosurePolicy.MISSED_SOURCE_AUTO_24H,
                            "autoClosedAtMillis" to nowMs,
                            "autoClosedBy" to com.feliz.medfamilia.util.DoseAutoClosurePolicy.AUTO_CLOSED_BY_CLIENT,
                            "stockDeducted" to 0.0
                        )
                    )
                    closedLog = candidate.copy(
                        estado = "olvidado",
                        razon = closedReason,
                        missedSource = com.feliz.medfamilia.util.DoseAutoClosurePolicy.MISSED_SOURCE_AUTO_24H,
                        autoClosedAtMillis = nowMs,
                        autoClosedBy = com.feliz.medfamilia.util.DoseAutoClosurePolicy.AUTO_CLOSED_BY_CLIENT,
                        stockDeducted = 0.0
                    )
                }.await()

                val updated = closedLog
                if (updated != null) {
                    closedById[updated.logId] = updated
                    // Registro de auditoría idempotente (no se duplica si otra sesión reintenta).
                    runCatching {
                        val auditId = "auto_miss_${updated.logId}"
                        val actorName = runCatching { getUserName(uid) }.getOrDefault("")
                        db.collection("audit_logs").document(auditId).set(
                            mapOf(
                                "auditId" to auditId,
                                "action" to "auto_close_missed_24h",
                                "entityType" to "medication_log",
                                "entityId" to updated.logId,
                                "entityName" to updated.medicationName.ifBlank { "Medicamento" },
                                "familyId" to updated.familyId,
                                "userId" to uid,
                                "userName" to actorName,
                                "beforeState" to "estado=pendiente",
                                "afterState" to "estado=olvidado; missedSource=AUTO_24H; stockDeducted=0",
                                "reason" to closedReason,
                                "details" to "Cierre automático tras 24 h sin registro (sin descuento de stock).",
                                "result" to "ok",
                                "timestamp" to nowMs
                            )
                        ).await()
                    }
                }
            } catch (e: Exception) {
                Log.w("FirebaseRepo", "autoCloseOverdueLogs skipped for ${candidate.logId}: ${e.message}")
            }
        }
        return if (closedById.isEmpty()) logs else logs.map { closedById[it.logId] ?: it }
    }

    class PrivateInventoryConfirmationRequiredException(
        val medicationName: String
    ) : IllegalStateException(
        "No tienes acceso al inventario de $medicationName. Confirma explícitamente si deseas registrar la administración sin descontar existencias."
    )

    data class MedicationTakeResult(
        val log: MedicationLog,
        val actualDeducted: Double,
        val newStock: Double?,
        val inventoryItemId: String = "",
        val inventoryPrivate: Boolean = false,
        val stockUpdateStatus: String = ""
    )

    private data class InventoryAccessProbe(
        val accessible: Boolean,
        val inventoryFamilyId: String = "",
        val canWriteStock: Boolean = false
    )

    /**
     * Comprueba sin ocultar errores de red si la ficha centralizada `medications/{invId}`
     * es accesible y si el usuario actual puede descontar/restaurar existencias en su ámbito.
     */
    private suspend fun probeInventoryAccessForDose(
        invId: String,
        callerUid: String,
        logFamilyId: String,
        forDecrease: Boolean
    ): InventoryAccessProbe {
        if (invId.isBlank()) return InventoryAccessProbe(accessible = true, inventoryFamilyId = logFamilyId, canWriteStock = true)
        val snap = try {
            db.collection("medications").document(invId).get().await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return InventoryAccessProbe(accessible = false)
            }
            throw e
        }
        if (!snap.exists()) {
            return InventoryAccessProbe(accessible = true, inventoryFamilyId = logFamilyId, canWriteStock = false)
        }
        val invFam = snap.getString("familyId").orEmpty().trim()
        val invOwner = snap.getString("userId").orEmpty().trim()
        if (invFam == logFamilyId.trim()) {
            return InventoryAccessProbe(accessible = true, inventoryFamilyId = invFam, canWriteStock = true)
        }
        val canWrite = if (invFam.isBlank()) {
            invOwner.isNotBlank() && invOwner == callerUid
        } else {
            val ctx = runCatching { getEffectiveFamilyPermissions(invFam, callerUid) }.getOrNull()
            ctx != null && !ctx.isSuspended && (
                ctx.isPrimaryAdmin || (
                    if (forDecrease) {
                        ctx.permissions.stockDecrease || ctx.permissions.stockRegisterOut || ctx.permissions.stockAdjustQuantities || ctx.permissions.medMarkTaken
                    } else {
                        ctx.permissions.stockIncrease || ctx.permissions.stockRegisterIn || ctx.permissions.stockAdjustQuantities || ctx.permissions.medRevertAdministration
                    }
                    )
                )
        }
        return InventoryAccessProbe(
            accessible = canWrite,
            inventoryFamilyId = invFam,
            canWriteStock = canWrite
        )
    }

    suspend fun markAsTakenAtomic(
        logId: String,
        horaReal: String,
        userId: String,
        fueraDeHorario: Boolean,
        razonFueraHorario: String? = null,
        doseAmount: Double,
        isTreatmentMedication: Boolean,
        responsibleUserName: String = "",
        confirmWithoutStockUpdate: Boolean = false
    ): MedicationTakeResult {
        val current = getLogById(logId) ?: throw IllegalStateException("Registro no encontrado")
        if (com.feliz.medfamilia.util.DoseAutoClosurePolicy.isPast24HoursFromScheduled(current)) {
            throw DoseExpiredException()
        }
        val famId = current.familyId
        requireFamilyPermission(famId, "marcar medicamentos como TOMADOS") { p -> p.medMarkTaken }
        val cleanReason = com.feliz.medfamilia.util.DoseJustificationPolicy
            .validateOffScheduleReason(fueraDeHorario, razonFueraHorario)
            .getOrThrow()
        ensureTreatmentOperationalForLog(logId)
        val actorName = UserDisplayNameResolver.resolveDisplayName(
            responsibleUserName.ifBlank { runCatching { getUserName(userId) }.getOrNull().orEmpty() },
            userId
        )
        val preTmSnap = if (isTreatmentMedication && current.medicationId.isNotBlank()) {
            runCatching {
                db.collection("treatment_medications").document(current.medicationId).get().await()
            }.getOrNull()
        } else null
        val preTmInvId = preTmSnap?.getString("inventoryItemId").orEmpty().trim()
        val preMedName = preTmSnap?.getString("nombre").orEmpty().ifBlank { current.medicationName.ifBlank { "Medicamento" } }
        val invProbe = if (isTreatmentMedication && preTmInvId.isNotBlank()) {
            probeInventoryAccessForDose(
                invId = preTmInvId,
                callerUid = userId,
                logFamilyId = famId,
                forDecrease = true
            )
        } else {
            InventoryAccessProbe(accessible = true, inventoryFamilyId = famId, canWriteStock = true)
        }
        val invPrivateOrNoWrite = isTreatmentMedication && preTmInvId.isNotBlank() && !invProbe.accessible
        if (invPrivateOrNoWrite && !confirmWithoutStockUpdate) {
            throw PrivateInventoryConfirmationRequiredException(preMedName)
        }
        val logRef = db.collection("medication_log").document(logId)
        val today = com.feliz.medfamilia.util.DateTimeUtils.getTodayString()
        val nowTime = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString()
        val nowMillis = System.currentTimeMillis()
        var actualDeducted = 0.0
        var newStockOut: Double? = null
        var resolvedMedName = preMedName
        var resolvedInventoryId = ""
        var resolvedStockStatus = ""
        var updatedLog = current

        db.runTransaction { tx ->
            val logSnap = tx.get(logRef)
            if (!logSnap.exists()) throw IllegalStateException("Registro no encontrado")
            val estadoActual = logSnap.getString("estado").orEmpty().lowercase()
            val horaRealActual = logSnap.getString("horaReal").orEmpty()
            if (estadoActual != "pendiente" || horaRealActual.isNotBlank()) {
                throw DoseAlreadyMarkedException(logSnap.getString("userId").orEmpty())
            }
            val medId = logSnap.getString("medicationId").orEmpty()
            val txFamId = logSnap.getString("familyId").orEmpty()
            val txTreatId = logSnap.getString("treatmentId").orEmpty()
            val tmRef = if (isTreatmentMedication && medId.isNotBlank()) {
                db.collection("treatment_medications").document(medId)
            } else null
            val tmSnap = if (tmRef != null) tx.get(tmRef) else null
            val linkedInvId = tmSnap?.getString("inventoryItemId").orEmpty().trim()
            val useCentralized = !isTreatmentMedication || linkedInvId.isNotBlank()
            val targetMedId = if (linkedInvId.isNotBlank()) linkedInvId else medId
            resolvedInventoryId = if (useCentralized) targetMedId else ""
            val skipPrivateInv = invPrivateOrNoWrite && linkedInvId.isNotBlank()
            if (skipPrivateInv && !confirmWithoutStockUpdate) {
                throw PrivateInventoryConfirmationRequiredException(
                    tmSnap?.getString("nombre")?.takeIf { it.isNotBlank() } ?: resolvedMedName
                )
            }
            val medRef = if (!skipPrivateInv && targetMedId.isNotBlank()) {
                db.collection(if (useCentralized) "medications" else "treatment_medications").document(targetMedId)
            } else null
            val medSnap = if (medRef != null) {
                if (!isTreatmentMedication || linkedInvId.isNotBlank()) tx.get(medRef) else tmSnap
            } else null

            val prevStock = if (medSnap != null && medSnap.exists()) {
                if (useCentralized) medSnap.getDouble("stockCantidad") ?: 0.0
                else medSnap.getDouble("stockActual") ?: 0.0
            } else 0.0
            val trackStockEnabled = if (medSnap != null && medSnap.exists() && useCentralized) {
                medSnap.getBoolean("trackStock") != false
            } else true
            val standaloneAvailable = if (medSnap != null && medSnap.exists() && useCentralized) {
                medSnap.getBoolean("stockDisponible") != false
            } else true
            val canDeduct = !skipPrivateInv && invProbe.canWriteStock &&
                medSnap != null && medSnap.exists() && trackStockEnabled && standaloneAvailable
            val deduction = if (canDeduct) {
                com.feliz.medfamilia.util.DoseStockPolicy.computeDeduction(doseAmount, prevStock)
            } else {
                com.feliz.medfamilia.util.DoseStockPolicy.DeductionResult(0.0, prevStock)
            }
            actualDeducted = deduction.actualDeducted
            resolvedStockStatus = com.feliz.medfamilia.util.DoseStockPolicy.resolveTakenStockUpdateStatus(
                inventoryInaccessible = skipPrivateInv,
                canDeduct = canDeduct,
                actualDeducted = actualDeducted
            )
            resolvedMedName = medSnap?.getString("nombre")?.takeIf { it.isNotBlank() }
                ?: tmSnap?.getString("nombre")?.takeIf { it.isNotBlank() }
                ?: logSnap.getString("medicationName").orEmpty().ifBlank { "Medicamento" }
            val unitLabel = medSnap?.getString("inventoryUnit").orEmpty()
            // Los movimientos físicos siempre se registran en el ámbito del inventario real,
            // para no exponer movimientos de un inventario personal en el historial familiar.
            val movementFamilyId = if (useCentralized && linkedInvId.isNotBlank()) invProbe.inventoryFamilyId else txFamId

            tx.update(
                logRef,
                mapOf(
                    "estado" to "tomado",
                    "horaReal" to horaReal,
                    "userId" to userId,
                    "fueraDeHorario" to fueraDeHorario,
                    "razon" to cleanReason,
                    "stockDeducted" to actualDeducted,
                    "stockUpdateStatus" to resolvedStockStatus,
                    "inventoryItemId" to resolvedInventoryId
                )
            )
            if (medRef != null && medSnap != null && medSnap.exists() && actualDeducted > 1e-6) {
                newStockOut = deduction.newStock
                if (useCentralized) {
                    tx.update(
                        medRef,
                        mapOf(
                            "stockCantidad" to deduction.newStock,
                            "stockDisponible" to (deduction.newStock > 0.0),
                            "updatedAt" to nowMillis
                        )
                    )
                } else {
                    tx.update(medRef, mapOf("stockActual" to deduction.newStock))
                }
                val movId = UUID.randomUUID().toString()
                val movRef = db.collection("stock_movements").document(movId)
                tx.set(
                    movRef,
                    StockMovement(
                        movementId = movId,
                        familyId = movementFamilyId,
                        treatmentId = txTreatId,
                        medicationId = targetMedId,
                        medicationName = resolvedMedName,
                        fecha = today,
                        hora = nowTime,
                        accion = "consumo",
                        cantidadModificada = actualDeducted,
                        usuarioResponsable = actorName,
                        estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock),
                        estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(deduction.newStock),
                        logId = logId,
                        userId = userId,
                        tipoMovimiento = "SALIDA",
                        observaciones = if (isTreatmentMedication) {
                            "Salida automática por dosis administrada en tratamiento."
                        } else {
                            "Salida automática por consumo de dosis."
                        },
                        timestampMillis = nowMillis,
                        itemType = "MEDICATION",
                        unit = unitLabel,
                        stockBefore = prevStock,
                        stockAfter = deduction.newStock
                    )
                )
            } else {
                newStockOut = if (!skipPrivateInv && medSnap != null && medSnap.exists()) prevStock else null
            }
            updatedLog = current.copy(
                estado = "tomado",
                horaReal = horaReal,
                userId = userId,
                fueraDeHorario = fueraDeHorario,
                razon = cleanReason,
                stockDeducted = actualDeducted,
                stockUpdateStatus = resolvedStockStatus,
                inventoryItemId = resolvedInventoryId
            )
        }.await()

        saveAuditLog(
            action = "mark_taken",
            entityType = "medication_log",
            entityId = logId,
            entityName = resolvedMedName.ifBlank { "Medicamento" },
            familyId = famId,
            beforeState = "estado=${current.estado}",
            afterState = "estado=tomado ($horaReal)${if (fueraDeHorario) " [fuera de horario]" else ""}; stockUpdateStatus=$resolvedStockStatus; stockDeducted=$actualDeducted",
            reason = cleanReason.orEmpty(),
            details = buildString {
                append("Administración de $resolvedMedName registrada como TOMADO.")
                when (resolvedStockStatus) {
                    com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_DEDUCTED ->
                        append(" Inventario descontado (-${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(actualDeducted)}).")
                    com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_PRIVATE ->
                        append(" Confirmado explícitamente sin descontar stock (inventario privado inaccesible).")
                    com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_NO_STOCK ->
                        append(" Sin descuento de stock (inventario en 0).")
                    com.feliz.medfamilia.util.DoseStockPolicy.STOCK_STATUS_NOT_UPDATED_DISABLED ->
                        append(" Sin descuento de stock (control desactivado).")
                }
                if (fueraDeHorario && !cleanReason.isNullOrBlank()) {
                    append(" Motivo fuera de horario: $cleanReason.")
                }
            }
        )
        return MedicationTakeResult(
            log = updatedLog,
            actualDeducted = actualDeducted,
            newStock = newStockOut,
            inventoryItemId = resolvedInventoryId,
            inventoryPrivate = invPrivateOrNoWrite,
            stockUpdateStatus = resolvedStockStatus
        )
    }

    data class MedicationReversalResult(
        val log: MedicationLog,
        val previousState: String,
        val newState: String,
        val actorUid: String,
        val actorName: String,
        val date: String,
        val time: String,
        val treatmentName: String,
        val patientName: String,
        val reason: String = "",
        val newStock: Double? = null,
        val stockDelta: Double = 0.0,
        val legacyStockUnknown: Boolean = false,
        val inventoryItemId: String = ""
    )

    suspend fun reverseMedicationLogAtomic(
        logId: String,
        doseAmount: Double,
        isTreatmentMedication: Boolean,
        reason: String,
        expectedPreviousEstado: String = ""
    ): MedicationReversalResult {
        val cleanReason = com.feliz.medfamilia.util.DoseJustificationPolicy
            .validateMandatoryReason(reason)
            .getOrThrow()
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val current = getLogById(logId) ?: throw Exception("Registro no encontrado")
        requireFamilyPermission(current.familyId, "revertir registros de administración") { p ->
            p.medRevertAdministration || p.treatEditCompliance
        }
        if (!DateTimeUtils.isWithin24Hours(current.fecha, current.horaReal, current.horaProgramada) ||
            com.feliz.medfamilia.util.DoseAutoClosurePolicy.isPast24HoursFromScheduled(current)
        ) {
            throw DoseExpiredException()
        }
        ensureTreatmentOperationalForLog(logId)

        val date = DateTimeUtils.getTodayString()
        val time = DateTimeUtils.getCurrentTimeString()
        val nowMillis = System.currentTimeMillis()
        val actorName = UserDisplayNameResolver.resolveDisplayName(runCatching { getUserName(uid) }.getOrNull(), uid)
        val logRef = db.collection("medication_log").document(logId)

        val preLogInvId = current.inventoryItemId.trim().ifBlank {
            if (isTreatmentMedication && current.medicationId.isNotBlank()) {
                runCatching {
                    db.collection("treatment_medications").document(current.medicationId).get().await()
                        .getString("inventoryItemId").orEmpty().trim()
                }.getOrDefault("")
            } else ""
        }
        val revInvProbe = if (preLogInvId.isNotBlank()) {
            probeInventoryAccessForDose(
                invId = preLogInvId,
                callerUid = uid,
                logFamilyId = current.familyId,
                forDecrease = false
            )
        } else {
            InventoryAccessProbe(accessible = true, inventoryFamilyId = current.familyId, canWriteStock = true)
        }
        val revInvPrivate = preLogInvId.isNotBlank() && !revInvProbe.accessible
        val movQueryFamilyId = if (preLogInvId.isNotBlank() && revInvProbe.accessible) {
            revInvProbe.inventoryFamilyId
        } else {
            current.familyId
        }

        // Busca el último movimiento de consumo asociado a este log para enlazar revertsMovementId.
        val originalConsumoMovId = if (revInvPrivate) "" else runCatching {
            var q = db.collection("stock_movements")
                .whereEqualTo("logId", logId)
                .whereEqualTo("familyId", movQueryFamilyId)
            if (movQueryFamilyId.isBlank()) {
                q = q.whereEqualTo("userId", uid)
            }
            q.get().await().documents
                .filter { doc ->
                    doc.getString("accion") == "consumo" &&
                        doc.getBoolean("undone") != true
                }
                .maxByOrNull { doc -> doc.getLong("timestampMillis") ?: 0L }
                ?.id
                .orEmpty()
        }.getOrDefault("")

        var previousState = ""
        var newState = ""
        var newStockOut: Double? = null
        var deltaOut = 0.0
        var legacyUnknown = false
        var finalReason = cleanReason
        var resolvedInventoryId = ""
        var updatedLog = current
        var medName = current.medicationName.ifBlank { "Medicamento" }

        db.runTransaction { tx ->
            val logSnap = tx.get(logRef)
            if (!logSnap.exists()) throw IllegalStateException("Registro no encontrado")
            val estadoRaw = logSnap.getString("estado").orEmpty().lowercase()
            if (expectedPreviousEstado.isNotBlank()) {
                val expected = expectedPreviousEstado.trim().lowercase()
                val sameFamily = (estadoRaw == expected) ||
                    (expected in setOf("olvidado", "no_tomado", "no tomado") &&
                        estadoRaw in setOf("olvidado", "no_tomado", "no tomado"))
                if (!sameFamily) {
                    throw IllegalStateException("Este registro ya fue actualizado por otra operación. Recarga antes de revertir.")
                }
            }
            previousState = when (estadoRaw) {
                "tomado" -> "TOMADO"
                "olvidado", "no_tomado", "no tomado" -> "NO TOMADO"
                else -> throw IllegalStateException("Solo se puede revertir un registro TOMADO o NO TOMADO.")
            }
            newState = "PENDIENTE"
            val savedDeducted = if (logSnap.contains("stockDeducted") && logSnap.get("stockDeducted") is Number) {
                logSnap.getDouble("stockDeducted")
            } else null
            val savedStockStatus = logSnap.getString("stockUpdateStatus").orEmpty()
            val didDeduct = com.feliz.medfamilia.util.DoseStockPolicy.didDeductStock(savedStockStatus, savedDeducted)
            val medId = logSnap.getString("medicationId").orEmpty()
            val txFamId = logSnap.getString("familyId").orEmpty()
            val txTreatId = logSnap.getString("treatmentId").orEmpty()
            val logInvId = logSnap.getString("inventoryItemId").orEmpty().trim()
            val tmRef = if (logInvId.isBlank() && isTreatmentMedication && medId.isNotBlank()) {
                db.collection("treatment_medications").document(medId)
            } else null
            val tmSnap = if (tmRef != null) tx.get(tmRef) else null
            val resolvedInvId = logInvId.ifBlank { tmSnap?.getString("inventoryItemId").orEmpty().trim() }
            if (revInvPrivate && resolvedInvId.isNotBlank() && didDeduct) {
                throw SecurityException("Esta toma descontó del inventario privado de otro ámbito. Solo quien gestiona ese inventario puede revertirla para restaurar las existencias.")
            }
            val skipInvForReversal = (revInvPrivate && resolvedInvId.isNotBlank()) || !didDeduct
            val useCentralized = !isTreatmentMedication || resolvedInvId.isNotBlank()
            val targetMedId = if (resolvedInvId.isNotBlank()) resolvedInvId else medId
            resolvedInventoryId = if (useCentralized) targetMedId else ""
            val medRef = if (!skipInvForReversal && targetMedId.isNotBlank()) {
                db.collection(if (useCentralized) "medications" else "treatment_medications").document(targetMedId)
            } else null
            val medSnap = if (medRef != null) {
                if (useCentralized) tx.get(medRef) else tmSnap
            } else null

            val prevStock = if (medSnap != null && medSnap.exists()) {
                if (useCentralized) medSnap.getDouble("stockCantidad") ?: 0.0
                else medSnap.getDouble("stockActual") ?: 0.0
            } else 0.0
            medName = medSnap?.getString("nombre")?.takeIf { it.isNotBlank() }
                ?: tmSnap?.getString("nombre")?.takeIf { it.isNotBlank() }
                ?: logSnap.getString("medicationName").orEmpty().ifBlank { "Medicamento" }
            val unitLabel = medSnap?.getString("inventoryUnit").orEmpty()

            val rev = com.feliz.medfamilia.util.DoseStockPolicy.computeReversal(
                previousState = previousState,
                savedStockDeducted = savedDeducted,
                doseAmount = doseAmount,
                currentStock = prevStock,
                stockUpdateStatus = savedStockStatus
            )
            deltaOut = rev.delta
            legacyUnknown = if (revInvPrivate && !didDeduct) false else rev.isLegacyUnknown

            val reversalTrace = mapOf(
                "lastReversalReason" to cleanReason,
                "lastReversalByUid" to uid,
                "lastReversalByName" to actorName,
                "lastReversalAtMillis" to nowMillis,
                "lastReversalFromState" to previousState,
                "lastReversalToState" to newState
            )
            finalReason = cleanReason
            val updates: MutableMap<String, Any?> = mutableMapOf<String, Any?>(
                "estado" to "pendiente",
                "horaReal" to null,
                "fueraDeHorario" to false,
                "razon" to null,
                "userId" to uid,
                "stockDeducted" to rev.stockDeductedAfter,
                "stockUpdateStatus" to "",
                "missedSource" to ""
            ).apply { putAll(reversalTrace) }
            tx.update(logRef, updates)

            val movFamilyId = if (useCentralized && resolvedInvId.isNotBlank()) {
                revInvProbe.inventoryFamilyId
            } else {
                txFamId
            }
            if (!skipInvForReversal && medRef != null && medSnap != null && medSnap.exists() && kotlin.math.abs(rev.delta) > 1e-6) {
                newStockOut = rev.newStock
                if (resolvedInventoryId.isNotBlank()) {
                    tx.update(
                        medRef,
                        mapOf(
                            "stockCantidad" to rev.newStock,
                            "stockDisponible" to (rev.newStock > 0.0),
                            "updatedAt" to nowMillis
                        )
                    )
                } else {
                    tx.update(medRef, mapOf("stockActual" to rev.newStock))
                }
                val movId = UUID.randomUUID().toString()
                val movRef = db.collection("stock_movements").document(movId)
                tx.set(
                    movRef,
                    StockMovement(
                        movementId = movId,
                        familyId = movFamilyId,
                        treatmentId = txTreatId,
                        medicationId = resolvedInventoryId.ifBlank { medId },
                        medicationName = medName,
                        fecha = date,
                        hora = time,
                        accion = "reversion",
                        cantidadModificada = kotlin.math.abs(rev.delta),
                        usuarioResponsable = actorName,
                        estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock),
                        estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(rev.newStock),
                        logId = logId,
                        userId = uid,
                        tipoMovimiento = if (rev.delta >= 0.0) "ENTRADA" else "SALIDA",
                        observaciones = com.feliz.medfamilia.util.DoseJustificationPolicy.buildReversalObservation(
                            previousStateLabel = previousState,
                            newStateLabel = newState,
                            reason = cleanReason
                        ),
                        timestampMillis = nowMillis,
                        itemType = "MEDICATION",
                        unit = unitLabel,
                        stockBefore = prevStock,
                        stockAfter = rev.newStock,
                        revertsMovementId = originalConsumoMovId
                    )
                )
            } else {
                newStockOut = if (!skipInvForReversal && medSnap != null && medSnap.exists()) prevStock else null
            }

            updatedLog = current.copy(
                estado = "pendiente",
                horaReal = null,
                fueraDeHorario = false,
                razon = null,
                userId = uid,
                stockDeducted = rev.stockDeductedAfter,
                stockUpdateStatus = "",
                missedSource = "",
                lastReversalReason = cleanReason,
                lastReversalByUid = uid,
                lastReversalByName = actorName,
                lastReversalAtMillis = nowMillis,
                lastReversalFromState = previousState,
                lastReversalToState = newState
            )
        }.await()

        val treatment = current.treatmentId.takeIf { it.isNotBlank() }?.let { getTreatment(it) }
        val patientName = treatment?.patientName?.takeIf { it.isNotBlank() } ?: "Paciente"
        val treatmentName = treatment?.nombre.orEmpty()
        val legacyNote = if (legacyUnknown) " (Registro previo sin cantidad descontada guardada; no se restauró stock automáticamente.)" else ""

        saveAuditLog(
            action = "revert_medication_log",
            entityType = "medication_log",
            entityId = logId,
            entityName = medName,
            familyId = current.familyId,
            reason = finalReason,
            beforeState = "estado=$previousState",
            afterState = "estado=$newState; stockDelta=$deltaOut",
            details = "$actorName revirtió $medName de $patientName: $previousState -> $newState ($date $time).$legacyNote"
        )

        return MedicationReversalResult(
            log = updatedLog,
            previousState = previousState,
            newState = newState,
            actorUid = uid,
            actorName = actorName,
            date = date,
            time = time,
            treatmentName = treatmentName,
            patientName = patientName,
            reason = finalReason,
            newStock = newStockOut,
            stockDelta = deltaOut,
            legacyStockUnknown = legacyUnknown,
            inventoryItemId = resolvedInventoryId
        )
    }

    /**
     * Reversion real de administracion: devuelve TOMADO / NO TOMADO al estado original PENDIENTE.
     * No elimina historial; registra auditoria y devuelve datos para notificar.
     */
    suspend fun reverseMedicationLog(logId: String): MedicationReversalResult {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val current = getLogById(logId) ?: throw Exception("Registro no encontrado")
        requireFamilyPermission(current.familyId, "revertir registros de administración") { p ->
            p.medRevertAdministration || p.treatEditCompliance
        }
        if (!DateTimeUtils.isWithin24Hours(current.fecha, current.horaReal, current.horaProgramada) ||
            com.feliz.medfamilia.util.DoseAutoClosurePolicy.isPast24HoursFromScheduled(current)
        ) {
            throw DoseExpiredException()
        }
        ensureTreatmentOperationalForLog(logId)

        val previousState = when (current.estado.lowercase()) {
            "tomado" -> "TOMADO"
            "olvidado", "no_tomado", "no tomado" -> "NO TOMADO"
            else -> throw IllegalStateException("Solo se puede revertir un registro TOMADO o NO TOMADO.")
        }
        val newState = "PENDIENTE"
        val date = DateTimeUtils.getTodayString()
        val time = DateTimeUtils.getCurrentTimeString()
        val actorName = getUserName(uid)
        val reason = current.razon?.takeIf { it.isNotBlank() } ?: "Reversión de registro"

        val updates = mapOf(
            "estado" to "pendiente",
            "horaReal" to null,
            "fueraDeHorario" to false,
            "razon" to null,
            "missedSource" to "",
            "userId" to uid,
            "lastReversalReason" to reason,
            "lastReversalByUid" to uid,
            "lastReversalByName" to actorName,
            "lastReversalAtMillis" to System.currentTimeMillis(),
            "lastReversalFromState" to previousState,
            "lastReversalToState" to newState
        )
        db.collection("medication_log").document(logId).update(updates).await()

        val treatment = current.treatmentId.takeIf { it.isNotBlank() }?.let { getTreatment(it) }
        val patientName = treatment?.patientName?.takeIf { it.isNotBlank() } ?: "Paciente"
        val treatmentName = treatment?.nombre.orEmpty()
        val medName = current.medicationName.ifBlank { "Medicamento" }

        saveAuditLog(
            action = "revert_medication_log",
            entityType = "medication_log",
            entityId = logId,
            entityName = medName,
            familyId = current.familyId,
            reason = reason,
            beforeState = "estado=$previousState",
            afterState = "estado=$newState",
            details = "$actorName revirtió $medName de $patientName: $previousState -> $newState ($date $time)."
        )

        val updated = current.copy(
            estado = "pendiente",
            horaReal = null,
            fueraDeHorario = false,
            razon = null,
            missedSource = "",
            userId = uid,
            lastReversalReason = reason,
            lastReversalByUid = uid,
            lastReversalByName = actorName,
            lastReversalFromState = previousState,
            lastReversalToState = newState
        )
        return MedicationReversalResult(
            log = updated,
            previousState = previousState,
            newState = newState,
            actorUid = uid,
            actorName = actorName,
            date = date,
            time = time,
            treatmentName = treatmentName,
            patientName = patientName,
            reason = reason
        )
    }

    // Compatibilidad temporal: no usar para reversiones de estado.
    @Deprecated("Usar reverseMedicationLog para reversión TOMADO/NO TOMADO")
    suspend fun resetLog(logId: String) {
        val previous = runCatching { db.collection("medication_log").document(logId).get().await() }.getOrNull()
        val famId = previous?.getString("familyId") ?: ""
        requireFamilyPermission(famId, "revertir registros de administración") { p ->
            p.medRevertAdministration || p.treatEditCompliance
        }
        val beforeState = previous?.let { snap ->
            "estado=${snap.getString("estado")}; horaReal=${snap.getString("horaReal")}; razon=${snap.getString("razon")}"
        } ?: ""
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "pendiente",
                "horaReal" to null,
                "fueraDeHorario" to false,
                "razon" to null
            )
        ).await()
        saveAuditLog(
            action = "revert", entityType = "medication_log", entityId = logId,
            entityName = previous?.getString("medicationName") ?: "",
            familyId = famId,
            details = "Administración revertida a pendiente. La reversión queda registrada para consulta.",
            beforeState = beforeState,
            afterState = "estado=pendiente"
        )
    }

    suspend fun updateLogRazon(logId: String, razon: String) {
        val current = getLogById(logId)
        if (current != null && com.feliz.medfamilia.util.DoseAutoClosurePolicy.isPast24HoursFromScheduled(current)) {
            throw DoseExpiredException()
        }
        val famId = current?.familyId.orEmpty()
        requireFamilyPermission(famId, "marcar medicamentos como NO TOMADOS") { p -> p.medMarkNotTaken }
        ensureTreatmentOperationalForLog(logId)
        val uid = getCurrentUserId() ?: ""
        db.collection("medication_log").document(logId).update(
            mapOf(
                "estado" to "olvidado",
                "razon" to razon,
                "userId" to uid.ifBlank { current?.userId.orEmpty() },
                "missedSource" to com.feliz.medfamilia.util.DoseAutoClosurePolicy.MISSED_SOURCE_MANUAL
            )
        ).await()
        saveAuditLog(
            action = "mark_not_taken",
            entityType = "medication_log",
            entityId = logId,
            entityName = current?.medicationName.orEmpty().ifBlank { "Medicamento" },
            familyId = famId,
            reason = razon,
            beforeState = "estado=${current?.estado ?: "pendiente"}",
            afterState = "estado=olvidado",
            details = "Medicamento ${current?.medicationName.orEmpty()} registrado como NO TOMADO."
        )
    }

    private suspend fun ensureTreatmentOperationalForLog(logId: String) {
        val log = runCatching {
            db.collection("medication_log").document(logId).get().await()
                .toObject(MedicationLog::class.java)
        }.getOrNull() ?: return
        if (log.treatmentId.isBlank()) return
        val treatment = getTreatment(log.treatmentId) ?: return
        if (!TreatmentPolicies.canRegisterAdministrations(treatment)) {
            throw IllegalStateException(
                "El tratamiento esta ${treatment.estado.lowercase()}. No se pueden registrar nuevas administraciones."
            )
        }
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

    // â”€â”€â”€ PATIENTS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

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
        val toSave = if (patient.createdAt <= 0L) patient.copy(createdAt = System.currentTimeMillis()) else patient
        db.collection("patients").document(patient.patientId).set(toSave).await()
    }

    // â”€â”€â”€ STOCK (legacy) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun updateStock(medicationId: String, disponible: Boolean, sourceAction: String = "manual") {
        val med = runCatching {
            db.collection("medications").document(medicationId).get().await().toObject(Medication::class.java)
        }.getOrNull()
        val famId = med?.familyId.orEmpty()
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "modificar disponibilidad de inventario") { p ->
                when (sourceAction) {
                    "mark_taken" -> p.medMarkTaken
                    "revert" -> p.medRevertAdministration
                    else -> if (disponible) p.stockIncrease || p.stockRegisterIn || p.stockAdjustQuantities else p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities
                }
            }
        }
        db.collection("medications").document(medicationId).update(
            mapOf("stockDisponible" to disponible)
        ).await()
        if (sourceAction == "manual") {
            val prevStock = med?.stockCantidad ?: 0.0
            if (med?.stockDisponible != disponible) {
                val stockFormatted = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock)
                val prevText = if (med?.stockDisponible == true) "Disponible ($stockFormatted)" else "Agotado ($stockFormatted)"
                val newText = if (disponible) "Disponible ($stockFormatted)" else "Agotado ($stockFormatted)"
                val uid = getCurrentUserId()
                if (uid != null) {
                    val userName = UserDisplayNameResolver.resolveDisplayName(runCatching { getUserName(uid) }.getOrNull(), uid)
                    addStockMovement(
                        StockMovement(
                            movementId = UUID.randomUUID().toString(),
                            familyId = famId,
                            treatmentId = "",
                            medicationId = medicationId,
                            medicationName = med?.nombre.orEmpty().ifBlank { "Medicamento" },
                            fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                            hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                            accion = "disponibilidad",
                            cantidadModificada = 0.0,
                            usuarioResponsable = userName,
                            estadoAnterior = prevText,
                            estadoNuevo = newText,
                            userId = uid,
                            tipoMovimiento = if (disponible) "ENTRADA" else "SALIDA",
                            observaciones = if (disponible) {
                                "Disponibilidad activada manualmente en inventario."
                            } else {
                                "Marcado manualmente como agotado / sin stock."
                            },
                            timestampMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
            saveAuditLog(
                action = "update_stock",
                entityType = "stock",
                entityId = medicationId,
                entityName = med?.nombre.orEmpty(),
                familyId = famId,
                beforeState = "stockDisponible=${med?.stockDisponible}",
                afterState = "stockDisponible=$disponible",
                details = "Estado de inventario cambiado a ${if (disponible) "disponible" else "agotado"}."
            )
        }
    }

    suspend fun updateStockCantidad(
        medicationId: String,
        cantidad: Double,
        sourceAction: String = "manual",
        logId: String = "",
        reason: String = ""
    ) {
        if (cantidad < 0.0) {
            throw IllegalArgumentException("Las existencias no pueden ser negativas.")
        }
        val med = db.collection("medications").document(medicationId).get().await()
            .toObject(Medication::class.java)
            ?: throw IllegalStateException("Medicamento no encontrado en el inventario.")
        val famId = med.familyId
        val prevStock = med.stockCantidad
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "modificar existencias de inventario") { p ->
                when (sourceAction) {
                    "mark_taken" -> p.medMarkTaken
                    "revert" -> p.medRevertAdministration
                    "shopping" -> p.shopMarkPurchased || p.stockIncrease
                    else -> p.stockAdjustQuantities ||
                        (cantidad > prevStock && (p.stockIncrease || p.stockRegisterIn)) ||
                        (cantidad < prevStock && (p.stockDecrease || p.stockRegisterOut))
                }
            }
        }
        db.collection("medications").document(medicationId).update(
            mapOf(
                "stockCantidad" to cantidad,
                "stockDisponible" to (cantidad > 0.0),
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
        val delta = cantidad - prevStock
        if (kotlin.math.abs(delta) > 1e-6 || sourceAction == "mark_taken" || sourceAction == "revert") {
            val tipoMovimiento = when (sourceAction) {
                "mark_taken" -> "SALIDA"
                else -> if (delta >= 0.0) "ENTRADA" else "SALIDA"
            }
            val accion = when (sourceAction) {
                "mark_taken" -> "consumo"
                "revert" -> "reversion"
                "shopping" -> "reposicion"
                else -> if (delta >= 0.0) "entrada" else "salida"
            }
            val obs = when (sourceAction) {
                "mark_taken" -> "Salida automática por consumo de dosis."
                "revert" -> if (reason.isNotBlank()) "Reversión de administración ($reason)." else "Reversión de administración registrada."
                "shopping" -> "Entrada por reposición desde lista de compras."
                else -> if (delta >= 0.0) {
                    "Entrada manual de inventario (+${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(delta)})."
                } else {
                    "Salida manual de inventario (-${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(kotlin.math.abs(delta))})."
                }
            }
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = "",
                medicationId = medicationId,
                medicationName = med?.nombre.orEmpty(),
                tipoMovimiento = tipoMovimiento,
                accion = accion,
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = cantidad,
                observaciones = obs,
                logId = logId
            )
        }
        if (sourceAction == "manual") {
            saveAuditLog(
                action = "update_stock",
                entityType = "stock",
                entityId = medicationId,
                entityName = med?.nombre.orEmpty(),
                familyId = famId,
                beforeState = "stock=$prevStock",
                afterState = "stock=$cantidad",
                details = "Modificó el stock de ${med?.nombre.orEmpty()} de $prevStock a $cantidad."
            )
        }
    }

    // â”€â”€â”€ TREATMENTS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun getPersonalTreatments(uid: String): List<Treatment> {
        return try {
            val result = db.collection("treatments")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await()
            result.toObjects(Treatment::class.java).filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getPersonalTreatments failed", e)
            emptyList()
        }
    }

    suspend fun getTreatments(familyId: String = ""): List<Treatment> {
        val uid = getCurrentUserId() ?: return emptyList()  // ← AÑADIR
        return try {
            if (familyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(familyId, uid)
                if (!ctx.isPrimaryAdmin && !ctx.permissions.treatView) return emptyList()
            }
            val query = if (familyId.isNotBlank()) {
                db.collection("treatments").whereEqualTo("familyId", familyId)
            } else {
                db.collection("treatments")
                    .whereEqualTo("userId", uid)    // ← AÑADIR
                    .whereEqualTo("familyId", "")  // ← AÑADIR
            }
            val result = query.get().await()
            result.toObjects(Treatment::class.java).filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getTreatments failed", e)
            emptyList()
        }
    }

    suspend fun getAllTreatments(): List<Treatment> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val personal = getPersonalTreatments(uid)
            val families = runCatching { getUserFamilies() }.getOrDefault(emptyList())
            val shared = families.flatMap { fam -> getTreatments(fam.familyId) }
            (personal + shared)
                .distinctBy { it.treatmentId }
                .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllTreatments failed", e)
            emptyList()
        }
    }

    data class TreatmentCatalogSnapshot(
        val medicationNames: List<String> = emptyList(),
        val nextActivitySortKey: String = "",
        val nextActivityLabel: String = "",
        val lastActivitySortKey: String = ""
    )

    suspend fun getAllArchivedTreatmentsForUser(uid: String, familyIds: List<String>): List<Treatment> {
        return try {
            coroutineScope {
                val personalDeferred = async {
                    runCatching {
                        db.collection("treatments")
                            .whereEqualTo("userId", uid)
                            .whereEqualTo("familyId", "")
                            .get().await()
                            .toObjects(Treatment::class.java)
                            .filter { it.archived }
                    }.getOrDefault(emptyList())
                }
                val familyDeferred = familyIds.filter { it.isNotBlank() }.distinct().chunked(10).map { chunk ->
                    async {
                        runCatching {
                            db.collection("treatments")
                                .whereIn("familyId", chunk)
                                .get().await()
                                .toObjects(Treatment::class.java)
                                .filter { it.archived }
                        }.getOrDefault(emptyList())
                    }
                }
                (personalDeferred.await() + familyDeferred.awaitAll().flatten()).distinctBy { it.treatmentId }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllArchivedTreatmentsForUser failed", e)
            emptyList()
        }
    }

    suspend fun getTreatmentMedicationsMap(
        treatmentIds: List<String>,
        treatments: List<Treatment>? = null
    ): Map<String, List<TreatmentMedication>> {
        val cleanIds = treatmentIds.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return emptyMap()
        return try {
            val knownFamByTid = treatments?.associate { it.treatmentId to it.familyId }.orEmpty()
            val groupedByFamily = mutableMapOf<String, MutableList<String>>()
            for (tid in cleanIds) {
                val resolvedFid = knownFamByTid[tid] ?: getTreatment(tid)?.familyId
                if (resolvedFid != null) {
                    groupedByFamily.getOrPut(resolvedFid) { mutableListOf() }.add(tid)
                } else {
                    Log.w("FirebaseRepo", "getTreatmentMedicationsMap skipped unresolved treatmentId=$tid")
                }
            }
            coroutineScope {
                groupedByFamily.flatMap { (fid, ids) ->
                    ids.distinct().chunked(30).map { chunk ->
                        async {
                            runCatching {
                                db.collection("treatment_medications")
                                    .whereEqualTo("familyId", fid)
                                    .whereIn("treatmentId", chunk)
                                    .get().await()
                                    .toObjects(TreatmentMedication::class.java)
                                    .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                            }.onFailure { err ->
                                logFirestoreError("treatment_medications", "getTreatmentMedicationsMap", err, "familyId=$fid chunkSize=${chunk.size}")
                            }.getOrDefault(emptyList())
                        }
                    }
                }.awaitAll().flatten().groupBy { it.treatmentId }
            }
        } catch (e: Exception) {
            logFirestoreError("treatment_medications", "getTreatmentMedicationsMap", e, "count=${cleanIds.size}")
            emptyMap()
        }
    }

    suspend fun getTreatmentCatalogSnapshots(
        treatments: List<Treatment>
    ): Map<String, TreatmentCatalogSnapshot> {
        if (treatments.isEmpty()) return emptyMap()
        return try {
            val medsByTreatment = getTreatmentMedicationsMap(treatments.map { it.treatmentId }, treatments)
            val allMeds = medsByTreatment.values.flatten()
            val allMedIds = allMeds.map { it.medicationId }.filter { it.isNotBlank() }.distinct()
            val famByMedId = allMeds.associate { it.medicationId to it.familyId }
            val schedulesByMed = if (allMedIds.isNotEmpty()) {
                getSchedulesForMedications(allMedIds, familyIdByMedId = famByMedId)
            } else emptyMap()
            val today = java.time.LocalDate.now()
            val todayIso = today.toString()
            val nowHHmm = DateTimeUtils.getCurrentTimeString()

            treatments.associate { tr ->
                val meds = medsByTreatment[tr.treatmentId].orEmpty()
                val medNames = meds.map { it.nombre.trim() }.filter { it.isNotBlank() }.distinct()
                val isActive = tr.estado.equals("Activo", ignoreCase = true) && !tr.archived
                var bestKey = ""
                var bestLabel = ""
                if (isActive && meds.isNotEmpty()) {
                    val candidates = mutableListOf<Pair<String, String>>()
                    meds.forEach { med ->
                        val medSchedules = schedulesByMed[med.medicationId].orEmpty()
                        medSchedules.forEach { sched ->
                            val hora = DateTimeUtils.normalizeHourMinute(sched.horaProgramada) ?: return@forEach
                            val diasLower = sched.diasSemana.map { it.lowercase(java.util.Locale.ROOT) }
                            val matchesToday = diasLower.isEmpty() || diasLower.any { it.contains("diario") } ||
                                diasLower.any { dayAbbrevMatches(today.dayOfWeek, it) }
                            if (matchesToday && hora >= nowHHmm) {
                                candidates += ("$todayIso $hora" to "Hoy $hora · ${med.nombre}")
                            } else {
                                val nextDay = today.plusDays(1)
                                candidates += ("$nextDay $hora" to "Próx. $hora · ${med.nombre}")
                            }
                        }
                    }
                    val chosen = candidates.minByOrNull { it.first }
                    if (chosen != null) {
                        bestKey = chosen.first
                        bestLabel = chosen.second
                    }
                }
                val lastKey = tr.completedDate.takeIf { it.isNotBlank() }?.let { "$it ${tr.completedTime.ifBlank { "00:00" }}" }
                    ?: tr.reopenedAt.takeIf { it.isNotBlank() }
                    ?: tr.finalizedAt.takeIf { it.isNotBlank() }
                    ?: tr.fechaInicio.ifBlank { "" }

                tr.treatmentId to TreatmentCatalogSnapshot(
                    medicationNames = medNames,
                    nextActivitySortKey = bestKey,
                    nextActivityLabel = bestLabel,
                    lastActivitySortKey = lastKey
                )
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getTreatmentCatalogSnapshots failed", e)
            emptyMap()
        }
    }

    private fun dayAbbrevMatches(day: java.time.DayOfWeek, raw: String): Boolean {
        return when (day) {
            java.time.DayOfWeek.MONDAY -> raw.startsWith("lun")
            java.time.DayOfWeek.TUESDAY -> raw.startsWith("mar")
            java.time.DayOfWeek.WEDNESDAY -> raw.startsWith("mie") || raw.startsWith("mié")
            java.time.DayOfWeek.THURSDAY -> raw.startsWith("jue")
            java.time.DayOfWeek.FRIDAY -> raw.startsWith("vie")
            java.time.DayOfWeek.SATURDAY -> raw.startsWith("sab") || raw.startsWith("sáb")
            java.time.DayOfWeek.SUNDAY -> raw.startsWith("dom")
        }
    }

    suspend fun getArchivedTreatments(uid: String, familyId: String = ""): List<Treatment> {
        return try {
            val personal = db.collection("treatments")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await()
                .toObjects(Treatment::class.java)
                .filter { it.archived }
            val family = if (familyId.isNotBlank()) {
                db.collection("treatments")
                    .whereEqualTo("familyId", familyId)
                    .get().await()
                    .toObjects(Treatment::class.java)
                    .filter { it.archived }
            } else emptyList()
            (personal + family).distinctBy { it.treatmentId }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getArchivedTreatments failed", e)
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
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val existing = try {
            db.collection("treatments").document(treatment.treatmentId).get().await()
                .toObject(Treatment::class.java)
        } catch (e: Exception) {
            null
        }
        if (existing != null) {
            val currentOwner = TreatmentPolicies.ownerId(existing)
            if (existing.familyId.isNotBlank()) {
                requireFamilyPermission(existing.familyId, "modificar tratamientos") { p -> p.treatEdit }
            } else if (currentOwner.isNotBlank() && currentOwner != uid) {
                throw SecurityException("Solo el propietario original puede modificar este tratamiento.")
            }
            if (TreatmentPolicies.isFinalized(existing)) {
                throw IllegalStateException("El tratamiento esta finalizado. Usa la reapertura autorizada.")
            }
            if (!TreatmentPolicies.canEdit(existing)) {
                throw IllegalStateException(
                    "El tratamiento esta ${existing.estado.lowercase()}. No se pueden modificar sus datos generales."
                )
            }
        } else if (treatment.familyId.isNotBlank()) {
            requireFamilyPermission(treatment.familyId, "crear y vincular tratamientos familiares") { p ->
                p.treatCreate && p.treatLinkToFamily
            }
            if (treatment.assignedMemberUids.isNotEmpty()) {
                requireFamilyPermission(treatment.familyId, "asignar responsables al tratamiento") { p ->
                    p.treatAssignMembers
                }
            }
        }
        val owner = existing?.let { TreatmentPolicies.ownerId(it) }
            ?: treatment.ownerId.ifBlank { treatment.createdBy.ifBlank { uid } }
        val creator = existing?.createdBy?.ifBlank { owner }
            ?: treatment.createdBy.ifBlank { owner }
        val effectiveFamilyId = existing?.familyId ?: treatment.familyId
        val requestedPatientId = treatment.patientId.trim()
        var resolvedPatientName = treatment.patientName.trim()
        if (requestedPatientId.isNotBlank() && requestedPatientId != existing?.patientId?.trim()) {
            val patSnap = try {
                db.collection("patients").document(requestedPatientId).get().await()
            } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    throw SecurityException("No tienes permiso para asociar el paciente seleccionado.")
                }
                null
            }
            if (patSnap != null && patSnap.exists()) {
                val pat = patSnap.toObject(Patient::class.java)
                if (pat != null) {
                    if (pat.familyId.isNotBlank()) {
                        requireFamilyPermission(pat.familyId, "consultar el paciente seleccionado") { p -> p.patientsView }
                        if (effectiveFamilyId.isNotBlank() && pat.familyId != effectiveFamilyId) {
                            throw SecurityException("El paciente seleccionado pertenece a otra familia.")
                        }
                    } else if (pat.userId.isNotBlank() && pat.userId != uid) {
                        throw SecurityException("No tienes permiso para asociar este paciente personal.")
                    }
                    if (resolvedPatientName.isBlank()) {
                        resolvedPatientName = pat.nombre.trim()
                    }
                }
            }
        }
        val actorName = runCatching { getUserName(uid) }.getOrDefault("")
        val nowMillis = System.currentTimeMillis()
        val existingAssignments = existing?.let {
            com.feliz.medfamilia.util.TreatmentProfessionalHelper.hydrateAssignments(it)
        }.orEmpty()
        val incomingAssignments = if (treatment.professionalAssignments.isNotEmpty()) {
            treatment.professionalAssignments
        } else {
            com.feliz.medfamilia.util.TreatmentProfessionalHelper.hydrateAssignments(treatment)
        }
        val activeIncoming = incomingAssignments
            .filter { it.active }
            .map { a ->
                com.feliz.medfamilia.util.ProfessionalSelectionInput(
                    doctorId = a.doctorId,
                    displayName = a.displayName,
                    specialty = a.specialty,
                    role = a.role,
                    associatedAt = a.associatedAt.takeIf { it > 0L } ?: a.startedAt
                )
            }
        val latestChangeReason = incomingAssignments
            .lastOrNull { it.reason.isNotBlank() }?.reason.orEmpty()
        val assignmentPolicy = com.feliz.medfamilia.util.TreatmentProfessionalHelper.applyAssignmentChangesWithPolicy(
            existingAssignments = existingAssignments,
            nextSelections = activeIncoming,
            actorUid = uid,
            actorName = actorName,
            reason = latestChangeReason,
            nowMillis = nowMillis,
            manualPrimaryOverride = treatment.primaryProfessionalManuallySet,
            previousManualOverride = existing?.primaryProfessionalManuallySet ?: false
        )
        val mergedAssignments = assignmentPolicy.assignments
        val projected = com.feliz.medfamilia.util.TreatmentProfessionalHelper.projectLegacyFields(mergedAssignments)
        val toSave = treatment.copy(
            // La relacion con la familia solo cambia mediante desvinculacion
            // auditada; una edicion normal no debe dejar registros huerfanos.
            familyId = effectiveFamilyId,
            patientId = requestedPatientId,
            patientName = resolvedPatientName,
            professionalIds = projected.activeDoctorIds,
            primaryProfessionalId = projected.primaryDoctorId,
            primaryProfessionalManuallySet = assignmentPolicy.primaryProfessionalManuallySet,
            responsibleProfessional = projected.responsibleSummary,
            professionalAssignments = mergedAssignments,
            // El creador siempre conserva acceso privado aun si comparte.
            userId = treatment.userId.ifBlank { creator },
            ownerId = owner,
            createdBy = creator,
            createdAt = existing?.createdAt?.takeIf { it > 0L }
                ?: treatment.createdAt.takeIf { it > 0L }
                ?: nowMillis,
            // El estado solo cambia mediante las operaciones auditadas.
            estado = existing?.estado ?: treatment.estado,
            archived = existing?.archived ?: treatment.archived,
            finalizedAt = existing?.finalizedAt ?: treatment.finalizedAt,
            finalizedBy = existing?.finalizedBy ?: treatment.finalizedBy,
            finalizationReason = existing?.finalizationReason ?: treatment.finalizationReason,
            reopenedAt = existing?.reopenedAt ?: treatment.reopenedAt,
            reopenedBy = existing?.reopenedBy ?: treatment.reopenedBy,
            completedAt = existing?.completedAt ?: treatment.completedAt,
            completedDate = existing?.completedDate ?: treatment.completedDate,
            completedTime = existing?.completedTime ?: treatment.completedTime,
            completedByUid = existing?.completedByUid ?: treatment.completedByUid,
            completedByName = existing?.completedByName ?: treatment.completedByName,
            completionTotalSessions = existing?.completionTotalSessions ?: treatment.completionTotalSessions,
            completionCompletedSessions = existing?.completionCompletedSessions ?: treatment.completionCompletedSessions,
            completionPercentage = existing?.completionPercentage ?: treatment.completionPercentage,
            completionDurationText = existing?.completionDurationText ?: treatment.completionDurationText,
            completionRecorded = existing?.completionRecorded ?: treatment.completionRecorded,
            suspensions = existing?.suspensions ?: treatment.suspensions
        )
        db.collection("treatments")
            .document(treatment.treatmentId)
            .set(toSave).await()
        val patientChangeNote = com.feliz.medfamilia.util.TreatmentPatientAssociationHelper.describeAssociationChange(
            previousPatientId = existing?.patientId.orEmpty(),
            previousPatientName = existing?.patientName.orEmpty(),
            newPatientId = toSave.patientId,
            newPatientName = toSave.patientName
        )
        val professionalChangeNote = com.feliz.medfamilia.util.TreatmentProfessionalHelper.describeAssignmentDiff(
            previous = existingAssignments,
            next = toSave.professionalAssignments
        ).ifBlank {
            com.feliz.medfamilia.util.TreatmentProfessionalHelper.describeAssociationChange(
                previousIds = existing?.professionalIds.orEmpty(),
                newIds = toSave.professionalIds,
                previousSummary = existing?.responsibleProfessional.orEmpty(),
                newSummary = toSave.responsibleProfessional
            )
        }
        saveAuditLog(
            action = if (existing == null) "create_treatment" else "update_treatment",
            entityType = "treatment",
            entityId = toSave.treatmentId,
            entityName = toSave.nombre,
            familyId = toSave.familyId,
            beforeState = existing?.let {
                "nombre=${it.nombre}; patientId=${it.patientId}; paciente=${it.patientName}; primaryProf=${it.primaryProfessionalId}; professionalIds=${it.professionalIds.joinToString(",")}; profesional=${it.responsibleProfessional}; inicio=${it.fechaInicio}; fin=${it.fechaFin}; estado=${it.estado}"
            } ?: "",
            afterState = "nombre=${toSave.nombre}; patientId=${toSave.patientId}; paciente=${toSave.patientName}; primaryProf=${toSave.primaryProfessionalId}; professionalIds=${toSave.professionalIds.joinToString(",")}; profesional=${toSave.responsibleProfessional}; inicio=${toSave.fechaInicio}; fin=${toSave.fechaFin}; estado=${toSave.estado}",
            details = buildString {
                append(
                    if (existing == null) "Tratamiento creado por su propietario."
                    else "Datos generales del tratamiento modificados por su propietario; historial clinico intacto."
                )
                if (patientChangeNote.isNotBlank()) {
                    append(" ")
                    append(patientChangeNote)
                }
                if (professionalChangeNote.isNotBlank()) {
                    append(" ")
                    append(professionalChangeNote)
                }
            }
        )
    }

    /** Finalizacion definitiva e irreversible para usuarios ordinarios. */
    suspend fun finalizeTreatment(
        treatmentId: String,
        effectiveDate: String,
        reason: String = ""
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(Exception("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(Exception("Tratamiento no encontrado"))
        return try {
            if (treatment.familyId.isNotBlank()) {
                requireFamilyPermission(treatment.familyId, "finalizar tratamientos") { p -> p.treatFinalize }
            } else if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede finalizar el tratamiento.")
            }
            if (TreatmentPolicies.isFinalized(treatment)) {
                throw IllegalStateException("El tratamiento ya esta finalizado.")
            }
            val date = effectiveDate.ifBlank { DateTimeUtils.getTodayString() }
            val effective = TreatmentTimeCalculator.parseDate(date)
                ?: throw IllegalArgumentException("Indica una fecha efectiva valida para finalizar.")
            val startDate = TreatmentTimeCalculator.parseDate(treatment.fechaInicio)
            if (startDate != null && effective.isBefore(startDate)) {
                throw IllegalArgumentException("La fecha de finalizacion no puede ser anterior al inicio del tratamiento.")
            }
            // Una suspension abierta se cierra en la fecha efectiva para que el
            // tiempo efectivo no siga contabilizando dias posteriores al cierre.
            val closedSuspensions = treatment.suspensions.map { period ->
                if (period.toDate.isBlank()) {
                    val from = TreatmentTimeCalculator.parseDate(period.fromDate)
                    val closing = if (from != null && from.isAfter(effective)) period.fromDate else date
                    period.copy(toDate = closing, indefinite = false)
                } else period
            }
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "estado" to "Finalizado",
                    "fechaFin" to date,
                    "finalizedAt" to DateTimeUtils.getTodayString(),
                    "finalizedBy" to uid,
                    "finalizationReason" to reason,
                    "archived" to false,
                    "suspendedFrom" to "",
                    "suspendedUntil" to "",
                    "suspendedIndefinite" to false,
                    "suspendReason" to "",
                    "suspensions" to closedSuspensions
                )
            ).await()
            saveAuditLog(
                action = "finalize_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                beforeState = "estado=${treatment.estado}; fechaFin=${treatment.fechaFin}",
                afterState = "estado=Finalizado; fechaFin=$date",
                details = "Tratamiento finalizado. Nuevas administraciones y modificaciones bloqueadas; historial conservado."
            )
            notifyFamilyMembers(
                familyId = treatment.familyId,
                message = "${treatment.nombre} fue finalizado el $date. El historial y los reportes siguen disponibles.",
                type = "treatment",
                targetRoute = "treatment_detail/$treatmentId",
                treatmentId = treatmentId,
                excludeUid = uid
            )
            Result.success(Unit)
        } catch (e: Exception) {
            saveAuditLog(
                action = "finalize_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                result = "error: ${e.message}"
            )
            Result.failure(e)
        }
    }

    /** Suspension temporal o indefinida; no genera omisiones falsas. */
    suspend fun suspendTreatment(
        treatmentId: String,
        fromDate: String,
        untilDate: String,
        indefinite: Boolean,
        reason: String = ""
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(Exception("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(Exception("Tratamiento no encontrado"))
        return try {
            if (treatment.familyId.isNotBlank()) {
                requireFamilyPermission(treatment.familyId, "suspender tratamientos") { p -> p.treatFinalize }
            } else if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede suspender el tratamiento.")
            }
            if (TreatmentPolicies.isFinalized(treatment)) {
                throw IllegalStateException("Un tratamiento finalizado no puede suspenderse.")
            }
            if (TreatmentPolicies.isSuspended(treatment)) {
                throw IllegalStateException("El tratamiento ya esta suspendido.")
            }
            val from = fromDate.ifBlank { DateTimeUtils.getTodayString() }
            val fromParsed = TreatmentTimeCalculator.parseDate(from)
                ?: throw IllegalArgumentException("Indica una fecha de inicio de suspension valida.")
            val until = if (indefinite) "" else untilDate
            if (!indefinite) {
                val untilParsed = TreatmentTimeCalculator.parseDate(until)
                    ?: throw IllegalArgumentException("Indica la fecha prevista de reanudacion o marca la suspension como indefinida.")
                if (untilParsed.isBefore(fromParsed)) {
                    throw IllegalArgumentException("La reanudacion prevista no puede ser anterior al inicio de la suspension.")
                }
            }
            val history = treatment.suspensions + TreatmentSuspension(
                fromDate = from,
                toDate = until,
                indefinite = indefinite,
                reason = reason
            )
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "estado" to "Suspendido",
                    "suspendedFrom" to from,
                    "suspendedUntil" to until,
                    "suspendedIndefinite" to indefinite,
                    "suspendReason" to reason,
                    "suspensions" to history
                )
            ).await()
            saveAuditLog(
                action = "suspend_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                beforeState = "estado=${treatment.estado}",
                afterState = "estado=Suspendido; desde=$from; hasta=${until.ifBlank { "indefinida" }}",
                details = "Tratamiento suspendido; no se contabilizan nuevas administraciones como cumplidas."
            )
            notifyFamilyMembers(
                familyId = treatment.familyId,
                message = "${treatment.nombre} fue suspendido desde $from" +
                    if (indefinite) " de forma indefinida." else " hasta $until.",
                type = "treatment",
                targetRoute = "treatment_detail/$treatmentId",
                treatmentId = treatmentId,
                excludeUid = uid
            )
            Result.success(Unit)
        } catch (e: Exception) {
            saveAuditLog(
                action = "suspend_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                result = "error: ${e.message}"
            )
            Result.failure(e)
        }
    }

    /** Reactivacion solicitada y confirmada por el propietario. */
    suspend fun reactivateTreatment(
        treatmentId: String,
        reactivationDate: String,
        reason: String = ""
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(Exception("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(Exception("Tratamiento no encontrado"))
        return try {
            if (treatment.familyId.isNotBlank()) {
                requireFamilyPermission(treatment.familyId, "reactivar tratamientos") { p -> p.treatFinalize }
            } else if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede reactivar el tratamiento.")
            }
            if (!TreatmentPolicies.isSuspended(treatment)) {
                throw IllegalStateException("El tratamiento no esta suspendido.")
            }
            val date = reactivationDate.ifBlank { DateTimeUtils.getTodayString() }
            val reactivated = TreatmentTimeCalculator.parseDate(date)
                ?: throw IllegalArgumentException("Indica una fecha de reactivacion valida.")
            val suspensionStart = TreatmentTimeCalculator.parseDate(treatment.suspendedFrom)
            if (suspensionStart != null && reactivated.isBefore(suspensionStart)) {
                throw IllegalArgumentException("La reactivacion no puede ser anterior al inicio de la suspension.")
            }
            val history = treatment.suspensions.map { period ->
                if (period.toDate.isBlank()) period.copy(toDate = date, indefinite = false) else period
            }
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "estado" to "Activo",
                    "suspendedFrom" to "",
                    "suspendedUntil" to "",
                    "suspendedIndefinite" to false,
                    "suspendReason" to "",
                    "suspensions" to history
                )
            ).await()
            saveAuditLog(
                action = "reactivate_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                beforeState = "estado=Suspendido; desde=${treatment.suspendedFrom}",
                afterState = "estado=Activo; reanudado=$date",
                details = "Tratamiento reactivado con confirmacion del propietario."
            )
            notifyFamilyMembers(
                familyId = treatment.familyId,
                message = "${treatment.nombre} fue reactivado el $date.",
                type = "treatment",
                targetRoute = "treatment_detail/$treatmentId",
                treatmentId = treatmentId,
                excludeUid = uid
            )
            Result.success(Unit)
        } catch (e: Exception) {
            saveAuditLog(
                action = "reactivate_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                result = "error: ${e.message}"
            )
            Result.failure(e)
        }
    }

    /** Reapertura excepcional de un tratamiento finalizado (solo propietario). */
    suspend fun reopenTreatment(
        treatmentId: String,
        reopeningDate: String,
        reason: String
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(Exception("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(Exception("Tratamiento no encontrado"))
        return try {
            if (treatment.familyId.isNotBlank()) {
                requireFamilyPermission(treatment.familyId, "reabrir tratamientos") { p -> p.treatFinalize }
            } else if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede reabrir el tratamiento.")
            }
            if (treatment.archived) {
                throw IllegalStateException("Restaura primero el tratamiento archivado.")
            }
            if (treatment.estado != "Finalizado" && treatment.estado != "Completado") {
                throw IllegalStateException("El tratamiento no esta finalizado.")
            }
            if (reason.isBlank()) {
                throw IllegalArgumentException("Indica el motivo de la reapertura.")
            }
            val date = reopeningDate.ifBlank { DateTimeUtils.getTodayString() }
            TreatmentTimeCalculator.parseDate(date)
                ?: throw IllegalArgumentException("Indica una fecha de reapertura valida.")
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "estado" to "Activo",
                    "fechaFin" to "",
                    "finalizedAt" to "",
                    "finalizedBy" to "",
                    "finalizationReason" to "",
                    "completedAt" to 0L,
                    "completedDate" to "",
                    "completedTime" to "",
                    "completedByUid" to "",
                    "completedByName" to "",
                    "completionTotalSessions" to 0,
                    "completionCompletedSessions" to 0,
                    "completionPercentage" to 0,
                    "completionDurationText" to "",
                    "completionRecorded" to false,
                    "reopenedAt" to date,
                    "reopenedBy" to uid
                )
            ).await()
            saveAuditLog(
                action = "reopen_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                beforeState = "estado=Finalizado; fechaFin=${treatment.fechaFin}",
                afterState = "estado=Activo; reopen=$date",
                details = "Reapertura autorizada por el propietario. Registros historicos intactos."
            )
            notifyFamilyMembers(
                familyId = treatment.familyId,
                message = "${treatment.nombre} fue reabierto por correccion autorizada el $date.",
                type = "treatment",
                targetRoute = "treatment_detail/$treatmentId",
                treatmentId = treatmentId,
                excludeUid = uid
            )
            Result.success(Unit)
        } catch (e: Exception) {
            saveAuditLog(
                action = "reopen_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                result = "error: ${e.message}"
            )
            Result.failure(e)
        }
    }

    /** Desvincula un tratamiento de su familia conservando todo el historial. */
    suspend fun unlinkTreatmentFromFamily(
        treatmentId: String,
        reason: String = ""
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(Exception("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(Exception("Tratamiento no encontrado"))
        return try {
            if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede desvincular este tratamiento.")
            }
            if (treatment.familyId.isBlank()) {
                throw IllegalStateException("El tratamiento ya es privado.")
            }
            val detached = TreatmentPolicies.privatize(treatment)
            val oldFamilyId = treatment.familyId
            // 1. Consultar primero todos los medicamentos, horarios, registros y movimientos
            //    con familyId explícito antes de cambiar el tratamiento padre a personal.
            val snapshot = snapshotTreatmentRecordsForDetach(treatmentId, oldFamilyId)
            if (snapshot.queryErrors.isNotEmpty()) {
                throw IllegalStateException(
                    "No se pudieron consultar todos los registros asociados antes de desvincular: ${snapshot.queryErrors.joinToString("; ")}"
                )
            }
            // 2. Actualizar visibilidad del tratamiento padre a personal (habilita treatmentUnlinkCleanup en reglas).
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "familyId" to "",
                    "userId" to detached.userId,
                    "ownerId" to detached.ownerId,
                    "createdBy" to detached.createdBy
                )
            ).await()
            // 3. Devolver a visibilidad personal todos los medicamentos, horarios y registros asociados
            //    sin borrar ninguno ni alterar dosis, inventario o existencias.
            val report = applyDetachSnapshot(snapshot)
            runCatching {
                NoteRepository(this).privatizeNotesForTreatment(treatmentId, previousFamilyId = oldFamilyId)
            }.onFailure { err ->
                Log.w("FirebaseRepo", "No se pudieron privatizar notas al desvincular $treatmentId: ${err.message}")
            }
            saveAuditLog(
                action = "unlink_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = oldFamilyId,
                reason = reason,
                beforeState = "compartido con la familia",
                afterState = "privado de su propietario",
                details = "Tratamiento desvinculado por su propietario; ${report.tmUpdated} medicamento(s), ${report.scheduleUpdated} horario(s), ${report.logUpdated} registro(s) y ${report.movUpdated} movimiento(s) pasados a personal (${report.movKeptInFamily} movimiento(s) de inventario familiar conservados en la familia). Fallos: tm=${report.tmFailed}, sch=${report.scheduleFailed}, log=${report.logFailed}, mov=${report.movFailed}."
            )
            if (report.tmFailed > 0 || report.scheduleFailed > 0 || report.logFailed > 0) {
                throw IllegalStateException(
                    "El tratamiento pasó a personal, pero no todos sus registros pudieron actualizarse " +
                        "(medicamentos fallidos: ${report.tmFailed}, horarios fallidos: ${report.scheduleFailed}, registros fallidos: ${report.logFailed})."
                )
            }
            notifyFamilyMembers(
                familyId = oldFamilyId,
                message = "${treatment.nombre} ahora es un tratamiento privado de su creador.",
                type = "treatment",
                targetRoute = "family",
                treatmentId = treatmentId,
                excludeUid = uid
            )
            Result.success(Unit)
        } catch (e: Exception) {
            saveAuditLog(
                action = "unlink_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = treatment.familyId,
                reason = reason,
                result = "error: ${e.message}"
            )
            Result.failure(e)
        }
    }

    /**
     * Prepara la información necesaria para que el propietario decida cómo gestionar cada
     * medicamento personal/incompatible antes de compartir un tratamiento con una familia.
     * Nunca convierte medicamentos personales ni transfiere existencias.
     */
    suspend fun loadTreatmentSharePrep(
        treatmentId: String,
        targetFamilyId: String
    ): Result<TreatmentSharePrep> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val cleanTarget = targetFamilyId.trim()
        if (cleanTarget.isBlank()) {
            return Result.failure(IllegalArgumentException("Selecciona una familia válida."))
        }
        return try {
            val treatment = getTreatment(treatmentId)
                ?: throw IllegalStateException("Tratamiento no encontrado.")
            if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede compartir este tratamiento.")
            }
            val allTms = getTreatmentMedicationsIncludingArchived(treatmentId, treatment.familyId)
            val activeTms = allTms.filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
            val archivedTms = allTms.filter { !com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
            val invIds = activeTms.mapNotNull { it.inventoryItemId.trim().takeIf { id -> id.isNotEmpty() } }.distinct()
            val sourceInvById = if (invIds.isNotEmpty()) getMedicationsByIds(invIds) else emptyMap()
            val targetFamilyMeds = getMedications("paciente_principal", cleanTarget)
            val permCtx = getEffectiveFamilyPermissions(cleanTarget, uid)
            val canCreateInTarget = com.feliz.medfamilia.util.CentralInventoryPolicy.canCreateMedicationInFamily(permCtx)
            val needing = com.feliz.medfamilia.util.CentralInventoryPolicy.detectPersonalOrIncompatibleTreatmentMeds(
                activeTreatmentMeds = activeTms,
                inventoryById = sourceInvById,
                targetFamilyId = cleanTarget
            )
            val schedIdsByTm = mutableMapOf<String, List<String>>()
            for (tm in allTms) {
                val scheds = getSchedulesIncludingArchived(tm.medicationId, treatment.familyId)
                if (scheds.isNotEmpty()) {
                    schedIdsByTm[tm.medicationId] = scheds.map { it.scheduleId }.filter { it.isNotBlank() }.distinct()
                }
            }
            val today = DateTimeUtils.getTodayString()
            val pendingLogIdsByTm = mutableMapOf<String, MutableList<String>>()
            runCatching {
                var logQuery = db.collection("medication_log")
                    .whereEqualTo("treatmentId", treatmentId)
                    .whereEqualTo("familyId", treatment.familyId)
                    .whereEqualTo("estado", "pendiente")
                if (treatment.familyId.isBlank()) {
                    logQuery = logQuery.whereEqualTo("userId", uid)
                }
                logQuery.get().await().documents.forEach { doc ->
                    val fecha = doc.getString("fecha").orEmpty()
                    val tmId = doc.getString("medicationId").orEmpty()
                    if (fecha >= today && tmId.isNotBlank()) {
                        pendingLogIdsByTm.getOrPut(tmId) { mutableListOf() }.add(doc.id)
                    }
                }
            }
            Result.success(
                TreatmentSharePrep(
                    treatment = treatment,
                    targetFamilyId = cleanTarget,
                    activeTreatmentMeds = activeTms,
                    archivedTreatmentMeds = archivedTms,
                    sourceInventoryById = sourceInvById,
                    targetFamilyMeds = targetFamilyMeds,
                    medsNeedingResolution = needing,
                    scheduleIdsByTmId = schedIdsByTm,
                    pendingLogIdsByTmId = pendingLogIdsByTm.mapValues { it.value.distinct() },
                    canCreateInTargetFamily = canCreateInTarget
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun enrichSharePlanItems(
        prep: TreatmentSharePrep,
        rawPlan: List<MedicationSharePlanItem>
    ): List<MedicationSharePlanItem> {
        val rawByTm = rawPlan.associateBy { it.treatmentMedicationId }
        val needIds = prep.medsNeedingResolution.map { it.medicationId }.toSet()
        return prep.activeTreatmentMeds.mapNotNull { tm ->
            val srcInv = prep.sourceInventoryById[tm.inventoryItemId.trim()]
            val schedIds = prep.scheduleIdsByTmId[tm.medicationId].orEmpty()
            val pendLogs = prep.pendingLogIdsByTmId[tm.medicationId].orEmpty()
            if (tm.medicationId !in needIds) {
                MedicationSharePlanItem(
                    treatmentMedicationId = tm.medicationId,
                    medicationName = srcInv?.nombre?.ifBlank { tm.nombre } ?: tm.nombre,
                    medicationType = srcInv?.tipo?.ifBlank { tm.tipo } ?: tm.tipo,
                    concentracion = srcInv?.concentracion?.ifBlank { tm.concentracion } ?: tm.concentracion,
                    sourceInventoryItemId = tm.inventoryItemId.trim(),
                    sourceFamilyId = srcInv?.familyId ?: tm.familyId,
                    action = MedicationShareAction.KEEP_COMPATIBLE.name,
                    targetInventoryItemId = tm.inventoryItemId.trim(),
                    targetInventoryName = srcInv?.nombre?.ifBlank { tm.nombre } ?: tm.nombre,
                    scheduleIds = schedIds,
                    pendingLogIds = pendLogs
                )
            } else {
                val chosen = rawByTm[tm.medicationId] ?: return@mapNotNull null
                val chosenTarget = if (chosen.action == MedicationShareAction.LINK_EXISTING.name) {
                    prep.targetFamilyMeds.firstOrNull { it.medicationId == chosen.targetInventoryItemId.trim() }
                } else null
                MedicationSharePlanItem(
                    treatmentMedicationId = tm.medicationId,
                    medicationName = (srcInv?.nombre ?: tm.nombre).ifBlank { chosen.medicationName },
                    medicationType = (srcInv?.tipo ?: tm.tipo).ifBlank { "pastilla" },
                    concentracion = (srcInv?.concentracion ?: tm.concentracion),
                    viaAdministracion = srcInv?.viaAdministracion?.ifBlank { tm.viaAdministracion } ?: tm.viaAdministracion,
                    dosisUnidad = srcInv?.dosisUnidad?.ifBlank { tm.dosisUnidad } ?: tm.dosisUnidad,
                    dispenseUnit = tm.dispenseUnit.ifBlank { srcInv?.dispenseUnit.orEmpty() },
                    inventoryUnit = srcInv?.inventoryUnit?.ifBlank { tm.inventoryUnit } ?: tm.inventoryUnit,
                    purchaseUnit = srcInv?.purchaseUnit?.ifBlank { tm.purchaseUnit } ?: tm.purchaseUnit,
                    unitsPerPurchase = srcInv?.unitsPerPurchase?.takeIf { it > 0.0 } ?: tm.unitsPerPurchase,
                    stockMinimo = (srcInv?.stockMinimo ?: tm.stockMinimo).coerceAtLeast(0.0),
                    dosisPorToma = tm.dosis.takeIf { it > 0.0 } ?: (srcInv?.dosisPorToma ?: 0.0),
                    cantidadPorToma = tm.cantidadPorToma.takeIf { it >= 0.0 } ?: (srcInv?.cantidadPorToma ?: 1.0),
                    instruccionesEspeciales = tm.instruccionesEspeciales.ifBlank { srcInv?.instruccionesEspeciales.orEmpty() },
                    sourceInventoryItemId = tm.inventoryItemId.trim(),
                    sourceFamilyId = srcInv?.familyId ?: tm.familyId,
                    action = chosen.action,
                    targetInventoryItemId = if (chosen.action == MedicationShareAction.LINK_EXISTING.name) chosen.targetInventoryItemId.trim() else "",
                    targetInventoryName = chosenTarget?.nombre ?: chosen.targetInventoryName,
                    scheduleIds = schedIds,
                    pendingLogIds = pendLogs
                )
            }
        }
    }

    /**
     * Comparte un tratamiento haciendo que sus medicamentos vinculados (`treatment_medications`),
     * horarios y dosis pendientes hereden automáticamente el `familyId` del tratamiento.
     * Nunca crea copias, nunca reenlaza `inventoryItemId` ni altera fichas o stock en `medications`.
     * Los registros históricos ya cerrados y otros tratamientos conservan su visibilidad original.
     */
    private suspend fun inheritTreatmentVisibilityToFamily(
        treatmentId: String,
        sourceFamilyId: String,
        targetFamilyId: String,
        approvedShareRequestId: String = "",
        knownActiveTmIds: List<String> = emptyList(),
        knownArchivedTmIds: List<String> = emptyList(),
        knownScheduleIds: List<String> = emptyList(),
        knownPendingLogIds: List<String> = emptyList()
    ): Int {
        val cleanTarget = targetFamilyId.trim()
        val treatUpdates = mutableMapOf<String, Any>("familyId" to cleanTarget)
        if (approvedShareRequestId.isNotBlank()) {
            treatUpdates["approvedShareRequestId"] = approvedShareRequestId
        }
        // 1. Actualizar visibilidad del tratamiento padre primero (habilita la herencia en reglas).
        db.collection("treatments").document(treatmentId).update(treatUpdates).await()

        // 2. Descubrir todos los enlaces, horarios y dosis pendientes si no vinieron precargados.
        val allTmIds = (knownActiveTmIds + knownArchivedTmIds).filter { it.isNotBlank() }.distinct().ifEmpty {
            runCatching {
                getTreatmentMedicationsIncludingArchived(treatmentId, sourceFamilyId)
                    .map { it.medicationId }
                    .filter { it.isNotBlank() }
                    .distinct()
            }.getOrDefault(emptyList())
        }
        val tmUpdates = mutableMapOf<String, Any>("familyId" to cleanTarget)
        if (approvedShareRequestId.isNotBlank()) {
            tmUpdates["approvedShareRequestId"] = approvedShareRequestId
        }
        allTmIds.forEach { tmId ->
            db.collection("treatment_medications").document(tmId).update(tmUpdates).await()
        }

        val scheduleIds = knownScheduleIds.filter { it.isNotBlank() }.distinct().ifEmpty {
            allTmIds.flatMap { tmId ->
                runCatching {
                    getSchedulesIncludingArchived(tmId, sourceFamilyId)
                        .map { it.scheduleId }
                        .filter { it.isNotBlank() }
                }.getOrDefault(emptyList())
            }.distinct()
        }
        scheduleIds.forEach { sid ->
            runCatching {
                db.collection("medication_schedule").document(sid).update("familyId", cleanTarget).await()
            }.onFailure { err ->
                Log.w("FirebaseRepo", "No se pudo actualizar horario $sid al heredar visibilidad en $treatmentId: ${err.message}")
            }
        }

        val pendingLogIds = knownPendingLogIds.filter { it.isNotBlank() }.distinct().ifEmpty {
            val today = DateTimeUtils.getTodayString()
            runCatching {
                var logQuery = db.collection("medication_log")
                    .whereEqualTo("treatmentId", treatmentId)
                    .whereEqualTo("familyId", sourceFamilyId)
                    .whereEqualTo("estado", "pendiente")
                if (sourceFamilyId.isBlank()) {
                    val uid = getCurrentUserId().orEmpty()
                    if (uid.isNotBlank()) {
                        logQuery = logQuery.whereEqualTo("userId", uid)
                    }
                }
                logQuery.get().await().documents
                    .filter { it.getString("fecha").orEmpty() >= today }
                    .map { it.id }
            }.getOrDefault(emptyList())
        }
        pendingLogIds.forEach { lid ->
            runCatching {
                db.collection("medication_log").document(lid).update("familyId", cleanTarget).await()
            }.onFailure { err ->
                Log.w("FirebaseRepo", "No se pudo actualizar log pendiente $lid al heredar visibilidad en $treatmentId: ${err.message}")
            }
        }
        return allTmIds.size
    }

    /** Vincula un tratamiento personal existente a una familia autorizada heredando visibilidad. */
    suspend fun linkTreatmentToFamily(
        treatmentId: String,
        targetFamilyId: String,
        @Suppress("UNUSED_PARAMETER") medicationSharePlan: List<MedicationSharePlanItem> = emptyList()
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado"))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(IllegalStateException("Tratamiento no encontrado"))
        return try {
            if (!TreatmentPolicies.canManage(treatment, uid)) {
                throw SecurityException("Solo el propietario original puede vincular este tratamiento.")
            }
            if (targetFamilyId.isBlank()) {
                throw IllegalArgumentException("Selecciona una familia válida.")
            }
            if (treatment.familyId.isNotBlank()) {
                throw IllegalStateException("El tratamiento ya pertenece a una familia.")
            }
            requireFamilyPermission(targetFamilyId, "vincular tratamientos a la familia") { p ->
                p.treatLinkToFamily
            }
            val linkedCount = inheritTreatmentVisibilityToFamily(
                treatmentId = treatmentId,
                sourceFamilyId = treatment.familyId,
                targetFamilyId = targetFamilyId
            )
            saveAuditLog(
                action = "link_treatment",
                entityType = "treatment",
                entityId = treatmentId,
                entityName = treatment.nombre,
                familyId = targetFamilyId,
                beforeState = "privado",
                afterState = "vinculado a familia=$targetFamilyId",
                details = "Tratamiento vinculado a la familia ($linkedCount medicamentos heredaron visibilidad; inventario y stock sin cambios)."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Comparte un tratamiento con una familia autorizada o crea una solicitud de aprobación
     * cuando la política de la familia así lo exige. Los medicamentos vinculados heredan
     * automáticamente la visibilidad del tratamiento sin crear copias ni alterar inventario.
     */
    suspend fun shareOrRequestTreatmentWithFamily(
        treatmentId: String,
        targetFamily: Family,
        note: String = "",
        @Suppress("UNUSED_PARAMETER") medicationSharePlan: List<MedicationSharePlanItem> = emptyList()
    ): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        val treatment = getTreatment(treatmentId)
            ?: return Result.failure(IllegalStateException("Tratamiento no encontrado."))
        return try {
            val permCtx = getEffectiveFamilyPermissions(targetFamily.familyId, uid)
            when (val decision = TreatmentSharePolicy.evaluateShareEligibility(
                treatment = treatment,
                targetFamily = targetFamily,
                permCtx = permCtx,
                uid = uid,
                isNewDraft = false
            )) {
                TreatmentShareDecision.ALREADY_SHARED ->
                    throw IllegalStateException("Este tratamiento ya está compartido con ${targetFamily.name}.")
                TreatmentShareDecision.FORBIDDEN ->
                    throw SecurityException("No tienes autorización para compartir este tratamiento en ${targetFamily.name}.")
                TreatmentShareDecision.AUTO_SHARE -> {
                    val now = System.currentTimeMillis()
                    val linkedCount = inheritTreatmentVisibilityToFamily(
                        treatmentId = treatmentId,
                        sourceFamilyId = treatment.familyId,
                        targetFamilyId = targetFamily.familyId
                    )
                    val actorName = getUserName(uid).ifBlank { "Integrante" }
                    saveAuditLog(
                        action = "incorporate_treatment_auto",
                        entityType = "treatment",
                        entityId = treatmentId,
                        entityName = treatment.nombre,
                        familyId = targetFamily.familyId,
                        beforeState = if (treatment.familyId.isBlank()) "privado" else "familia=${treatment.familyId}",
                        afterState = "incorporado a ${targetFamily.name} (${targetFamily.familyId}) por $actorName",
                        details = "Incorporación automática por $actorName para paciente ${treatment.patientName} conservando historial ($linkedCount medicamentos heredaron visibilidad; inventario y stock sin cambios)."
                    )
                    val admins = getFamilyMembers(targetFamily.familyId).filter { m ->
                        val c = FamilyPermissionsPolicy.resolveEffectivePermissions(targetFamily, m)
                        !c.isSuspended && (c.isPrimaryAdmin || c.effectiveRole == FamilyGovernancePolicy.ROLE_ADMIN)
                    }
                    admins.filter { it.uid != uid }.forEach { admin ->
                        saveNotification(
                            AppNotification(
                                id = UUID.randomUUID().toString(),
                                userId = admin.uid,
                                familyId = targetFamily.familyId,
                                treatmentId = treatmentId,
                                type = "treatment",
                                targetRoute = "treatment_detail/$treatmentId",
                                mensaje = "$actorName incorporó el tratamiento '${treatment.nombre}' (${treatment.patientName}) a ${targetFamily.name}.",
                                fecha = DateTimeUtils.getTodayString(),
                                hora = DateTimeUtils.getCurrentTimeString(),
                                createdAt = now
                            )
                        )
                    }
                    val adminUids = admins.map { it.uid }.toSet()
                    getFamilyMembers(targetFamily.familyId)
                        .filter { m -> m.uid.isNotBlank() && m.uid != uid && m.uid !in adminUids }
                        .forEach { m ->
                            val c = FamilyPermissionsPolicy.resolveEffectivePermissions(targetFamily, m)
                            if (!c.isSuspended && (c.permissions.treatView || c.permissions.medView)) {
                                saveNotification(
                                    AppNotification(
                                        id = UUID.randomUUID().toString(),
                                        userId = m.uid,
                                        familyId = targetFamily.familyId,
                                        treatmentId = treatmentId,
                                        type = "treatment",
                                        targetRoute = "treatment_detail/$treatmentId",
                                        mensaje = "$actorName compartió el tratamiento '${treatment.nombre}' con ${targetFamily.name}.",
                                        fecha = DateTimeUtils.getTodayString(),
                                        hora = DateTimeUtils.getCurrentTimeString(),
                                        createdAt = now
                                    )
                                )
                            }
                        }
                    Result.success("Tratamiento incorporado automáticamente a ${targetFamily.name}.")
                }
                TreatmentShareDecision.REQUIRES_APPROVAL -> {
                    val existingPending = db.collection("treatment_share_requests")
                        .whereEqualTo("treatmentId", treatmentId)
                        .whereEqualTo("targetFamilyId", targetFamily.familyId)
                        .whereEqualTo("status", "PENDING")
                        .get().await()
                    if (!existingPending.isEmpty) {
                        throw IllegalStateException("Ya existe una solicitud pendiente para incorporar este tratamiento a ${targetFamily.name}.")
                    }
                    val allTms = getTreatmentMedicationsIncludingArchived(treatmentId, treatment.familyId)
                    val activeTms = allTms.filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                    val archivedTms = allTms.filter { !com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                    val now = System.currentTimeMillis()
                    val requesterName = getUserName(uid).ifBlank { "Usuario" }
                    val medSummaries = activeTms.take(10).map { m ->
                        "${m.nombre} (${m.tipo}, ${m.cantidadPorToma} ${m.dispenseUnit.ifBlank { "dosis" }})"
                    }
                    val reqRef = db.collection("treatment_share_requests").document()
                    val req = TreatmentShareRequest(
                        requestId = reqRef.id,
                        treatmentId = treatmentId,
                        treatmentName = treatment.nombre,
                        treatmentDescription = treatment.description,
                        treatmentType = treatment.tipoTratamiento,
                        sourceFamilyId = treatment.familyId,
                        targetFamilyId = targetFamily.familyId,
                        targetFamilyName = targetFamily.name,
                        requestedByUid = uid,
                        requestedByName = requesterName,
                        patientId = treatment.patientId,
                        patientName = treatment.patientName,
                        treatmentStartDate = treatment.fechaInicio,
                        treatmentEndDate = treatment.fechaFin,
                        treatmentEstado = treatment.estado,
                        responsibleProfessional = treatment.responsibleProfessional,
                        medicationSummaries = medSummaries,
                        medicationSharePlan = emptyList(),
                        archivedTreatmentMedicationIds = archivedTms.map { it.medicationId },
                        status = "PENDING",
                        incorporationMode = "APPROVAL",
                        note = note.trim(),
                        createdAt = now
                    )
                    reqRef.set(req).await()
                    val admins = getFamilyMembers(targetFamily.familyId).filter { m ->
                        val c = FamilyPermissionsPolicy.resolveEffectivePermissions(targetFamily, m)
                        TreatmentSharePolicy.canApproveShareRequest(c) || TreatmentSharePolicy.canRejectShareRequest(c)
                    }
                    admins.filter { it.uid != uid }.forEach { admin ->
                        saveNotification(
                            AppNotification(
                                id = UUID.randomUUID().toString(),
                                userId = admin.uid,
                                familyId = targetFamily.familyId,
                                treatmentId = treatmentId,
                                type = "family",
                                targetRoute = "treatments",
                                mensaje = "$requesterName solicita incorporar el tratamiento '${treatment.nombre}' (${treatment.patientName}) a ${targetFamily.name}.",
                                fecha = DateTimeUtils.getTodayString(),
                                hora = DateTimeUtils.getCurrentTimeString(),
                                createdAt = now
                            )
                        )
                    }
                    saveAuditLog(
                        action = "request_treatment_share",
                        entityType = "treatment_share_request",
                        entityId = reqRef.id,
                        entityName = treatment.nombre,
                        familyId = targetFamily.familyId,
                        beforeState = "privado",
                        afterState = "PENDIENTE de aprobación en ${targetFamily.name}",
                        details = "Solicitud de incorporación enviada por $requesterName para paciente ${treatment.patientName}."
                    )
                    Result.success("Solicitud enviada a los administradores de ${targetFamily.name}.")
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTreatmentShareRequestsForTreatment(treatmentId: String): List<TreatmentShareRequest> {
        if (treatmentId.isBlank()) return emptyList()
        return try {
            val snap = db.collection("treatment_share_requests")
                .whereEqualTo("treatmentId", treatmentId)
                .get().await()
            snap.documents
                .mapNotNull { it.toObject(TreatmentShareRequest::class.java)?.copy(requestId = it.id) }
                .sortedByDescending { it.createdAt }
        } catch (e: Exception) {
            Log.w("FirebaseRepo", "getTreatmentShareRequestsForTreatment error: ${e.message}")
            emptyList()
        }
    }

    suspend fun getPendingTreatmentShareRequestsForFamilies(familyIds: List<String>): List<TreatmentShareRequest> {
        val result = mutableListOf<TreatmentShareRequest>()
        for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
            runCatching {
                val snap = db.collection("treatment_share_requests")
                    .whereEqualTo("targetFamilyId", fid)
                    .whereEqualTo("status", "PENDING")
                    .get().await()
                result += snap.documents.mapNotNull {
                    it.toObject(TreatmentShareRequest::class.java)?.copy(requestId = it.id)
                }
            }
        }
        return result.distinctBy { it.requestId }.sortedByDescending { it.createdAt }
    }

    suspend fun getTreatmentShareRequestsHistoryForFamilies(
        familyIds: List<String>,
        includeUid: String = ""
    ): List<TreatmentShareRequest> {
        val result = mutableListOf<TreatmentShareRequest>()
        for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
            runCatching {
                val snap = db.collection("treatment_share_requests")
                    .whereEqualTo("targetFamilyId", fid)
                    .get().await()
                result += snap.documents.mapNotNull {
                    it.toObject(TreatmentShareRequest::class.java)?.copy(requestId = it.id)
                }
            }
        }
        if (includeUid.isNotBlank()) {
            runCatching {
                val ownSnap = db.collection("treatment_share_requests")
                    .whereEqualTo("requestedByUid", includeUid)
                    .get().await()
                result += ownSnap.documents.mapNotNull {
                    it.toObject(TreatmentShareRequest::class.java)?.copy(requestId = it.id)
                }
            }
        }
        return result.distinctBy { it.requestId }.sortedByDescending { it.createdAt }
    }

    suspend fun respondToTreatmentShareRequest(
        request: TreatmentShareRequest,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val reviewerName = getUserName(uid).ifBlank { "Administrador" }
            val newStatus = if (approve) "APPROVED" else "REJECTED"
            val cleanReason = rejectionReason.trim().take(250)
            val now = System.currentTimeMillis()

            val famRef = db.collection("families").document(request.targetFamilyId)
            val actorMemRef = famRef.collection("members").document(uid)
            val reqRef = db.collection("treatment_share_requests").document(request.requestId)
            val treatRef = db.collection("treatments").document(request.treatmentId)

            val resolvedFamily = db.runTransaction { tx ->
                val fam = tx.get(famRef).toObject(Family::class.java)
                    ?: throw IllegalStateException("Familia destino no encontrada.")
                val actorMember = tx.get(actorMemRef).toObject(FamilyMember::class.java)
                val cur = tx.get(reqRef).toObject(TreatmentShareRequest::class.java)
                    ?: throw IllegalStateException("Solicitud no encontrada.")
                val actorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, actorMember, now)
                TreatmentSharePolicy.evaluateRequestResponsePermission(fam, cur, actorCtx, uid, approve).getOrThrow()

                if (approve) {
                    val curTreatment = tx.get(treatRef).toObject(Treatment::class.java)
                        ?: throw IllegalStateException("El tratamiento original ya no existe.")
                    if (curTreatment.familyId == request.targetFamilyId) {
                        throw IllegalStateException("Este tratamiento ya fue incorporado previamente a ${request.targetFamilyName}.")
                    }
                    if (curTreatment.familyId.isNotBlank()) {
                        throw IllegalStateException("El tratamiento ya se encuentra vinculado a otro grupo familiar.")
                    }
                }

                tx.update(
                    reqRef,
                    mapOf(
                        "status" to newStatus,
                        "rejectionReason" to if (approve) "" else cleanReason,
                        "reviewedByUid" to uid,
                        "reviewedByName" to reviewerName,
                        "reviewedAt" to now
                    )
                )
                fam
            }.await()

            if (approve) {
                inheritTreatmentVisibilityToFamily(
                    treatmentId = request.treatmentId,
                    sourceFamilyId = request.sourceFamilyId,
                    targetFamilyId = request.targetFamilyId,
                    approvedShareRequestId = request.requestId,
                    knownActiveTmIds = request.medicationSharePlan.map { it.treatmentMedicationId },
                    knownArchivedTmIds = request.archivedTreatmentMedicationIds,
                    knownScheduleIds = request.medicationSharePlan.flatMap { it.scheduleIds },
                    knownPendingLogIds = request.medicationSharePlan.flatMap { it.pendingLogIds }
                )
            }

            if (request.requestedByUid.isNotBlank() && request.requestedByUid != uid) {
                saveNotification(
                    AppNotification(
                        id = UUID.randomUUID().toString(),
                        userId = request.requestedByUid,
                        familyId = request.targetFamilyId,
                        treatmentId = request.treatmentId,
                        type = "treatment",
                        targetRoute = if (approve) "treatment_detail/${request.treatmentId}" else "treatments",
                        mensaje = if (approve) {
                            "$reviewerName aprobó incorporar '${request.treatmentName}' a ${request.targetFamilyName}."
                        } else {
                            val mot = if (cleanReason.isNotBlank()) " Motivo: $cleanReason" else ""
                            "$reviewerName rechazó incorporar '${request.treatmentName}' a ${request.targetFamilyName}.$mot"
                        },
                        fecha = DateTimeUtils.getTodayString(),
                        hora = DateTimeUtils.getCurrentTimeString(),
                        createdAt = now
                    )
                )
            }

            // Notifica a otros administradores para mantener trazabilidad y evitar conflictos
            runCatching { getFamilyMembers(request.targetFamilyId) }.getOrDefault(emptyList())
                .filter { m ->
                    if (m.uid.isBlank() || m.uid == uid || m.uid == request.requestedByUid) false
                    else {
                        val c = FamilyPermissionsPolicy.resolveEffectivePermissions(resolvedFamily, m, now)
                        !c.isSuspended && (c.isPrimaryAdmin || c.permissions.treatApproveRequests || c.permissions.treatRejectRequests)
                    }
                }
                .forEach { otherAdmin ->
                    saveNotification(
                        AppNotification(
                            id = UUID.randomUUID().toString(),
                            userId = otherAdmin.uid,
                            familyId = request.targetFamilyId,
                            treatmentId = request.treatmentId,
                            type = "treatment",
                            targetRoute = if (approve) "treatment_detail/${request.treatmentId}" else "treatments",
                            mensaje = if (approve) {
                                "$reviewerName aprobó la solicitud de '${request.treatmentName}' en ${request.targetFamilyName}."
                            } else {
                                "$reviewerName rechazó la solicitud de '${request.treatmentName}' en ${request.targetFamilyName}."
                            },
                            fecha = DateTimeUtils.getTodayString(),
                            hora = DateTimeUtils.getCurrentTimeString(),
                            createdAt = now
                        )
                    )
                }

            saveAuditLog(
                action = if (approve) "approve_treatment_share" else "reject_treatment_share",
                entityType = "treatment_share_request",
                entityId = request.requestId,
                entityName = request.treatmentName,
                familyId = request.targetFamilyId,
                reason = cleanReason,
                beforeState = "PENDIENTE",
                afterState = "$newStatus por $reviewerName",
                details = "Solicitud de ${request.requestedByName}: $newStatus por $reviewerName"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelTreatmentShareRequest(request: TreatmentShareRequest): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(SecurityException("Usuario no autenticado."))
        return try {
            val actorName = getUserName(uid).ifBlank { "Usuario" }
            val now = System.currentTimeMillis()
            val famRef = db.collection("families").document(request.targetFamilyId)
            val actorMemRef = famRef.collection("members").document(uid)
            val reqRef = db.collection("treatment_share_requests").document(request.requestId)

            db.runTransaction { tx ->
                val fam = tx.get(famRef).toObject(Family::class.java)
                val actorMember = tx.get(actorMemRef).toObject(FamilyMember::class.java)
                val cur = tx.get(reqRef).toObject(TreatmentShareRequest::class.java)
                    ?: throw IllegalStateException("Solicitud no encontrada.")
                val actorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(fam, actorMember, now)
                if (!TreatmentSharePolicy.canCancelShareRequest(cur, actorCtx, uid)) {
                    throw SecurityException("No puedes cancelar esta solicitud.")
                }
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to "CANCELLED",
                        "cancelledByUid" to uid,
                        "cancelledByName" to actorName,
                        "cancelledAt" to now
                    )
                )
            }.await()

            saveAuditLog(
                action = "cancel_treatment_share",
                entityType = "treatment_share_request",
                entityId = request.requestId,
                entityName = request.treatmentName,
                familyId = request.targetFamilyId,
                beforeState = "PENDIENTE",
                afterState = "CANCELADA por $actorName",
                details = "Solicitud cancelada por $actorName."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * ELIMINACION LOGICA de tratamiento.
     * Conserva el tratamiento y todo su historial de administraciones; archiva sus
     * medicamentos y retira sus programaciones para impedir nuevas tomas.
     */
    suspend fun deleteTreatment(treatmentId: String) {
        val uid = getCurrentUserId() ?: ""
        var name = ""
        var familyId = ""
        val existing = runCatching {
            db.collection("treatments").document(treatmentId).get().await()
                .toObject(Treatment::class.java)
        }.getOrNull()
        if (existing != null && TreatmentPolicies.isFinalized(existing)) {
            throw IllegalStateException(
                "Un tratamiento finalizado conserva su estado. Usa la reapertura autorizada."
            )
        }
        if (existing != null && existing.familyId.isNotBlank()) {
            requireFamilyPermission(existing.familyId, "eliminar tratamientos") { p -> p.treatDelete }
        } else if (existing != null &&
            TreatmentPolicies.ownerId(existing).isNotBlank() &&
            !TreatmentPolicies.canManage(existing, uid)
        ) {
            throw SecurityException("Solo el propietario original puede archivar este tratamiento.")
        }
        try {
            name = existing?.nombre ?: ""
            familyId = existing?.familyId ?: ""
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "archived" to true,
                    "archivedFromEstado" to (existing?.estado ?: "Activo"),
                    "estado" to "Archivado",
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            ).await()
            getTreatmentMedicationsIncludingArchived(treatmentId).forEach { med ->
                if (!med.archived) {
                    db.collection("treatment_medications").document(med.medicationId).update(
                        mapOf(
                            "archived" to true,
                            "archivedByTreatment" to true,
                            "deletedAt" to System.currentTimeMillis(),
                            "deletedBy" to uid
                        )
                    ).await()
                }
                getSchedules(med.medicationId, familyId.ifBlank { null }).forEach { s ->
                    deleteSchedule(s.scheduleId, cascade = true)
                }
            }
            saveAuditLog(
                action = "soft_delete", entityType = "treatment", entityId = treatmentId,
                entityName = name, familyId = familyId,
                details = "Tratamiento archivado; administraciones historicas conservadas.",
                beforeState = "archived=false", afterState = "archived=true"
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteTreatment failed", e)
            saveAuditLog(
                action = "soft_delete", entityType = "treatment", entityId = treatmentId,
                entityName = name, familyId = familyId, result = "error: ${e.message}"
            )
        }
    }

    suspend fun restoreTreatment(treatmentId: String): Boolean {
        return try {
            val uid = getCurrentUserId() ?: ""
            val doc = db.collection("treatments").document(treatmentId).get().await()
            val t = doc.toObject(Treatment::class.java) ?: return false
            if (TreatmentPolicies.ownerId(t).isNotBlank() &&
                !TreatmentPolicies.canManage(t, uid)
            ) {
                throw SecurityException("Solo el propietario original puede restaurar este tratamiento.")
            }
            // Se restaura el estado previo real: un finalizado no revive como activo.
            val restoredState = t.archivedFromEstado
                .takeIf { it.isNotBlank() && it != "Archivado" }
                ?: "Activo"
            // Solo un tratamiento que vuelve a Activo recupera su configuracion
            // operativa. Si vuelve suspendido/finalizado, se conserva el contenedor
            // y el historial, pero medicamentos y horarios quedan archivados hasta
            // una reactivacion/reapertura autorizada.
            if (restoredState == "Activo") {
                getTreatmentMedicationsIncludingArchived(treatmentId)
                    .filter { it.archived && it.archivedByTreatment }
                    .forEach { med ->
                        db.collection("treatment_medications").document(med.medicationId).update(
                            mapOf("archived" to false, "archivedByTreatment" to false, "deletedAt" to null, "deletedBy" to "")
                        ).await()
                    }
                getTreatmentMedicationsIncludingArchived(treatmentId).filter { !it.archived }.forEach { med ->
                    getSchedulesIncludingArchived(med.medicationId)
                        .filter { it.archived && it.archivedByMedication }
                        .forEach { s ->
                            db.collection("medication_schedule").document(s.scheduleId).update(
                                mapOf(
                                    "archived" to false,
                                    "archivedByMedication" to false,
                                    "deletedAt" to null,
                                    "deletedBy" to ""
                                )
                            ).await()
                        }
                }
            }
            db.collection("treatments").document(treatmentId).update(
                mapOf(
                    "archived" to false,
                    "archivedFromEstado" to "",
                    "estado" to restoredState,
                    "deletedAt" to null,
                    "deletedBy" to ""
                )
            ).await()
            saveAuditLog(
                action = "restore", entityType = "treatment", entityId = treatmentId,
                entityName = t.nombre, familyId = t.familyId,
                details = "Tratamiento restaurado."
            )
            true
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "restoreTreatment failed", e)
            false
        }
    }

    // â”€â”€â”€ TREATMENT MEDICATIONS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun getTreatmentMedications(treatmentId: String, familyId: String? = null): List<TreatmentMedication> {
        return getTreatmentMedicationsIncludingArchived(treatmentId, familyId)
            .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
    }

    suspend fun getTreatmentMedicationsIncludingArchived(
        treatmentId: String,
        familyId: String? = null
    ): List<TreatmentMedication> {
        return getTreatmentMedicationsIncludingArchivedDetailed(treatmentId, familyId).getOrDefault(emptyList())
    }

    suspend fun getTreatmentMedicationsIncludingArchivedDetailed(
        treatmentId: String,
        familyId: String? = null
    ): Result<List<TreatmentMedication>> {
        if (treatmentId.isBlank()) return Result.success(emptyList())
        return try {
            val resolvedFamilyId = familyId ?: getTreatment(treatmentId)?.familyId
            if (resolvedFamilyId == null) {
                Log.w("FirebaseRepo", "getTreatmentMedicationsIncludingArchived skipped: could not resolve familyId for treatmentId=$treatmentId")
                return Result.failure(IllegalStateException("No se pudo verificar el tratamiento para cargar sus medicamentos."))
            }
            val result = db.collection("treatment_medications")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", resolvedFamilyId)
                .get().await()
            Result.success(result.toObjects(TreatmentMedication::class.java))
        } catch (e: Exception) {
            logFirestoreError("treatment_medications", "getTreatmentMedicationsIncludingArchived", e, "treatmentId=$treatmentId familyId=${familyId ?: "resolved"}")
            Result.failure(IllegalStateException(describeFirestoreError(e, "cargar medicamentos del tratamiento"), e))
        }
    }

    suspend fun getTreatmentMedicationsByIds(medicationIds: List<String>): Map<String, TreatmentMedication> {
        if (medicationIds.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, TreatmentMedication>()
        try {
            medicationIds.distinct().forEach { id ->
                if (id.isBlank()) return@forEach
                val doc = db.collection("treatment_medications").document(id).get().await()
                doc.toObject(TreatmentMedication::class.java)?.let { result[id] = it }
            }
        } catch (e: Exception) {
            logFirestoreError("treatment_medications", "getTreatmentMedicationsByIds", e, "count=${medicationIds.size}")
        }
        return result
    }

    suspend fun getArchivedTreatmentMedications(treatmentId: String, familyId: String? = null): List<TreatmentMedication> {
        return getTreatmentMedicationsIncludingArchived(treatmentId, familyId)
            .filter { !com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
    }

    suspend fun saveTreatmentMedication(medication: TreatmentMedication, isNew: Boolean = false) {
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        val treatment = getTreatment(medication.treatmentId)
            ?: throw Exception("Tratamiento no encontrado")
        val existingMed = if (isNew) {
            null
        } else {
            db.collection("treatment_medications").document(medication.medicationId).get().await()
                .toObject(TreatmentMedication::class.java)
        }
        val famId = treatment.familyId.ifBlank { medication.familyId }
        if (famId.isNotBlank()) {
            requireFamilyPermission(
                famId,
                if (existingMed == null) "asociar medicamentos al tratamiento" else "modificar medicamentos del tratamiento"
            ) { p ->
                if (existingMed == null) p.medCreate || p.treatEdit || p.stockCreateProduct else p.medEdit || p.treatEdit || p.stockEditProduct
            }
        } else if (!TreatmentPolicies.canManage(treatment, uid)) {
            throw SecurityException("Solo el propietario original puede modificar los medicamentos del tratamiento.")
        }
        if (!TreatmentPolicies.canEdit(treatment)) {
            throw IllegalStateException("El tratamiento esta ${treatment.estado.lowercase()}. No se pueden modificar sus medicamentos.")
        }
        val resolvedUserId = existingMed?.userId?.ifBlank { medication.userId }?.ifBlank {
            treatment.ownerId.ifBlank { treatment.userId }.ifBlank { uid }
        } ?: medication.userId.ifBlank {
            treatment.ownerId.ifBlank { treatment.userId }.ifBlank { uid }
        }

        // Flujo centralizado: el medicamento vive en `medications/{inventoryItemId}` y el tratamiento solo lo referencia.
        val linkedInventoryId = existingMed?.inventoryItemId?.ifBlank { medication.inventoryItemId }
            ?: medication.inventoryItemId.trim()
        if (linkedInventoryId.isNotBlank()) {
            val isSameExistingLink = existingMed != null && existingMed.inventoryItemId.trim() == linkedInventoryId
            val inv = try {
                db.collection("medications").document(linkedInventoryId).get().await()
                    .toObject(Medication::class.java)
            } catch (e: FirebaseFirestoreException) {
                if (isSameExistingLink && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    null
                } else {
                    throw e
                }
            }
            if (!isSameExistingLink) {
                if (inv == null) {
                    throw IllegalStateException("El medicamento seleccionado no existe en el inventario centralizado.")
                }
                if (!com.feliz.medfamilia.util.RecordVisibility.isActive(inv)) {
                    throw IllegalStateException("El medicamento seleccionado está archivado en el inventario.")
                }
                if (inv.familyId.trim() != famId.trim()) {
                    throw SecurityException("El medicamento no pertenece al mismo ámbito (personal/familiar) que este tratamiento.")
                }
            }
            if (existingMed == null && inv != null) {
                // No tragar errores de lectura: si falla la consulta no debe omitirse la protección anti-duplicados.
                val currentLinks = getTreatmentMedicationsIncludingArchivedDetailed(medication.treatmentId, famId)
                    .getOrThrow()
                    .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) && it.medicationId != medication.medicationId }
                val eligibility = com.feliz.medfamilia.util.CentralInventoryPolicy.evaluateLinkEligibility(
                    inventoryMed = inv,
                    treatmentFamilyId = famId,
                    existingLinksInTreatment = currentLinks
                )
                if (!eligibility.allowed && eligibility.reason == com.feliz.medfamilia.util.CentralInventoryPolicy.LinkBlockReason.ALREADY_LINKED) {
                    throw IllegalStateException("${inv.nombre} ya está asociado a este tratamiento.")
                }
            }
            val linkedToSave = medication.copy(
                inventoryItemId = linkedInventoryId,
                familyId = famId,
                userId = resolvedUserId,
                nombre = inv?.nombre ?: existingMed?.nombre ?: medication.nombre,
                tipo = inv?.tipo ?: existingMed?.tipo ?: medication.tipo,
                concentracion = inv?.concentracion ?: existingMed?.concentracion ?: medication.concentracion,
                inventoryUnit = inv?.inventoryUnit?.ifBlank { medication.inventoryUnit }
                    ?: existingMed?.inventoryUnit?.ifBlank { medication.inventoryUnit }
                    ?: medication.inventoryUnit,
                dispenseUnit = medication.dispenseUnit.ifBlank { inv?.dispenseUnit ?: existingMed?.dispenseUnit.orEmpty() },
                purchaseUnit = inv?.purchaseUnit?.ifBlank { medication.purchaseUnit }
                    ?: existingMed?.purchaseUnit?.ifBlank { medication.purchaseUnit }
                    ?: medication.purchaseUnit,
                unitsPerPurchase = inv?.unitsPerPurchase?.takeIf { it > 0.0 }
                    ?: existingMed?.unitsPerPurchase?.takeIf { it > 0.0 }
                    ?: medication.unitsPerPurchase,
                stockInicial = existingMed?.stockInicial ?: inv?.stockCantidad ?: medication.stockInicial,
                stockActual = existingMed?.stockActual ?: inv?.stockCantidad ?: medication.stockActual,
                stockMinimo = existingMed?.stockMinimo ?: inv?.stockMinimo ?: medication.stockMinimo,
                createdAt = if (medication.createdAt <= 0L) System.currentTimeMillis() else medication.createdAt
            )
            val tmRef = db.collection("treatment_medications").document(linkedToSave.medicationId)
            val lockRef = db.collection("medication_scope_locks").document(linkedInventoryId)
            val lockNow = System.currentTimeMillis()
            if (inv != null &&
                inv.familyId.trim() == famId.trim() &&
                inv.scopePolicyVersion == com.feliz.medfamilia.util.CentralInventoryPolicy.MUTABLE_SCOPE_POLICY_VERSION
            ) {
                // Operación atómica: impide enlazar un medicamento v2 sin crear su candado permanente de servidor.
                db.runTransaction { tx ->
                    val lockSnap = tx.get(lockRef)
                    if (!lockSnap.exists()) {
                        tx.set(
                            lockRef,
                            mapOf(
                                "medicationId" to linkedInventoryId,
                                "familyId" to famId,
                                "createdBy" to uid,
                                "createdAt" to lockNow
                            )
                        )
                    }
                    tx.set(tmRef, linkedToSave, SetOptions.merge())
                    null
                }.await()
            } else {
                tmRef.set(linkedToSave, SetOptions.merge()).await()
            }
            // Confirmar directamente en el servidor que la asociación realmente quedó persistida.
            val verifiedSnap = tmRef.get(com.google.firebase.firestore.Source.SERVER).await()
            if (!verifiedSnap.exists() ||
                verifiedSnap.getString("treatmentId").orEmpty() != linkedToSave.treatmentId ||
                verifiedSnap.getString("inventoryItemId").orEmpty() != linkedInventoryId
            ) {
                throw IllegalStateException("No se pudo confirmar en el servidor que el medicamento quedó asociado al tratamiento.")
            }
            val displayMedName = linkedToSave.nombre
            saveAuditLog(
                action = if (existingMed == null) "link_medication_to_treatment" else "update_treatment_medication_link",
                entityType = "treatment_medication",
                entityId = linkedToSave.medicationId,
                entityName = displayMedName,
                familyId = famId,
                beforeState = existingMed?.let { "dosis=${it.dosis}; freq=${it.frecuencia}" } ?: "",
                afterState = "inventoryItemId=$linkedInventoryId; dosis=${linkedToSave.dosis}; freq=${linkedToSave.frecuencia}",
                details = if (existingMed == null) {
                    "Medicamento $displayMedName vinculado al tratamiento ${treatment.nombre} desde el inventario centralizado."
                } else {
                    "Parámetros de tratamiento actualizados para $displayMedName."
                }
            )
            return
        }

        // Ruta legada únicamente para editar documentos antiguos aún sin `inventoryItemId`.
        val toSave = medication.copy(
            familyId = famId,
            userId = resolvedUserId,
            createdAt = if (medication.createdAt <= 0L) System.currentTimeMillis() else medication.createdAt
        )
        val legacyRef = db.collection("treatment_medications").document(medication.medicationId)
        legacyRef.set(toSave, SetOptions.merge()).await()
        val verifiedLegacySnap = legacyRef.get(com.google.firebase.firestore.Source.SERVER).await()
        if (!verifiedLegacySnap.exists() ||
            verifiedLegacySnap.getString("treatmentId").orEmpty() != toSave.treatmentId
        ) {
            throw IllegalStateException("No se pudo confirmar en el servidor que el medicamento quedó asociado al tratamiento.")
        }
        if (existingMed == null) {
            val qtyStr = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(toSave.stockActual)
            val unitSuffix = toSave.inventoryUnit.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = toSave.treatmentId,
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = "ENTRADA",
                accion = "alta",
                cantidadModificada = toSave.stockActual,
                stockAnterior = 0.0,
                stockNuevo = toSave.stockActual,
                observaciones = "Medicamento agregado al tratamiento ${treatment.nombre} ($qtyStr$unitSuffix)."
            )
        } else if (kotlin.math.abs(toSave.stockActual - existingMed.stockActual) > 1e-6) {
            val delta = toSave.stockActual - existingMed.stockActual
            val isIncrease = delta >= 0.0
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = toSave.treatmentId,
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = existingMed.stockActual,
                stockNuevo = toSave.stockActual,
                observaciones = "Existencias ajustadas en ${treatment.nombre}."
            )
        }
        saveAuditLog(
            action = if (existingMed == null) "create_medication" else "update_medication",
            entityType = "treatment_medication",
            entityId = toSave.medicationId,
            entityName = toSave.nombre,
            familyId = famId,
            beforeState = existingMed?.let { "nombre=${it.nombre}; stock=${it.stockActual}" } ?: "",
            afterState = "nombre=${toSave.nombre}; stock=${toSave.stockActual}",
            details = if (existingMed == null) "Medicamento agregado al tratamiento." else "Medicamento de tratamiento actualizado."
        )
    }

    /**
     * Verifica la autoridad del propietario antes de modificar la configuracion
     * de un medicamento de tratamiento. Los horarios de medicamentos sueltos no
     * tienen tratamiento asociado y conservan su flujo historico.
     */
    private suspend fun requireTreatmentConfigPermission(
        medicationId: String,
        allowMedCreate: Boolean = false
    ) {
        if (medicationId.isBlank()) return
        val treatmentId = runCatching {
            db.collection("treatment_medications").document(medicationId)
                .get().await().getString("treatmentId") ?: ""
        }.getOrDefault("")
        if (treatmentId.isBlank()) return
        val treatment = getTreatment(treatmentId) ?: return
        val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
        if (treatment.familyId.isNotBlank()) {
            requireFamilyPermission(treatment.familyId, "modificar horarios y dosis del tratamiento") { p ->
                p.medEditSchedulesAndDoses || p.medScheduleReminders || (allowMedCreate && p.medCreate)
            }
        } else if (!TreatmentPolicies.canManage(treatment, uid)) {
            throw SecurityException("Solo el propietario original puede modificar la configuracion del tratamiento.")
        }
        if (!TreatmentPolicies.canEdit(treatment)) {
            throw IllegalStateException("El tratamiento esta ${treatment.estado.lowercase()}. No se pueden modificar horarios ni dosis.")
        }
    }

    /**
     * ELIMINACION LOGICA / DESVINCULACION de medicamento de un tratamiento.
     * Desvincula el medicamento del tratamiento y retira sus horarios de ese tratamiento,
     * conservando intactos el historial y sus existencias en el inventario (coleccion medications).
     */
    suspend fun deleteTreatmentMedication(
        medicationId: String,
        familyId: String? = null,
        preserveInInventory: Boolean = true
    ) {
        val uid = getCurrentUserId() ?: ""
        val doc = runCatching { db.collection("treatment_medications").document(medicationId).get().await() }.getOrNull()
        val med = doc?.toObject(TreatmentMedication::class.java)
        val name = med?.nombre ?: ""
        val treatmentId = med?.treatmentId ?: ""
        var fid = familyId ?: ""
        if (fid.isBlank()) fid = med?.familyId ?: ""
        if (fid.isNotBlank()) {
            requireFamilyPermission(fid, "eliminar medicamentos de tratamientos") { p ->
                p.medDelete || p.treatEdit || p.stockDeleteProduct
            }
        }
        val treatment = if (treatmentId.isNotBlank()) getTreatment(treatmentId) else null
        try {
            if (treatment != null) {
                val uidActor = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
                if (fid.isBlank() && !TreatmentPolicies.canManage(treatment, uidActor)) {
                    throw SecurityException("Solo el propietario original puede modificar los medicamentos del tratamiento.")
                }
                if (!TreatmentPolicies.canEdit(treatment)) {
                    throw IllegalStateException("El tratamiento esta ${treatment.estado.lowercase()}. No se pueden modificar sus medicamentos.")
                }
            }

            // Si ya apunta al inventario centralizado, solo se desvincula el enlace sin clonar ni tocar existencias.
            if (med != null && med.inventoryItemId.isNotBlank()) {
                db.collection("treatment_medications").document(medicationId).update(
                    mapOf(
                        "archived" to true,
                        "deletedAt" to System.currentTimeMillis(),
                        "deletedBy" to uid
                    )
                ).await()
                getSchedules(medicationId, familyId).forEach { s -> deleteSchedule(s.scheduleId, cascade = true) }
                saveAuditLog(
                    action = "unlink_treatment_medication",
                    entityType = "treatment_medication",
                    entityId = medicationId,
                    entityName = name,
                    familyId = fid,
                    details = "Medicamento desvinculado del tratamiento; el registro centralizado (${med.inventoryItemId}) y su inventario permanecen intactos.",
                    beforeState = "treatmentId=$treatmentId; archived=false; inventoryItemId=${med.inventoryItemId}",
                    afterState = "archived=true; inventoryItemId=${med.inventoryItemId}"
                )
                return
            }

            if (preserveInInventory && med != null) {
                val existingStandalone = runCatching {
                    db.collection("medications").document(med.medicationId).get().await()
                        .toObject(Medication::class.java)
                }.getOrNull()
                if (existingStandalone == null) {
                    val ownerUid = treatment?.let { TreatmentPolicies.ownerId(it) }.orEmpty()
                        .ifBlank { uid }
                    val preservedInventory = Medication(
                        medicationId = med.medicationId,
                        patientId = treatment?.patientId?.ifBlank { "paciente_principal" } ?: "paciente_principal",
                        familyId = fid,
                        userId = ownerUid,
                        nombre = med.nombre,
                        activo = true,
                        stockDisponible = med.stockActual > 0.0,
                        tipo = med.tipo,
                        stockCantidad = med.stockActual,
                        stockMinimo = med.stockMinimo,
                        purchaseUnit = med.purchaseUnit,
                        inventoryUnit = med.inventoryUnit,
                        dispenseUnit = med.dispenseUnit,
                        unitsPerPurchase = med.unitsPerPurchase,
                        createdAt = med.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                    )
                    db.collection("medications").document(med.medicationId)
                        .set(preservedInventory, SetOptions.merge()).await()
                } else {
                    val keptStock = if (existingStandalone.stockCantidad <= 0.0 && med.stockActual > 0.0) {
                        med.stockActual
                    } else {
                        existingStandalone.stockCantidad
                    }
                    db.collection("medications").document(med.medicationId).update(
                        mapOf(
                            "activo" to true,
                            "deletedAt" to null,
                            "deletedBy" to "",
                            "stockCantidad" to keptStock,
                            "stockDisponible" to (keptStock > 0.0)
                        )
                    ).await()
                }
            }

            db.collection("treatment_medications").document(medicationId).update(
                mapOf(
                    "archived" to true,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            ).await()
            getSchedules(medicationId, familyId).forEach { s -> deleteSchedule(s.scheduleId, cascade = true) }
            val archivedStock = med?.stockActual ?: 0.0
            recordAutoStockMovement(
                familyId = fid,
                treatmentId = treatmentId,
                medicationId = medicationId,
                medicationName = name,
                tipoMovimiento = "ELIMINACION",
                accion = if (preserveInInventory) "desvinculacion_tratamiento" else "eliminacion",
                cantidadModificada = archivedStock,
                stockAnterior = archivedStock,
                stockNuevo = if (preserveInInventory) archivedStock else 0.0,
                observaciones = if (preserveInInventory) {
                    "Retirado del tratamiento manteniendo ${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(archivedStock)} en inventario general."
                } else {
                    "Medicamento de tratamiento eliminado/archivado del inventario."
                }
            )
            saveAuditLog(
                action = "unlink_treatment_medication",
                entityType = "treatment_medication",
                entityId = medicationId,
                entityName = name,
                familyId = fid,
                details = if (preserveInInventory) {
                    "Medicamento desvinculado del tratamiento conservando inventario e historial intactos (stock=${med?.stockActual ?: 0.0})."
                } else {
                    "Medicamento de tratamiento archivado; historial conservado."
                },
                beforeState = "treatmentId=$treatmentId; archived=false; stock=${med?.stockActual ?: 0.0}",
                afterState = "archived=true; preservedInInventory=$preserveInInventory; stock=${med?.stockActual ?: 0.0}"
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteTreatmentMedication failed", e)
            saveAuditLog(
                action = "unlink_treatment_medication",
                entityType = "treatment_medication",
                entityId = medicationId,
                entityName = name,
                familyId = fid,
                result = "error: ${e.message}"
            )
        }
    }

    suspend fun restoreTreatmentMedication(medicationId: String): Boolean {
        return try {
            val uid = getCurrentUserId() ?: throw Exception("Usuario no autenticado")
            val doc = db.collection("treatment_medications").document(medicationId).get().await()
            val med = doc.toObject(TreatmentMedication::class.java) ?: return false
            if (med.familyId.isNotBlank()) {
                requireFamilyPermission(med.familyId, "restaurar medicamentos") { p ->
                    p.medDelete || p.medEdit || p.stockDeleteProduct || p.stockCreateProduct || p.treatEdit
                }
            } else if (med.treatmentId.isNotBlank()) {
                val treatment = getTreatment(med.treatmentId)
                if (treatment != null && !TreatmentPolicies.canManage(treatment, uid)) {
                    throw SecurityException("Solo el propietario original puede restaurar medicamentos del tratamiento.")
                }
            }
            if (med.treatmentId.isNotBlank()) {
                val treatment = getTreatment(med.treatmentId)
                if (treatment != null && !TreatmentPolicies.canEdit(treatment)) {
                    throw IllegalStateException("El tratamiento esta ${treatment.estado.lowercase()}. No se pueden restaurar medicamentos en este estado.")
                }
            }
            db.collection("treatment_medications").document(medicationId).update(
                mapOf(
                    "archived" to false,
                    "archivedByTreatment" to false,
                    "deletedAt" to null,
                    "deletedBy" to ""
                )
            ).await()
            // Recupera los horarios archivados junto con el medicamento.
            getSchedulesIncludingArchived(medicationId, med.familyId)
                .filter { it.archived && it.archivedByMedication }
                .forEach { s ->
                    db.collection("medication_schedule").document(s.scheduleId).update(
                        mapOf(
                            "archived" to false,
                            "archivedByMedication" to false,
                            "deletedAt" to null,
                            "deletedBy" to ""
                        )
                    ).await()
                }
            if (med.inventoryItemId.isNotBlank()) {
                saveAuditLog(
                    action = "restore", entityType = "treatment_medication", entityId = medicationId,
                    entityName = med.nombre, familyId = med.familyId,
                    details = "Enlace de medicamento de tratamiento restaurado; el inventario centralizado (${med.inventoryItemId}) permanece intacto."
                )
                return true
            }
            recordAutoStockMovement(
                familyId = med.familyId,
                treatmentId = med.treatmentId,
                medicationId = medicationId,
                medicationName = med.nombre,
                tipoMovimiento = "ENTRADA",
                accion = "restauracion",
                cantidadModificada = med.stockActual,
                stockAnterior = 0.0,
                stockNuevo = med.stockActual,
                observaciones = "Medicamento de tratamiento restaurado al inventario activo."
            )
            saveAuditLog(
                action = "restore", entityType = "treatment_medication", entityId = medicationId,
                entityName = med.nombre, familyId = med.familyId,
                details = "Medicamento de tratamiento restaurado."
            )
            true
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "restoreTreatmentMedication failed", e)
            false
        }
    }

    suspend fun updateTreatmentMedication(
        medicationId: String,
        nombre: String,
        tipo: String,
        stockActual: Double,
        stockMinimo: Double
    ) {
        val existing = runCatching {
            db.collection("treatment_medications").document(medicationId).get().await()
                .toObject(TreatmentMedication::class.java)
        }.getOrNull()
        if (existing?.inventoryItemId?.isNotBlank() == true) {
            throw IllegalStateException("Este medicamento está vinculado al inventario centralizado. Edita el producto y sus existencias desde Stock.")
        }
        val famId = existing?.familyId.orEmpty()
        requireFamilyPermission(famId, "modificar productos/medicamentos") { p ->
            p.medEdit || p.stockEditProduct
        }
        db.collection("treatment_medications").document(medicationId).update(
            mapOf(
                "nombre" to nombre.trim(),
                "tipo" to tipo,
                "stockActual" to stockActual,
                "stockMinimo" to stockMinimo
            )
        ).await()
        val prevStock = existing?.stockActual ?: 0.0
        val delta = stockActual - prevStock
        if (existing == null || kotlin.math.abs(delta) > 1e-6) {
            val isIncrease = delta >= 0.0
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = existing?.treatmentId.orEmpty(),
                medicationId = medicationId,
                medicationName = nombre.trim(),
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = stockActual,
                observaciones = if (isIncrease) {
                    "Entrada de stock al editar producto/medicamento."
                } else {
                    "Salida de stock al editar producto/medicamento."
                }
            )
        }
        saveAuditLog(
            action = "update_medication",
            entityType = "treatment_medication",
            entityId = medicationId,
            entityName = nombre.trim(),
            familyId = famId,
            beforeState = existing?.let { "nombre=${it.nombre}; stock=${it.stockActual}" } ?: "",
            afterState = "nombre=${nombre.trim()}; stock=$stockActual",
            details = "Producto/medicamento actualizado."
        )
    }

    /**
     * Actualiza un medicamento de tratamiento conservando todos sus campos
     * estructurados (concentración, dosis/unidad, consumo por toma, frecuencia,
     * vía, instrucciones y stock decimal) sin perder historial.
     */
    suspend fun updateTreatmentMedicationDetails(medication: TreatmentMedication) {
        val existing = runCatching {
            db.collection("treatment_medications").document(medication.medicationId).get().await()
                .toObject(TreatmentMedication::class.java)
        }.getOrNull()
        if (existing?.inventoryItemId?.isNotBlank() == true) {
            throw IllegalStateException("Este medicamento está vinculado al inventario centralizado. Edita el producto y sus existencias desde Stock.")
        }
        val famId = existing?.familyId ?: medication.familyId
        requireFamilyPermission(famId, "modificar productos/medicamentos") { p ->
            p.medEdit || p.stockEditProduct
        }
        val toSave = medication.copy(
            familyId = famId,
            treatmentId = existing?.treatmentId?.ifBlank { medication.treatmentId } ?: medication.treatmentId,
            userId = existing?.userId?.ifBlank { getCurrentUserId().orEmpty() } ?: medication.userId.ifBlank { getCurrentUserId().orEmpty() },
            archived = existing?.archived ?: medication.archived,
            archivedByTreatment = existing?.archivedByTreatment ?: medication.archivedByTreatment,
            createdAt = existing?.createdAt?.takeIf { it > 0L } ?: medication.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            deletedAt = existing?.deletedAt,
            deletedBy = existing?.deletedBy.orEmpty(),
            approvedShareRequestId = existing?.approvedShareRequestId.orEmpty()
        )
        db.collection("treatment_medications").document(medication.medicationId).set(toSave).await()
        val prevStock = existing?.stockActual ?: 0.0
        val delta = toSave.stockActual - prevStock
        if (existing == null || kotlin.math.abs(delta) > 1e-6) {
            val isIncrease = delta >= 0.0
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = toSave.treatmentId,
                medicationId = toSave.medicationId,
                medicationName = toSave.nombre,
                tipoMovimiento = if (isIncrease) "ENTRADA" else "SALIDA",
                accion = "ajuste_manual",
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = toSave.stockActual,
                observaciones = if (isIncrease) {
                    "Entrada de stock al editar medicamento."
                } else {
                    "Salida de stock al editar medicamento."
                }
            )
        }
        saveAuditLog(
            action = "update_medication",
            entityType = "treatment_medication",
            entityId = toSave.medicationId,
            entityName = toSave.nombre,
            familyId = famId,
            beforeState = existing?.let { "nombre=${it.nombre}; dosis=${it.dosis}; freq=${it.frecuencia}; stock=${it.stockActual}" } ?: "",
            afterState = "nombre=${toSave.nombre}; dosis=${toSave.dosis}; freq=${toSave.frecuencia}; stock=${toSave.stockActual}",
            details = "Medicamento de tratamiento actualizado con campos estructurados."
        )
    }

    suspend fun updateTreatmentMedicationStock(
        medicationId: String,
        stockActual: Double,
        sourceAction: String = "manual",
        logId: String = "",
        reason: String = ""
    ) {
        if (stockActual < 0.0) {
            throw IllegalArgumentException("Las existencias no pueden ser negativas.")
        }
        val existing = db.collection("treatment_medications").document(medicationId).get().await()
            .toObject(TreatmentMedication::class.java)
        val linkedInventoryId = existing?.inventoryItemId.orEmpty().trim()
        if (linkedInventoryId.isNotBlank()) {
            updateStockCantidad(
                medicationId = linkedInventoryId,
                cantidad = stockActual,
                sourceAction = sourceAction,
                logId = logId,
                reason = reason
            )
            return
        }
        val famId = existing?.familyId.orEmpty()
        val prevStock = existing?.stockActual ?: 0.0
        if (famId.isNotBlank()) {
            requireFamilyPermission(famId, "modificar existencias de inventario") { p ->
                when (sourceAction) {
                    "mark_taken" -> p.medMarkTaken
                    "revert" -> p.medRevertAdministration
                    "shopping" -> p.shopMarkPurchased || p.stockIncrease
                    "out_of_stock" -> p.stockDecrease || p.stockRegisterOut || p.stockAdjustQuantities
                    else -> p.stockAdjustQuantities ||
                        (stockActual > prevStock && (p.stockIncrease || p.stockRegisterIn)) ||
                        (stockActual < prevStock && (p.stockDecrease || p.stockRegisterOut))
                }
            }
        }
        db.collection("treatment_medications").document(medicationId).update(
            mapOf("stockActual" to stockActual)
        ).await()
        val delta = stockActual - prevStock
        if (kotlin.math.abs(delta) > 1e-6 || sourceAction == "mark_taken" || sourceAction == "revert" || sourceAction == "out_of_stock") {
            val tipoMovimiento = when (sourceAction) {
                "mark_taken", "out_of_stock" -> "SALIDA"
                else -> if (delta >= 0.0) "ENTRADA" else "SALIDA"
            }
            val accion = when (sourceAction) {
                "mark_taken" -> "consumo"
                "revert" -> "reversion"
                "shopping" -> "reposicion"
                "out_of_stock" -> "agotado_manual"
                else -> if (delta >= 0.0) "entrada" else "salida"
            }
            val obs = when (sourceAction) {
                "mark_taken" -> "Salida automática por dosis administrada en tratamiento."
                "revert" -> if (reason.isNotBlank()) "Reversión de administración ($reason)." else "Reversión de administración en tratamiento."
                "shopping" -> "Entrada por reposición desde lista de compras."
                "out_of_stock" -> "Marcado como agotado tras confirmación manual. Registro e historial conservados."
                else -> if (delta >= 0.0) {
                    "Entrada manual en inventario de tratamiento (+${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(delta)})."
                } else {
                    "Salida manual en inventario de tratamiento (-${com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(kotlin.math.abs(delta))})."
                }
            }
            recordAutoStockMovement(
                familyId = famId,
                treatmentId = existing?.treatmentId.orEmpty(),
                medicationId = medicationId,
                medicationName = existing?.nombre.orEmpty(),
                tipoMovimiento = tipoMovimiento,
                accion = accion,
                cantidadModificada = kotlin.math.abs(delta),
                stockAnterior = prevStock,
                stockNuevo = stockActual,
                observaciones = obs,
                logId = logId
            )
        }
        if (sourceAction == "manual" || sourceAction == "out_of_stock") {
            saveAuditLog(
                action = if (sourceAction == "out_of_stock") "mark_out_of_stock" else "update_stock",
                entityType = "stock",
                entityId = medicationId,
                entityName = existing?.nombre.orEmpty(),
                familyId = famId,
                beforeState = "stock=$prevStock",
                afterState = "stock=$stockActual",
                details = if (sourceAction == "out_of_stock") {
                    "Medicamento de tratamiento marcado como agotado tras confirmación."
                } else {
                    "Modificó el stock de ${existing?.nombre.orEmpty()} de $prevStock a $stockActual."
                }
            )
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

    // â”€â”€â”€ TREATMENT LOGS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    suspend fun getOrCreateDailyTreatmentLogs(treatmentId: String, familyId: String = ""): List<MedicationLog> {
        // Un tratamiento suspendido o finalizado no genera nuevas tomas ni
        // omisiones falsas; su historial se consulta por fecha.
        val treatment = getTreatment(treatmentId)
        if (treatment != null && !TreatmentPolicies.canRegisterAdministrations(treatment)) {
            return emptyList()
        }
        val resolvedFamilyId = familyId.ifBlank { treatment?.familyId.orEmpty() }
        val todayLocal = java.time.LocalDate.now()
        val today = todayLocal.toString()
        val medications = getTreatmentMedications(treatmentId, resolvedFamilyId)
        if (medications.isEmpty()) return emptyList()

        val medicationIds = medications.map { it.medicationId }
        val uid = getCurrentUserId() ?: throw Exception("No autenticado")

        val existingLogs = try {
            var query = db.collection("medication_log")
                .whereEqualTo("fecha", today)
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", resolvedFamilyId)
            if (resolvedFamilyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)
            }
            val loaded = query.get().await().toObjects(MedicationLog::class.java)
            backfillLogSnapshots(loaded)
            loaded
        } catch (e: Exception) {
            logFirestoreError(
                "medication_log",
                "getOrCreateDailyTreatmentLogs.query",
                e,
                "treatmentId=$treatmentId familyId=$resolvedFamilyId"
            )
            // Propagar el error evita asumir erróneamente que no existen tomas hoy y sobrescribir registros.
            throw e
        }

        // Unificar planes de dosificación (`AdministrationPlan`) y horarios clásicos (`medication_schedule`)
        // sin duplicar tomas ni alterar historiales existentes.
        val allSchedules = getSchedulesForMedications(medicationIds, familyId = resolvedFamilyId)
        val plansByMed = getAdministrationPlans(
            treatmentId = treatmentId,
            treatmentFamilyId = resolvedFamilyId
        ).groupBy { it.medicationId }

        val newLogs = com.feliz.medfamilia.util.DailyTreatmentDosePlanner.planMissingDailyLogs(
            date = todayLocal,
            treatmentId = treatmentId,
            familyId = resolvedFamilyId,
            uid = uid,
            medications = medications,
            existingLogs = existingLogs,
            schedulesByMed = allSchedules,
            plansByMed = plansByMed
        )

        val merged = saveLogsIfAbsent(
            candidates = newLogs,
            existingLogs = existingLogs,
            fecha = today,
            familyId = resolvedFamilyId,
            treatmentId = treatmentId,
            uid = uid
        )

        // Solo se muestran en la lista operativa los registros de medicamentos activos.
        // Los registros de medicamentos archivados permanecen en la base de datos para el historial.
        return merged
            .filter { it.medicationId in medicationIds }
            .sortedBy { it.horaProgramada }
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
                .also { backfillLogSnapshots(it) }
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
            val logs = query.get().await()
                .toObjects(MedicationLog::class.java)
            backfillLogSnapshots(logs)
            logs.sortedBy { "${it.fecha} ${it.horaProgramada}" }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // â”€â”€â”€ STOCK MOVEMENTS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    private suspend fun recordAutoStockMovement(
        familyId: String,
        treatmentId: String = "",
        medicationId: String,
        medicationName: String,
        tipoMovimiento: String,
        accion: String,
        cantidadModificada: Double,
        stockAnterior: Double,
        stockNuevo: Double,
        observaciones: String = "",
        logId: String = ""
    ) {
        try {
            val uid = getCurrentUserId() ?: return
            val userName = UserDisplayNameResolver.resolveDisplayName(runCatching { getUserName(uid) }.getOrNull(), uid)
            val movement = StockMovement(
                movementId = UUID.randomUUID().toString(),
                familyId = familyId,
                treatmentId = treatmentId,
                medicationId = medicationId,
                medicationName = medicationName.ifBlank { "Medicamento" },
                fecha = com.feliz.medfamilia.util.DateTimeUtils.getTodayString(),
                hora = com.feliz.medfamilia.util.DateTimeUtils.getCurrentTimeString(),
                accion = accion,
                cantidadModificada = kotlin.math.abs(cantidadModificada),
                usuarioResponsable = userName,
                estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(stockAnterior),
                estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(stockNuevo),
                logId = logId,
                userId = uid,
                tipoMovimiento = tipoMovimiento,
                observaciones = observaciones,
                timestampMillis = System.currentTimeMillis()
            )
            addStockMovement(movement)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "recordAutoStockMovement failed for $medicationId ($accion)", e)
        }
    }

    suspend fun addStockMovement(movement: StockMovement) {
        val uid = getCurrentUserId() ?: throw IllegalStateException("Usuario no autenticado")
        val resolvedFamilyId = if (movement.familyId.isNotBlank() || movement.treatmentId.isBlank()) {
            movement.familyId
        } else {
            getTreatment(movement.treatmentId)?.familyId.orEmpty()
        }
        val resolvedCategory = com.feliz.medfamilia.util.StockMovementPolicy.resolveCategory(movement)
        val toSave = movement.copy(
            movementId = movement.movementId.ifBlank { UUID.randomUUID().toString() },
            familyId = resolvedFamilyId,
            userId = movement.userId.ifBlank { uid },
            tipoMovimiento = movement.tipoMovimiento.ifBlank { resolvedCategory.key },
            timestampMillis = if (movement.timestampMillis > 0L) movement.timestampMillis else System.currentTimeMillis()
        )
        if (toSave.familyId.isNotBlank()) {
            requireFamilyPermission(toSave.familyId, "registrar movimientos de inventario") { p ->
                when (toSave.accion) {
                    "consumo" -> p.medMarkTaken || p.stockRegisterOut || p.stockDecrease
                    "no_tomado" -> p.medMarkNotTaken
                    "reversion" -> p.medRevertAdministration || p.stockAdjustQuantities
                    "eliminacion", "desvinculacion_tratamiento" -> p.medDelete || p.stockDeleteProduct || p.treatEdit
                    else -> p.stockRegisterIn || p.stockRegisterOut || p.stockIncrease || p.stockDecrease || p.stockAdjustQuantities || p.shopMarkPurchased || p.stockCreateProduct || p.stockEditProduct || p.medCreate || p.medEdit || p.medDelete || p.treatEdit
                }
            }
        }
        db.collection("stock_movements")
            .document(toSave.movementId)
            .set(toSave).await()
        if (toSave.accion !in setOf("consumo", "no_tomado", "reversion")) {
            saveAuditLog(
                action = "update_stock",
                entityType = "stock",
                entityId = toSave.medicationId,
                entityName = toSave.medicationName,
                familyId = toSave.familyId,
                beforeState = toSave.estadoAnterior,
                afterState = toSave.estadoNuevo,
                details = toSave.observaciones.ifBlank { "${toSave.accion} (${toSave.medicationName})" }
            )
        }
    }

    suspend fun getStockMovements(treatmentId: String): List<StockMovement> {
        return try {
            val treatment = getTreatment(treatmentId)
            if (treatment == null) {
                Log.w("FirebaseRepo", "getStockMovements skipped: treatment not accessible or missing treatmentId=$treatmentId")
                return emptyList()
            }
            val resolvedFamilyId = treatment.familyId
            if (resolvedFamilyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(resolvedFamilyId)
                if (!ctx.isPrimaryAdmin && (ctx.isSuspended || (!ctx.permissions.stockViewMovements && !ctx.permissions.treatViewHistory))) {
                    return emptyList()
                }
            }
            val query: Query = db.collection("stock_movements")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", resolvedFamilyId)
            val result = query.get().await()
            val movements = result.toObjects(StockMovement::class.java)
            com.feliz.medfamilia.util.StockMovementPolicy.sortNewestFirst(movements)
        } catch (e: Exception) {
            logFirestoreError("stock_movements", "getStockMovements", e, "treatmentId=$treatmentId")
            emptyList()
        }
    }

    suspend fun getStockMovementsForInventory(
        familyIds: List<String>,
        personalTreatmentIds: List<String>
    ): List<StockMovement> {
        val raw = getStockMovementsForReportPaged(
            familyIds = familyIds,
            personalTreatmentIds = personalTreatmentIds
        )
        return com.feliz.medfamilia.util.StockMovementPolicy.sortNewestFirst(raw)
    }

    // â”€â”€â”€ NOTIFICATIONS â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    /**
     * Notificacion in-app para todos los integrantes de una familia, respetando
     * la autoria del actor y la posibilidad de excluirlo. El destino permite
     * abrir el registro solo si el usuario conserva autorizacion.
     */
    suspend fun notifyFamilyMembers(
        familyId: String,
        message: String,
        type: String,
        targetRoute: String,
        treatmentId: String = "",
        excludeUid: String = "",
        deliverAsPersonal: Boolean = false
    ) {
        if (familyId.isBlank() || message.isBlank()) return
        try {
            val family = getFamily(familyId)
            val treatment = if (treatmentId.isNotBlank()) getTreatment(treatmentId) else null
            val members = getFamilyMembers(familyId)
            val recipients = if (deliverAsPersonal || treatment == null) {
                members.filter { it.uid.isNotBlank() && it.uid != excludeUid }
            } else {
                FamilyPermissionsPolicy.filterAuthorizedNotificationRecipients(
                    family = family,
                    members = members,
                    treatment = treatment,
                    actorUid = excludeUid
                )
            }
            val fecha = DateTimeUtils.getTodayString()
            val hora = DateTimeUtils.getCurrentTimeString()
            recipients.forEach { member ->
                saveNotification(
                    AppNotification(
                        id = UUID.randomUUID().toString(),
                        userId = member.uid,
                        // Al eliminar la familia se entrega como notificacion
                        // personal: el integrante debe poder leerla aunque ya no
                        // conserve la membresia familiar.
                        familyId = if (deliverAsPersonal) "" else familyId,
                        treatmentId = treatmentId,
                        type = type,
                        targetRoute = targetRoute,
                        mensaje = message,
                        fecha = fecha,
                        hora = hora,
                        leido = false,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "notifyFamilyMembers failed for $familyId", e)
        }
    }

    suspend fun getUserNotifications(userId: String, familyId: String = ""): List<AppNotification> {
        val familyIds = if (familyId.isNotBlank()) {
            listOf(familyId)
        } else {
            runCatching { getUserFamilies().map { it.familyId } }.getOrDefault(emptyList())
        }
        return getUserNotificationsForFamilies(userId, familyIds)
    }

    suspend fun getUserNotificationsForFamilies(
        userId: String,
        familyIds: List<String>
    ): List<AppNotification> {
        return try {
            val personal = db.collection("notifications")
                .whereEqualTo("userId", userId)
                .limit(200)
                .get().await()
                .toObjects(AppNotification::class.java)
            val cleanFamilyIds = familyIds.filter { it.isNotBlank() }.distinct()
            if (cleanFamilyIds.isEmpty()) {
                return personal.sortedWith(
                    compareByDescending<AppNotification> { it.createdAt }
                        .thenByDescending { "${it.fecha} ${it.hora}" }
                )
            }
            val famBatches = cleanFamilyIds.flatMap { fid ->
                runCatching {
                    db.collection("notifications")
                        .whereEqualTo("familyId", fid)
                        .limit(120)
                        .get().await()
                        .toObjects(AppNotification::class.java)
                }.getOrDefault(emptyList())
            }
            val permsMap = runCatching { getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
            val seen = HashSet<String>()
            (personal + famBatches)
                .filter { seen.add(it.id) }
                .filter { n ->
                    if (n.familyId.isBlank() || n.userId == userId) {
                        if (n.familyId.isBlank()) true
                        else permsMap[n.familyId]?.let { !it.isSuspended } ?: true
                    } else {
                        val ctx = permsMap[n.familyId] ?: return@filter false
                        !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatView || ctx.permissions.medView)
                    }
                }
                .sortedWith(
                    compareByDescending<AppNotification> { it.createdAt }
                        .thenByDescending { "${it.fecha} ${it.hora}" }
                )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getUserNotificationsForFamilies failed", e)
            emptyList()
        }
    }

    /**
     * Sincroniza alarmas y recordatorios locales tanto para medicamentos/tratamientos
     * privados como compartidos en todas las familias autorizadas del usuario.
     */
    suspend fun syncDeviceReminders(context: Context) {
        try {
            val prefs = com.feliz.medfamilia.util.MedicationNotificationPolicy.currentPreferencesSnapshot()
            val shouldSyncStandalone = com.feliz.medfamilia.util.MedicationNotificationPolicy
                .shouldScheduleMedicationSource(prefs, isTreatment = false)
            val shouldSyncTreatments = com.feliz.medfamilia.util.MedicationNotificationPolicy
                .shouldScheduleMedicationSource(prefs, isTreatment = true)
            if (!shouldSyncStandalone && !shouldSyncTreatments) {
                NotificationHelper.cancelAllRegisteredMedicationAlarms(context)
                return
            }

            val uid = getCurrentUserId() ?: run {
                NotificationHelper.cancelAllRegisteredMedicationAlarms(context)
                return
            }
            val today = java.time.LocalDate.now()
            val tomorrow = today.plusDays(1)
            val targetDates = listOf(today, tomorrow)
            val todayStr = today.toString()

            val families = runCatching { getUserFamilies() }.getOrDefault(emptyList())
            val familiesById = families.associateBy { it.familyId }
            val permsMap = runCatching { getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
            val membersByFamily = coroutineScope {
                families.map { fam ->
                    async { fam.familyId to runCatching { getFamilyMembers(fam.familyId) }.getOrDefault(emptyList()) }
                }.awaitAll().toMap()
            }

            // Cargar dosis ya resueltas hoy para no programar alarmas innecesarias tras tomas en otro dispositivo.
            val resolvedTodayLogIds = mutableSetOf<String>()
            val resolvedTodayKeys = mutableSetOf<String>()
            val logScopes = buildList {
                add("" to true)
                families.forEach { fam ->
                    val ctx = permsMap[fam.familyId]
                    val canReadLogs = ctx != null && !ctx.isSuspended && (
                        ctx.isPrimaryAdmin ||
                            ctx.permissions.medViewHistory ||
                            ctx.permissions.medView ||
                            ctx.permissions.treatView
                        )
                    if (canReadLogs) add(fam.familyId to false)
                }
            }
            logScopes.forEach { (fid, isPersonalScope) ->
                runCatching {
                    var q: Query = db.collection("medication_log")
                        .whereEqualTo("familyId", fid)
                        .whereEqualTo("fecha", todayStr)
                    if (isPersonalScope) q = q.whereEqualTo("userId", uid)
                    q.get().await().documents.forEach { doc ->
                        val estado = doc.getString("estado")
                        if (com.feliz.medfamilia.util.MedicationNotificationPolicy.isDoseAlreadyResolved(estado)) {
                            val lid = doc.getString("logId").orEmpty().ifBlank { doc.id }
                            if (lid.isNotBlank()) resolvedTodayLogIds += lid
                            val treatId = doc.getString("treatmentId").orEmpty()
                            val medId = doc.getString("medicationId").orEmpty()
                            val normHora = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                .normalizeHhMm(doc.getString("horaProgramada").orEmpty())
                            if (medId.isNotBlank() && normHora.isNotBlank()) {
                                resolvedTodayKeys += "$treatId|$medId|$normHora"
                            }
                        }
                    }
                }.onFailure { err ->
                    logFirestoreError("medication_log", "syncDeviceReminders.resolvedToday", err, "familyId=$fid")
                }
            }

            val activeOccurrenceKeys = mutableSetOf<String>()

            if (shouldSyncStandalone) {
                val personalMeds = getMedications("paciente_principal", "")
                val familyMeds = families.flatMap { fam ->
                    val ctx = permsMap[fam.familyId]
                    val allowed = ctx != null && !ctx.isSuspended &&
                        (ctx.isPrimaryAdmin || ctx.permissions.medScheduleReminders || ctx.permissions.medView)
                    if (allowed) getMedications("paciente_principal", fam.familyId) else emptyList()
                }
                val legacyMeds = (personalMeds + familyMeds).distinctBy { it.medicationId }
                val legacySchedules = getSchedulesForMedications(
                    legacyMeds.map { it.medicationId },
                    familyIdByMedId = legacyMeds.associate { it.medicationId to it.familyId }
                )
                legacyMeds.forEach { med ->
                    legacySchedules[med.medicationId].orEmpty()
                        .filter { com.feliz.medfamilia.util.RecordVisibility.isActive(it) }
                        .forEach { schedule ->
                            targetDates.forEach { date ->
                                if (!com.feliz.medfamilia.util.MedicationFormSpec.shouldRemindOnDate(schedule, date)) {
                                    return@forEach
                                }
                                val dateStr = date.toString()
                                val detLogId = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                    .buildDeterministicLogId(med.medicationId, schedule.scheduleId, dateStr)
                                val normHora = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                    .normalizeHhMm(schedule.horaProgramada)
                                if (date == today && (
                                        detLogId in resolvedTodayLogIds ||
                                            "|${med.medicationId}|$normHora" in resolvedTodayKeys
                                        )
                                ) {
                                    return@forEach
                                }
                                val doseQty = if (schedule.dosis > 0.0) schedule.dosis else med.dosisPorToma
                                val doseUnit = med.dosisUnidad.ifBlank { med.dispenseUnit.ifBlank { med.tipo } }
                                activeOccurrenceKeys += NotificationHelper.scheduleAllAlarms(
                                    context = context,
                                    medicationId = med.medicationId,
                                    medicationName = med.nombre,
                                    horaProgramada = schedule.horaProgramada,
                                    ventanaFin = schedule.ventanaFin,
                                    treatmentId = "",
                                    patientId = med.patientId.ifBlank { "paciente_principal" },
                                    familyId = med.familyId,
                                    logId = detLogId,
                                    scheduleKey = schedule.scheduleId,
                                    targetDate = date,
                                    skipPastTimes = true,
                                    doseLabel = com.feliz.medfamilia.util.MedicationFormSpec.formatDoseQuantityLabel(doseQty, doseUnit),
                                    minutesBefore = prefs.minutesBefore
                                )
                            }
                        }
                }
            }

            if (shouldSyncTreatments) {
                val allTreatments = getAllTreatments()
                allTreatments.forEach { treatment ->
                    val meds = getTreatmentMedications(treatment.treatmentId, treatment.familyId)
                    if (meds.isEmpty()) return@forEach

                    val fam = treatment.familyId.takeIf { it.isNotBlank() }?.let { familiesById[it] }
                    val myMember = treatment.familyId.takeIf { it.isNotBlank() }
                        ?.let { fid -> membersByFamily[fid]?.firstOrNull { it.uid == uid } }
                    val canRemind = FamilyPermissionsPolicy.shouldReceiveTreatmentReminders(
                        family = fam,
                        member = myMember,
                        treatment = treatment,
                        uid = uid
                    )
                    if (!canRemind) return@forEach

                    val schedulesMap = getSchedulesForMedications(meds.map { it.medicationId }, familyId = treatment.familyId)
                    val plansMap = getAdministrationPlans(
                        treatmentId = treatment.treatmentId,
                        treatmentFamilyId = treatment.familyId
                    )
                        .filter { plan ->
                            if (treatment.familyId.isBlank()) {
                                plan.familyId.isBlank() && plan.userId == uid
                            } else {
                                plan.familyId == treatment.familyId
                            }
                        }
                        .groupBy { it.medicationId }

                    meds.forEach { med ->
                        val resolvedFid = treatment.familyId
                        val resolvedPatientId = treatment.patientId.ifBlank { "paciente_principal" }
                        val medPlans = plansMap[med.medicationId].orEmpty()
                        targetDates.forEach { date ->
                            if (!com.feliz.medfamilia.util.MedicationNotificationPolicy.isTreatmentActiveOnDate(treatment, date)) {
                                return@forEach
                            }
                            val dateStr = date.toString()
                            if (medPlans.isNotEmpty()) {
                                val slots = DoseScheduleResolver.resolveForDate(
                                    treatmentStatus = TreatmentStatus.ACTIVE,
                                    plans = medPlans,
                                    targetDate = date
                                )
                                slots.forEach { slot ->
                                    if (slot.time.isNotBlank()) {
                                        val normHora = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                            .normalizeHhMm(slot.time)
                                        if (date == today &&
                                            "${treatment.treatmentId}|${med.medicationId}|$normHora" in resolvedTodayKeys
                                        ) {
                                            return@forEach
                                        }
                                        val slotUnit = if (slot.unit == DoseUnit.OTHER && slot.customUnit.isNotBlank()) {
                                            slot.customUnit
                                        } else {
                                            slot.unit.label
                                        }
                                        val planLogId = com.feliz.medfamilia.util.DailyTreatmentDosePlanner
                                            .buildPlanLogId(med.medicationId, normHora, dateStr)
                                        activeOccurrenceKeys += NotificationHelper.scheduleAllAlarms(
                                            context = context,
                                            medicationId = med.medicationId,
                                            medicationName = med.nombre,
                                            horaProgramada = slot.time,
                                            ventanaFin = com.feliz.medfamilia.util.MedicationFormSpec.defaultWindowEnd(slot.time),
                                            treatmentId = treatment.treatmentId,
                                            patientId = resolvedPatientId,
                                            familyId = resolvedFid,
                                            logId = planLogId,
                                            scheduleKey = com.feliz.medfamilia.util.DailyTreatmentDosePlanner.buildPlanScheduleKey(normHora),
                                            targetDate = date,
                                            skipPastTimes = true,
                                            doseLabel = com.feliz.medfamilia.util.MedicationFormSpec.formatDoseQuantityLabel(slot.prescribedQuantity, slotUnit),
                                            treatmentName = treatment.nombre,
                                            minutesBefore = prefs.minutesBefore
                                        )
                                    }
                                }
                            } else {
                                schedulesMap[med.medicationId].orEmpty()
                                    .filter {
                                        com.feliz.medfamilia.util.RecordVisibility.isActive(it) &&
                                            com.feliz.medfamilia.util.MedicationFormSpec.shouldRemindOnDate(it, date)
                                    }
                                    .forEach { sched ->
                                        val detLogId = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                            .buildDeterministicLogId(med.medicationId, sched.scheduleId, dateStr)
                                        val normHora = com.feliz.medfamilia.util.MedicationNotificationPolicy
                                            .normalizeHhMm(sched.horaProgramada)
                                        if (date == today && (
                                                detLogId in resolvedTodayLogIds ||
                                                    "${treatment.treatmentId}|${med.medicationId}|$normHora" in resolvedTodayKeys
                                                )
                                        ) {
                                            return@forEach
                                        }
                                        val doseQty = if (sched.dosis > 0.0) sched.dosis else if (med.dosis > 0.0) med.dosis else med.cantidadPorToma
                                        val doseUnit = med.dosisUnidad.ifBlank { med.dispenseUnit.ifBlank { med.tipo } }
                                        activeOccurrenceKeys += NotificationHelper.scheduleAllAlarms(
                                            context = context,
                                            medicationId = med.medicationId,
                                            medicationName = med.nombre,
                                            horaProgramada = sched.horaProgramada,
                                            ventanaFin = sched.ventanaFin,
                                            treatmentId = treatment.treatmentId,
                                            patientId = resolvedPatientId,
                                            familyId = resolvedFid,
                                            logId = detLogId,
                                            scheduleKey = sched.scheduleId,
                                            targetDate = date,
                                            skipPastTimes = true,
                                            doseLabel = com.feliz.medfamilia.util.MedicationFormSpec.formatDoseQuantityLabel(doseQty, doseUnit),
                                            treatmentName = treatment.nombre,
                                            minutesBefore = prefs.minutesBefore
                                        )
                                    }
                            }
                        }
                    }
                }
            }

            // Elimina únicamente alarmas obsoletas sin cancelar tomas vigentes de otros tratamientos u horas.
            NotificationHelper.pruneStaleAlarms(context, activeOccurrenceKeys)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "syncDeviceReminders failed", e)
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

    suspend fun markNotificationAsUnread(notificationId: String) {
        try {
            db.collection("notifications").document(notificationId)
                .update("leido", false).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "markNotificationAsUnread failed", e)
        }
    }

    suspend fun deleteNotification(notificationId: String) {
        try {
            val message = runCatching { db.collection("notifications").document(notificationId).get().await().getString("mensaje") ?: "" }.getOrDefault("")
            db.collection("notifications").document(notificationId).delete().await()
            saveAuditLog(
                action = "delete", entityType = "notification", entityId = notificationId,
                entityName = message,
                details = "Notificación eliminada de la bandeja."
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteNotification failed", e)
        }
    }
    suspend fun isUsernameAvailable(username: String): Result<Boolean> {
        return try {
            val normalized = com.feliz.medfamilia.util.UsernameValidator.normalize(username)
            val doc = db.collection("usernames").document(normalized).get().await()
            Result.success(!doc.exists())
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "isUsernameAvailable failed", e)
            Result.failure(e)
        }
    }

    suspend fun reserveUsername(uid: String, username: String): Result<Unit> {
        return try {
            val trimmed = username.trim()
            val normalized = com.feliz.medfamilia.util.UsernameValidator.normalize(trimmed)
            val usernameRef = db.collection("usernames").document(normalized)
            val userRef = db.collection("users").document(uid)

            db.runTransaction { transaction ->
                val snapshot = transaction.get(usernameRef)
                if (snapshot.exists()) {
                    throw IllegalStateException("Este nombre de usuario ya está en uso.")
                }
                transaction.set(
                    usernameRef,
                    mapOf(
                        "uid" to uid,
                        "username" to trimmed,
                        "usernameLower" to normalized,
                        "createdAt" to com.google.firebase.Timestamp.now()
                    )
                )
                transaction.set(
                    userRef,
                    mapOf(
                        "username" to trimmed,
                        "usernameLower" to normalized
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "reserveUsername failed", e)
            Result.failure(e)
        }
    }

    suspend fun changeUsername(uid: String, oldUsernameLower: String, newUsername: String): Result<Unit> {
        return try {
            val trimmed = newUsername.trim()
            val newNormalized = com.feliz.medfamilia.util.UsernameValidator.normalize(trimmed)
            if (oldUsernameLower == newNormalized) {
                db.collection("users").document(uid)
                    .set(mapOf("username" to trimmed), com.google.firebase.firestore.SetOptions.merge())
                    .await()
                return Result.success(Unit)
            }

            val newRef = db.collection("usernames").document(newNormalized)
            val oldRef = if (oldUsernameLower.isNotBlank()) db.collection("usernames").document(oldUsernameLower) else null
            val userRef = db.collection("users").document(uid)

            db.runTransaction { transaction ->
                val newSnap = transaction.get(newRef)
                if (newSnap.exists()) {
                    throw IllegalStateException("Este nombre de usuario ya está en uso.")
                }
                val oldSnap = oldRef?.let { transaction.get(it) }

                transaction.set(
                    newRef,
                    mapOf(
                        "uid" to uid,
                        "username" to trimmed,
                        "usernameLower" to newNormalized,
                        "createdAt" to com.google.firebase.Timestamp.now()
                    )
                )
                transaction.set(
                    userRef,
                    mapOf(
                        "username" to trimmed,
                        "usernameLower" to newNormalized
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
                if (oldSnap != null && oldSnap.exists() && oldSnap.getString("uid") == uid) {
                    transaction.delete(oldRef)
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "changeUsername failed", e)
            Result.failure(e)
        }
    }

    suspend fun getPatients(): List<com.feliz.medfamilia.data.model.Patient> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = db.collection("patients")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(com.feliz.medfamilia.data.model.Patient::class.java)?.copy(patientId = doc.id)
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getPatients failed", e)
            emptyList()
        }
    }

    /**
     * Obtiene los perfiles de pacientes autorizados del usuario actual (personales y de todas sus familias activas
     * donde cuente con permiso de visualización de pacientes).
     */
    suspend fun getAuthorizedPatientsForUser(includeArchived: Boolean = false): List<com.feliz.medfamilia.data.model.Patient> {
        val uid = getCurrentUserId() ?: return emptyList()
        val result = mutableListOf<Patient>()
        try {
            val personalSnap = db.collection("patients")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            personalSnap.documents.mapNotNullTo(result) { doc ->
                doc.toObject(Patient::class.java)?.copy(patientId = doc.id)
            }

            val permsMap = runCatching { getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
            val familyIds = (permsMap.keys + listOfNotNull(getUserFamilyId().takeIf { it.isNotBlank() })).distinct()
            for (fid in familyIds) {
                val ctx = permsMap[fid] ?: getEffectiveFamilyPermissions(fid, uid)
                val canView = ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.patientsView)
                if (!canView) continue
                val famSnap = runCatching {
                    db.collection("patients").whereEqualTo("familyId", fid).get().await()
                }.getOrNull() ?: continue
                famSnap.documents.mapNotNullTo(result) { doc ->
                    doc.toObject(Patient::class.java)?.copy(patientId = doc.id)
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAuthorizedPatientsForUser failed", e)
        }
        return result
            .distinctBy { it.patientId }
            .filter { includeArchived || !it.archivado }
            .filter { p ->
                p.familyId.isBlank() && (p.userId == uid || p.userId.isBlank()) ||
                    p.familyId.isNotBlank()
            }
            .sortedBy { it.nombre.lowercase() }
    }

    suspend fun savePatientProfile(patient: com.feliz.medfamilia.data.model.Patient): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            if (patient.familyId.isNotBlank()) {
                requireFamilyPermission(patient.familyId, "administrar perfiles de pacientes") { p -> p.patientsManage }
            }
            val docRef = if (patient.patientId.isNotBlank()) {
                db.collection("patients").document(patient.patientId)
            } else {
                db.collection("patients").document()
            }
            val toSave = patient.copy(patientId = docRef.id, userId = patient.userId.ifBlank { uid })
            docRef.set(toSave).await()
            saveAuditLog(
                action = if (patient.patientId.isBlank()) "create_patient" else "update_patient",
                entityType = "patient",
                entityId = docRef.id,
                entityName = toSave.nombre,
                familyId = toSave.familyId,
                details = "Ficha de paciente ${toSave.nombre} guardada."
            )
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "savePatient failed", e)
            Result.failure(e)
        }
    }

    suspend fun setPatientArchived(patientId: String, archived: Boolean): Result<Unit> {
        return try {
            val uid = getCurrentUserId() ?: ""
            val doc = db.collection("patients").document(patientId).get().await()
            val patient = doc.toObject(Patient::class.java)
            if (patient != null && patient.familyId.isNotBlank()) {
                requireFamilyPermission(patient.familyId, "archivar o restaurar pacientes") { p -> p.patientsManage }
            }
            val update = if (archived) {
                mapOf(
                    "archivado" to true,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            } else {
                mapOf(
                    "archivado" to false,
                    "deletedAt" to null,
                    "deletedBy" to ""
                )
            }
            db.collection("patients").document(patientId).update(update).await()
            saveAuditLog(
                action = if (archived) "soft_delete" else "restore",
                entityType = "patient",
                entityId = patientId,
                entityName = patient?.nombre ?: "",
                familyId = patient?.familyId ?: "",
                details = if (archived) "Paciente archivado; historiales medicos conservados."
                else "Paciente restaurado al listado activo.",
                beforeState = "archivado=${!archived}",
                afterState = "archivado=$archived"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "setPatientArchived failed", e)
            Result.failure(e)
        }
    }

    suspend fun deletePatient(patientId: String): Result<Unit> {
        return try {
            val uid = getCurrentUserId() ?: ""
            val doc = db.collection("patients").document(patientId).get().await()
            val patient = doc.toObject(Patient::class.java)
            if (patient != null && patient.familyId.isNotBlank()) {
                requireFamilyPermission(patient.familyId, "eliminar pacientes") { p -> p.patientsManage }
            }
            db.collection("patients").document(patientId).update(
                mapOf(
                    "archivado" to true,
                    "deletedAt" to System.currentTimeMillis(),
                    "deletedBy" to uid
                )
            ).await()
            saveAuditLog(
                action = "soft_delete", entityType = "patient", entityId = patientId,
                entityName = patient?.nombre ?: "", familyId = patient?.familyId ?: "",
                details = "Paciente archivado; historiales medicos conservados.",
                beforeState = "archivado=false", afterState = "archivado=true"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deletePatient failed", e)
            Result.failure(e)
        }
    }

    suspend fun restorePatient(patientId: String): Result<Unit> {
        return try {
            val doc = db.collection("patients").document(patientId).get().await()
            val patient = doc.toObject(Patient::class.java) ?: return Result.failure(IllegalStateException("Paciente no encontrado"))
            if (patient.familyId.isNotBlank()) {
                requireFamilyPermission(patient.familyId, "restaurar pacientes") { p -> p.patientsManage }
            }
            db.collection("patients").document(patientId).update(
                mapOf("archivado" to false, "deletedAt" to null, "deletedBy" to "")
            ).await()
            saveAuditLog(
                action = "restore", entityType = "patient", entityId = patientId,
                entityName = patient.nombre, familyId = patient.familyId,
                details = "Paciente restaurado."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "restorePatient failed", e)
            Result.failure(e)
        }
    }

    // --- Fase 2: AdministrationPlan & AdministrationLog ---

    suspend fun saveAdministrationPlan(plan: com.feliz.medfamilia.data.model.AdministrationPlan): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val planFamilyId = when {
                plan.treatmentId.isNotBlank() -> db.collection("treatments").document(plan.treatmentId).get().await()
                    .toObject(Treatment::class.java)?.familyId.orEmpty()
                plan.patientId.isNotBlank() -> db.collection("patients").document(plan.patientId).get().await()
                    .toObject(Patient::class.java)?.familyId.orEmpty()
                else -> ""
            }
            if (planFamilyId.isNotBlank()) {
                requireFamilyPermission(planFamilyId, "modificar horarios y dosis") { p ->
                    p.medEditSchedulesAndDoses || p.medScheduleReminders
                }
            }
            val docRef = if (plan.planId.isNotBlank()) {
                db.collection("administration_plans").document(plan.planId)
            } else {
                db.collection("administration_plans").document()
            }
            val toSave = plan.copy(
                planId = docRef.id,
                userId = uid,
                familyId = planFamilyId.ifBlank { plan.familyId },
                createdByUid = uid
            )
            docRef.set(toSave).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveAdministrationPlan failed", e)
            Result.failure(e)
        }
    }

    suspend fun getAdministrationPlans(
        treatmentId: String? = null,
        patientId: String? = null,
        treatmentFamilyId: String = ""
    ): List<com.feliz.medfamilia.data.model.AdministrationPlan> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            fun applyCommonFilters(base: Query): Query {
                var q = base
                if (!treatmentId.isNullOrBlank()) q = q.whereEqualTo("treatmentId", treatmentId)
                if (!patientId.isNullOrBlank()) q = q.whereEqualTo("patientId", patientId)
                return q
            }

            val merged = LinkedHashMap<String, com.feliz.medfamilia.data.model.AdministrationPlan>()

            val ownSnap = runCatching {
                var ownQuery = applyCommonFilters(
                    db.collection("administration_plans").whereEqualTo("userId", uid)
                )
                if (treatmentFamilyId.isBlank()) {
                    ownQuery = ownQuery.whereEqualTo("familyId", "")
                } else {
                    ownQuery = ownQuery.whereEqualTo("familyId", treatmentFamilyId)
                }
                ownQuery.get().await()
            }.onFailure { err ->
                logFirestoreError(
                    "administration_plans",
                    "getAdministrationPlans.own",
                    err,
                    "treatmentId=${treatmentId.orEmpty()} familyId=$treatmentFamilyId"
                )
            }.getOrNull()
            ownSnap?.documents?.forEach { doc ->
                doc.toObject(com.feliz.medfamilia.data.model.AdministrationPlan::class.java)
                    ?.copy(planId = doc.id)
                    ?.let { merged[it.planId] = it }
            }

            if (treatmentFamilyId.isNotBlank()) {
                runCatching {
                    val famSnap = applyCommonFilters(
                        db.collection("administration_plans").whereEqualTo("familyId", treatmentFamilyId)
                    ).get().await()
                    famSnap.documents.forEach { doc ->
                        doc.toObject(com.feliz.medfamilia.data.model.AdministrationPlan::class.java)
                            ?.copy(planId = doc.id)
                            ?.let { merged[it.planId] = it }
                    }
                }.onFailure { err ->
                    logFirestoreError(
                        "administration_plans",
                        "getAdministrationPlans.family",
                        err,
                        "treatmentId=${treatmentId.orEmpty()} familyId=$treatmentFamilyId"
                    )
                }
            } else if (!treatmentId.isNullOrBlank()) {
                // Solo consultar sin familyId si el tratamiento es propio (no conocido como familiar)
                runCatching {
                    val treatSnap = applyCommonFilters(
                        db.collection("administration_plans")
                            .whereEqualTo("treatmentId", treatmentId)
                            .whereEqualTo("userId", uid)
                    ).get().await()
                    treatSnap.documents.forEach { doc ->
                        doc.toObject(com.feliz.medfamilia.data.model.AdministrationPlan::class.java)
                            ?.copy(planId = doc.id)
                            ?.let { merged[it.planId] = it }
                    }
                }.onFailure { err ->
                    logFirestoreError(
                        "administration_plans",
                        "getAdministrationPlans.treatmentPersonal",
                        err,
                        "treatmentId=$treatmentId"
                    )
                }
            }

            merged.values.toList()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAdministrationPlans failed", e)
            emptyList()
        }
    }

    suspend fun createNewPlanVersion(
        previousPlanId: String,
        newEffectiveFromDate: java.time.LocalDate,
        changeReason: String,
        transform: (com.feliz.medfamilia.data.model.AdministrationPlan) -> com.feliz.medfamilia.data.model.AdministrationPlan
    ): Result<com.feliz.medfamilia.data.model.AdministrationPlan> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val prevRef = db.collection("administration_plans").document(previousPlanId)
            val newRef = db.collection("administration_plans").document()

            val created = db.runTransaction { transaction ->
                val prevSnap = transaction.get(prevRef)
                val prevPlan = prevSnap.toObject(com.feliz.medfamilia.data.model.AdministrationPlan::class.java)
                    ?.copy(planId = prevSnap.id)
                    ?: throw IllegalStateException("Plan anterior no encontrado")

                if (prevPlan.userId != uid) {
                    throw SecurityException("No autorizado para modificar este plan")
                }

                val (closedPrev, nextVersion) = com.feliz.medfamilia.domain.dosing.PlanVersionManager.createNewVersion(
                    previousPlan = prevPlan,
                    newEffectiveFromDate = newEffectiveFromDate,
                    changeReason = changeReason,
                    updatedByUid = uid,
                    transform = transform
                )
                val finalNext = nextVersion.copy(planId = newRef.id)
                transaction.set(prevRef, closedPrev)
                transaction.set(newRef, finalNext)
                finalNext
            }.await()

            Result.success(created)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "createNewPlanVersion failed", e)
            Result.failure(e)
        }
    }

    suspend fun recordAdministration(log: com.feliz.medfamilia.data.model.AdministrationLog): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val resolvedFamilyId = log.familyId.ifBlank {
                when {
                    log.treatmentId.isNotBlank() -> runCatching {
                        db.collection("treatments").document(log.treatmentId).get().await()
                            .toObject(Treatment::class.java)?.familyId.orEmpty()
                    }.getOrDefault("")
                    log.patientId.isNotBlank() -> runCatching {
                        db.collection("patients").document(log.patientId).get().await()
                            .toObject(Patient::class.java)?.familyId.orEmpty()
                    }.getOrDefault("")
                    else -> ""
                }
            }
            val docId = when {
                log.logId.isNotBlank() -> log.logId
                log.scheduledDate.isNotBlank() && log.scheduledTime.isNotBlank() && log.prnReason.isBlank() ->
                    "${log.treatmentId}_${log.medicationId}_${log.scheduledDate}_${log.scheduledTime.replace(":", "")}"
                else -> db.collection("administration_logs").document().id
            }
            val docRef = db.collection("administration_logs").document(docId)
            val toSave = log.copy(
                logId = docId,
                userId = uid,
                familyId = resolvedFamilyId,
                recordedByUid = uid,
                createdAt = System.currentTimeMillis()
            )
            docRef.set(toSave).await()
            Result.success(docId)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "recordAdministration failed", e)
            Result.failure(e)
        }
    }

    suspend fun correctAdministration(
        originalLogId: String,
        correctedLog: com.feliz.medfamilia.data.model.AdministrationLog
    ): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val origRef = db.collection("administration_logs").document(originalLogId)
            val newRef = db.collection("administration_logs").document()

            db.runTransaction { transaction ->
                val origSnap = transaction.get(origRef)
                val orig = origSnap.toObject(com.feliz.medfamilia.data.model.AdministrationLog::class.java)
                    ?: throw IllegalStateException("Registro original no encontrado")
                if (orig.userId != uid) {
                    throw SecurityException("No autorizado para corregir este registro")
                }

                val resolvedFam = correctedLog.familyId.ifBlank { orig.familyId }
                val newLog = correctedLog.copy(
                    logId = newRef.id,
                    userId = uid,
                    familyId = resolvedFam,
                    recordedByUid = uid,
                    correctsLogId = originalLogId,
                    createdAt = System.currentTimeMillis()
                )
                transaction.set(newRef, newLog)
                transaction.update(origRef, "supersededByLogId", newRef.id)
                newRef.id
            }.await()

            Result.success(newRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "correctAdministration failed", e)
            Result.failure(e)
        }
    }

    suspend fun getAdministrationLogs(
        patientId: String? = null,
        treatmentId: String? = null,
        treatmentFamilyId: String = ""
    ): List<com.feliz.medfamilia.data.model.AdministrationLog> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            fun applyCommonFilters(base: Query): Query {
                var q = base
                if (!patientId.isNullOrBlank()) q = q.whereEqualTo("patientId", patientId)
                if (!treatmentId.isNullOrBlank()) q = q.whereEqualTo("treatmentId", treatmentId)
                return q
            }

            val merged = LinkedHashMap<String, com.feliz.medfamilia.data.model.AdministrationLog>()

            val ownSnap = applyCommonFilters(
                db.collection("administration_logs").whereEqualTo("userId", uid)
            ).get().await()
            ownSnap.documents.forEach { doc ->
                doc.toObject(com.feliz.medfamilia.data.model.AdministrationLog::class.java)
                    ?.copy(logId = doc.id)
                    ?.let { merged[it.logId] = it }
            }

            if (treatmentFamilyId.isNotBlank()) {
                runCatching {
                    val famSnap = applyCommonFilters(
                        db.collection("administration_logs").whereEqualTo("familyId", treatmentFamilyId)
                    ).get().await()
                    famSnap.documents.forEach { doc ->
                        doc.toObject(com.feliz.medfamilia.data.model.AdministrationLog::class.java)
                            ?.copy(logId = doc.id)
                            ?.let { merged[it.logId] = it }
                    }
                }
            }

            if (!treatmentId.isNullOrBlank()) {
                runCatching {
                    val treatSnap = applyCommonFilters(
                        db.collection("administration_logs").whereEqualTo("treatmentId", treatmentId)
                    ).get().await()
                    treatSnap.documents.forEach { doc ->
                        doc.toObject(com.feliz.medfamilia.data.model.AdministrationLog::class.java)
                            ?.copy(logId = doc.id)
                            ?.let { merged[it.logId] = it }
                    }
                }
            }

            merged.values.toList()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAdministrationLogs failed", e)
            emptyList()
        }
    }

    suspend fun updateUserAvatar(
        avatarType: String,
        avatarId: String,
        useDefaultAvatar: Boolean
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val updates = mutableMapOf<String, Any>(
                "avatarType" to avatarType,
                "avatarId" to avatarId,
                "useDefaultAvatar" to useDefaultAvatar
            )
            val normalizedType = avatarType.trim().uppercase()
            val ownPhotoUrl = auth.currentUser?.takeIf { it.uid == uid }?.photoUrl?.toString().orEmpty().trim()
            if (ownPhotoUrl.isNotBlank() && (normalizedType == "GOOGLE" || normalizedType == "DEFAULT")) {
                updates["profileImageUrl"] = ownPhotoUrl
            }
            db.collection("users").document(uid)
                .set(
                    updates,
                    com.google.firebase.firestore.SetOptions.merge()
                )
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateUserAvatar failed", e)
            Result.failure(e)
        }
    }

    // --- Citas Médicas ---

    suspend fun saveAppointment(appointment: com.feliz.medfamilia.data.model.MedicalAppointment): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            if (appointment.familyId.isNotBlank()) {
                requireFamilyPermission(appointment.familyId, "administrar citas médicas") { p -> p.appointmentsManage }
            }
            val docRef = if (appointment.appointmentId.isNotBlank()) {
                db.collection("appointments").document(appointment.appointmentId)
            } else {
                db.collection("appointments").document()
            }
            val toSave = appointment.copy(
                appointmentId = docRef.id,
                userId = uid,
                updatedAt = System.currentTimeMillis()
            )
            docRef.set(toSave).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveAppointment failed", e)
            Result.failure(e)
        }
    }

    suspend fun getAppointments(patientId: String? = null): List<com.feliz.medfamilia.data.model.MedicalAppointment> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            var query: com.google.firebase.firestore.Query = db.collection("appointments")
                .whereEqualTo("userId", uid)
            if (!patientId.isNullOrBlank()) {
                query = query.whereEqualTo("patientId", patientId)
            }
            val snap = query.get().await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(com.feliz.medfamilia.data.model.MedicalAppointment::class.java)?.copy(appointmentId = doc.id)
            }.sortedBy { "${it.appointmentDate} ${it.startTime}" }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAppointments failed", e)
            emptyList()
        }
    }

    suspend fun updateAppointmentStatus(
        appointmentId: String,
        status: com.feliz.medfamilia.data.model.AppointmentStatus,
        newDate: String? = null,
        newTime: String? = null,
        previousDateTime: String? = null
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val ref = db.collection("appointments").document(appointmentId)
            val snap = ref.get().await()
            val famId = snap.getString("familyId").orEmpty()
            if (famId.isNotBlank()) {
                requireFamilyPermission(famId, "actualizar citas médicas") { p -> p.appointmentsManage }
            } else if (snap.getString("userId") != uid) {
                return Result.failure(SecurityException("No autorizado"))
            }
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to System.currentTimeMillis()
            )
            if (!newDate.isNullOrBlank()) updates["appointmentDate"] = newDate
            if (!newTime.isNullOrBlank()) updates["startTime"] = newTime
            if (!previousDateTime.isNullOrBlank()) updates["previousDateTime"] = previousDateTime
            ref.update(updates).await()
            if (status.name == "CANCELLED") {
                saveAuditLog(
                    action = "cancel", entityType = "appointment", entityId = appointmentId,
                    entityName = snap.getString("title") ?: "",
                    details = "Cita médica cancelada; historial clínico no modificado."
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateAppointmentStatus failed", e)
            Result.failure(e)
        }
    }

    // --- Lista de Compra de Medicamentos ---

    suspend fun getShoppingList(familyId: String = ""): List<com.feliz.medfamilia.data.model.ShoppingListItem> {
        return getShoppingListDetailed(familyId).getOrDefault(emptyList())
    }

    suspend fun getShoppingListDetailed(familyId: String = ""): Result<List<com.feliz.medfamilia.data.model.ShoppingListItem>> {
        val uid = getCurrentUserId() ?: return Result.success(emptyList())
        return try {
            val personalSnap = db.collection("shopping_list")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get()
                .await()
            val personalItems = personalSnap.documents.mapNotNull { doc ->
                doc.toObject(com.feliz.medfamilia.data.model.ShoppingListItem::class.java)?.copy(itemId = doc.id)
            }
            val familyItems = if (familyId.isNotBlank()) {
                val ctx = getEffectiveFamilyPermissions(familyId, uid)
                if (!ctx.isPrimaryAdmin && (ctx.isSuspended || (!ctx.permissions.shopView && !ctx.permissions.shopViewHistory))) {
                    emptyList()
                } else {
                    db.collection("shopping_list")
                        .whereEqualTo("familyId", familyId)
                        .get()
                        .await()
                        .documents.mapNotNull { doc ->
                            doc.toObject(com.feliz.medfamilia.data.model.ShoppingListItem::class.java)?.copy(itemId = doc.id)
                        }
                }
            } else emptyList()

            val merged = (personalItems + familyItems)
                .distinctBy { it.itemId }
                .sortedWith(
                    compareBy<com.feliz.medfamilia.data.model.ShoppingListItem> { it.comprado }
                        .thenBy { it.nombre.lowercase() }
                )
            Result.success(merged)
        } catch (e: Exception) {
            logFirestoreError("shopping_list", "getShoppingList", e, "familyId=$familyId")
            Result.failure(IllegalStateException(describeFirestoreError(e, "cargar la lista de compras"), e))
        }
    }

    fun listenShoppingList(
        familyId: String = "",
        canViewFamilyShop: Boolean = true,
        onUpdate: (List<com.feliz.medfamilia.data.model.ShoppingListItem>) -> Unit,
        onError: (Throwable) -> Unit = {}
    ): com.google.firebase.firestore.ListenerRegistration {
        val uid = getCurrentUserId() ?: return com.google.firebase.firestore.ListenerRegistration { }
        var personalItems: List<com.feliz.medfamilia.data.model.ShoppingListItem> = emptyList()
        var familyItems: List<com.feliz.medfamilia.data.model.ShoppingListItem> = emptyList()

        fun publish() {
            val merged = (personalItems + familyItems)
                .distinctBy { it.itemId }
                .sortedWith(
                    compareBy<com.feliz.medfamilia.data.model.ShoppingListItem> { it.comprado }
                        .thenBy { it.nombre.lowercase() }
                )
            onUpdate(merged)
        }

        val personalReg = db.collection("shopping_list")
            .whereEqualTo("userId", uid)
            .whereEqualTo("familyId", "")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    logFirestoreError("shopping_list", "listenShoppingList_personal", err, "scope=personal")
                    onError(IllegalStateException(describeFirestoreError(err, "sincronizar tu lista de compras personal"), err))
                    return@addSnapshotListener
                }
                personalItems = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(com.feliz.medfamilia.data.model.ShoppingListItem::class.java)?.copy(itemId = doc.id)
                }.orEmpty()
                publish()
            }

        val familyReg = if (familyId.isNotBlank() && canViewFamilyShop) {
            db.collection("shopping_list")
                .whereEqualTo("familyId", familyId)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        logFirestoreError("shopping_list", "listenShoppingList_family", err, "familyId=$familyId")
                        onError(IllegalStateException(describeFirestoreError(err, "sincronizar la lista de compras familiar"), err))
                        return@addSnapshotListener
                    }
                    familyItems = snap?.documents?.mapNotNull { doc ->
                        doc.toObject(com.feliz.medfamilia.data.model.ShoppingListItem::class.java)?.copy(itemId = doc.id)
                    }.orEmpty()
                    publish()
                }
        } else null

        return com.google.firebase.firestore.ListenerRegistration {
            personalReg.remove()
            familyReg?.remove()
        }
    }

    suspend fun getInventoryMedicationOptions(
        patientId: String,
        familyId: String = ""
    ): List<com.feliz.medfamilia.data.model.InventoryMedicationOption> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val personalMeds = getMedications(patientId, "")
            val familyMeds = if (familyId.isNotBlank()) getMedications(patientId, familyId) else emptyList()
            val standaloneMeds = (personalMeds + familyMeds)
                .distinctBy { it.medicationId }
                .map { med ->
                val p = com.feliz.medfamilia.util.MedicationCatalog.byForm(med.tipo)
                com.feliz.medfamilia.data.model.InventoryMedicationOption(
                    medicationId = med.medicationId,
                    sourceType = "MEDICATION",
                    familyId = med.familyId,
                    nombre = med.nombre,
                    tipo = med.tipo,
                    stockActual = med.stockCantidad,
                    stockMinimo = med.stockMinimo,
                    stockDisponible = med.stockDisponible,
                    purchaseUnit = med.purchaseUnit.ifBlank { p.purchaseUnit },
                    inventoryUnit = med.inventoryUnit.ifBlank { p.inventoryUnit },
                    dispenseUnit = med.dispenseUnit.ifBlank { p.dispenseUnit },
                    unitsPerPurchase = med.unitsPerPurchase.takeIf { it > 0.0 } ?: p.unitsPerPurchase
                )
            }
            val personalTreatments = getPersonalTreatments(uid)
            val familyTreatments = if (familyId.isNotBlank()) getTreatments(familyId) else emptyList()
            val allTreatments = (personalTreatments + familyTreatments).distinctBy { it.treatmentId }
            val legacyTreatmentOptions = allTreatments.flatMap { treatment ->
                getTreatmentMedications(treatment.treatmentId, treatment.familyId)
                    .filter { it.inventoryItemId.isBlank() }
                    .map { med ->
                        val p = com.feliz.medfamilia.util.MedicationCatalog.byForm(med.tipo)
                        com.feliz.medfamilia.data.model.InventoryMedicationOption(
                            medicationId = med.medicationId,
                            sourceType = "TREATMENT_MEDICATION",
                            treatmentId = treatment.treatmentId,
                            treatmentName = treatment.nombre,
                            familyId = treatment.familyId,
                            nombre = med.nombre,
                            tipo = med.tipo,
                            stockActual = med.stockActual,
                            stockMinimo = med.stockMinimo,
                            stockDisponible = med.stockActual > 0.0,
                            purchaseUnit = med.purchaseUnit.ifBlank { p.purchaseUnit },
                            inventoryUnit = med.inventoryUnit.ifBlank { p.inventoryUnit },
                            dispenseUnit = med.dispenseUnit.ifBlank { p.dispenseUnit },
                            unitsPerPurchase = med.unitsPerPurchase.takeIf { it > 0.0 } ?: p.unitsPerPurchase
                        )
                    }
            }
            (standaloneMeds + legacyTreatmentOptions).sortedBy { it.nombre.lowercase() }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getInventoryMedicationOptions failed", e)
            emptyList()
        }
    }

    suspend fun saveShoppingListItem(
        item: com.feliz.medfamilia.data.model.ShoppingListItem,
        mergeIfDuplicate: Boolean = false
    ): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val isEditingExisting = item.itemId.isNotBlank()
            if (item.familyId.isNotBlank()) {
                requireFamilyPermission(
                    item.familyId,
                    if (isEditingExisting) "modificar productos de la lista de compras" else "agregar productos a la lista de compras"
                ) { p ->
                    if (isEditingExisting) p.shopEditItem || p.shopEditQuantities else p.shopAddItem || p.shopCreateList
                }
            }
            if (item.linkedMedicationId.isNotBlank()) {
                val srcType = item.linkedSourceType.trim()
                val resolvedInvFamilyId: String?
                val resolvedTmFamilyId: String?
                when (srcType) {
                    "MEDICATION" -> {
                        val medSnap = db.collection("medications").document(item.linkedMedicationId).get().await()
                        if (!medSnap.exists()) {
                            return Result.failure(IllegalStateException("El medicamento vinculado no existe en el inventario."))
                        }
                        resolvedInvFamilyId = medSnap.getString("familyId").orEmpty()
                        resolvedTmFamilyId = null
                    }
                    "TREATMENT_MEDICATION" -> {
                        val tmSnap = db.collection("treatment_medications").document(item.linkedMedicationId).get().await()
                        if (!tmSnap.exists()) {
                            return Result.failure(IllegalStateException("El medicamento vinculado no existe en el tratamiento."))
                        }
                        resolvedTmFamilyId = tmSnap.getString("familyId").orEmpty()
                        val invId = tmSnap.getString("inventoryItemId").orEmpty().trim()
                        resolvedInvFamilyId = if (invId.isNotBlank()) {
                            val invSnap = db.collection("medications").document(invId).get().await()
                            if (!invSnap.exists()) {
                                return Result.failure(IllegalStateException("La ficha de inventario vinculada no existe."))
                            }
                            invSnap.getString("familyId").orEmpty()
                        } else {
                            null
                        }
                    }
                    else -> {
                        return Result.failure(IllegalArgumentException("Tipo de vínculo de medicamento no válido."))
                    }
                }
                val scopeCheck = com.feliz.medfamilia.util.ShoppingScopePolicy.validateLinkedScope(
                    shoppingFamilyId = item.familyId,
                    resolvedInventoryFamilyId = resolvedInvFamilyId,
                    resolvedTreatmentMedFamilyId = resolvedTmFamilyId
                )
                if (scopeCheck.isFailure) {
                    return Result.failure(scopeCheck.exceptionOrNull()!!)
                }
            }
            val existingResult = getShoppingListDetailed(item.familyId)
            val existing = existingResult.getOrElse { err ->
                return Result.failure(err)
            }.filter { it.familyId == item.familyId }
            val cleanCategoria = if (
                item.categoria.equals(com.feliz.medfamilia.data.model.ShoppingItemCategory.GENERAL.name, true) &&
                item.linkedMedicationId.isBlank()
            ) {
                com.feliz.medfamilia.data.model.ShoppingItemCategory.GENERAL.name
            } else {
                com.feliz.medfamilia.data.model.ShoppingItemCategory.MEDICAMENTO.name
            }
            val isMedication = cleanCategoria == com.feliz.medfamilia.data.model.ShoppingItemCategory.MEDICAMENTO.name
            val effectiveTipo = if (isMedication) {
                item.medicationTipo.ifBlank { "pastilla" }.take(40)
            } else {
                item.medicationTipo.ifBlank { "producto" }.take(40)
            }
            val presentation = com.feliz.medfamilia.util.MedicationCatalog.byForm(effectiveTipo)
            val unitsPerPurchase = if (item.unitsPerPurchase > 0.0) item.unitsPerPurchase else presentation.unitsPerPurchase
            val allowFractional = !isMedication || presentation.allowsFractional || item.purchaseUnit.equals("ml", true) || item.purchaseUnit.equals("g", true)
            val validation = com.feliz.medfamilia.util.ShoppingListValidator.validateForm(
                name = item.nombre,
                brand = item.marcaComercial,
                quantityRaw = item.cantidad.toString(),
                priceRaw = item.precioUnitario?.toString().orEmpty(),
                description = item.descripcion,
                linkedMedicationId = item.linkedMedicationId,
                existingItems = if (mergeIfDuplicate) emptyList() else existing,
                editingItemId = item.itemId,
                allowFractionalQuantity = allowFractional,
                unitsPerPurchase = unitsPerPurchase,
                presentationRaw = item.presentacion,
                isMedication = isMedication
            )
            if (!validation.isValid) {
                val msg = listOfNotNull(
                    validation.nameError, validation.brandError, validation.presentationError,
                    validation.quantityError, validation.priceError, validation.descriptionError,
                    validation.duplicateError, validation.conversionError
                ).firstOrNull() ?: "Datos inválidos"
                return Result.failure(IllegalArgumentException(msg))
            }

            // Upsert inteligente: si ya existe pendiente vinculado al mismo medicamento, actualizar cantidad.
            val duplicate = existing.firstOrNull { ex ->
                ex.familyId == item.familyId &&
                    ex.itemId != item.itemId && !ex.comprado && !ex.stockConfirmado &&
                    ((item.linkedMedicationId.isNotBlank() && ex.linkedMedicationId == item.linkedMedicationId) ||
                        (item.linkedMedicationId.isBlank() &&
                            ex.categoryEnum.name == cleanCategoria &&
                            ex.nombre.trim().equals(validation.sanitizedName, true) &&
                            ex.marcaComercial.trim().equals(validation.sanitizedBrand, true) &&
                            (validation.sanitizedPresentation.isBlank() ||
                                ex.presentacion.trim().equals(validation.sanitizedPresentation, true))))
            }
            if (item.itemId.isBlank() && duplicate != null && item.familyId.isNotBlank()) {
                requireFamilyPermission(
                    item.familyId,
                    "actualizar cantidad de un producto existente en la lista de compras"
                ) { p ->
                    p.shopEditItem || p.shopEditQuantities
                }
            }
            val target = if (item.itemId.isBlank() && duplicate != null) duplicate else item
            val docRef = if (target.itemId.isNotBlank()) db.collection("shopping_list").document(target.itemId) else db.collection("shopping_list").document()
            val now = System.currentTimeMillis()
            val mergedQty = if (item.itemId.isBlank() && duplicate != null) duplicate.cantidad + validation.parsedQuantity else validation.parsedQuantity
            val toSave = target.copy(
                itemId = docRef.id,
                userId = if (target.userId.isNotBlank()) target.userId else uid,
                familyId = if (target.itemId.isNotBlank()) target.familyId else item.familyId,
                categoria = cleanCategoria,
                presentacion = validation.sanitizedPresentation.ifBlank {
                    if (target.itemId.isNotBlank()) target.presentacion else ""
                }.take(80),
                nombre = validation.sanitizedName.take(120),
                marcaComercial = validation.sanitizedBrand.take(80),
                cantidad = mergedQty,
                precioUnitario = validation.parsedPrice ?: target.precioUnitario,
                descripcion = validation.sanitizedDescription.take(250),
                medicationTipo = effectiveTipo,
                linkedMedicationId = item.linkedMedicationId.ifBlank { target.linkedMedicationId },
                linkedSourceType = item.linkedSourceType.ifBlank { target.linkedSourceType },
                linkedTreatmentId = item.linkedTreatmentId.ifBlank { target.linkedTreatmentId },
                purchaseUnit = item.purchaseUnit.ifBlank { if (isMedication) presentation.purchaseUnit else "unidad" }.take(40),
                inventoryUnit = item.inventoryUnit.ifBlank { if (isMedication) presentation.inventoryUnit else "unidad" }.take(40),
                unitsPerPurchase = unitsPerPurchase,
                updatedAt = now,
                createdAt = if (target.itemId.isNotBlank() && target.createdAt > 0L) target.createdAt else now
            )
            docRef.set(toSave).await()
            saveAuditLog(
                action = if (item.itemId.isBlank() && duplicate == null) "add_shopping_item" else "update_shopping_item",
                entityType = "shopping_item",
                entityId = docRef.id,
                entityName = toSave.nombre,
                familyId = toSave.familyId,
                beforeState = if (item.itemId.isNotBlank()) "cantidad=${target.cantidad}" else "",
                afterState = "cantidad=${toSave.cantidad}",
                details = if (item.itemId.isBlank() && duplicate == null) {
                    "Agregó producto «${toSave.nombre}» (${toSave.cantidad} ${toSave.purchaseUnit}) a la lista de compras."
                } else {
                    "Actualizó producto «${toSave.nombre}» en la lista de compras (cantidad=${toSave.cantidad})."
                }
            )
            Result.success(docRef.id)
        } catch (e: Exception) {
            logFirestoreError("shopping_list", "saveShoppingListItem", e, "itemId=${item.itemId} familyId=${item.familyId}")
            val msg = when {
                e is com.google.firebase.firestore.FirebaseFirestoreException &&
                    e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "No tienes permisos para guardar este artículo en la lista de compras. Verifica tu membresía o permisos familiares."
                e.message?.contains("PERMISSION_DENIED", true) == true ->
                    "No tienes permisos para modificar esta lista de compras."
                else -> describeFirestoreError(e, "guardar el artículo en la lista de compras")
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun addInventoryItemToShoppingList(
        option: com.feliz.medfamilia.data.model.InventoryMedicationOption,
        familyId: String,
        quantityPurchaseUnits: Double? = null
    ): Result<String> {
        val validatedScope = com.feliz.medfamilia.util.ShoppingScopePolicy.validateAddOptionScope(
            optionFamilyId = option.familyId,
            requestedFamilyId = familyId
        ).getOrElse { return Result.failure(it) }
        val qty = quantityPurchaseUnits ?: option.suggestedPurchaseQuantity
        return saveShoppingListItem(
            com.feliz.medfamilia.data.model.ShoppingListItem(
                familyId = validatedScope,
                linkedMedicationId = option.medicationId,
                linkedSourceType = option.sourceType,
                linkedTreatmentId = option.treatmentId,
                medicationTipo = option.tipo,
                nombre = option.nombre,
                marcaComercial = option.marcaComercial,
                descripcion = option.descripcion,
                cantidad = qty,
                purchaseUnit = option.purchaseUnit,
                inventoryUnit = option.inventoryUnit,
                unitsPerPurchase = option.unitsPerPurchase
            ),
            mergeIfDuplicate = true
        )
    }

    suspend fun deleteShoppingListItem(itemId: String): Result<Unit> {
        val currentUid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        var famId = ""
        return try {
            val existingDoc = db.collection("shopping_list").document(itemId).get().await()
            val name = existingDoc.getString("nombre") ?: ""
            famId = existingDoc.getString("familyId") ?: ""
            val ownerUid = existingDoc.getString("userId") ?: ""
            if (famId.isBlank()) {
                if (ownerUid.isNotBlank() && ownerUid != currentUid) {
                    return Result.failure(SecurityException("No puedes eliminar un elemento personal de otro usuario."))
                }
            } else {
                requireFamilyPermission(famId, "eliminar productos de la lista de compras") { p ->
                    p.shopDeleteItem || p.shopDeleteList
                }
            }
            db.collection("shopping_list").document(itemId).delete().await()
            saveAuditLog(
                action = "delete", entityType = "shopping_item", entityId = itemId,
                entityName = name, familyId = famId,
                details = "Producto eliminado de la lista de compra; inventario no modificado."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logFirestoreError("shopping_list", "deleteShoppingListItem", e, "itemId=$itemId familyId=$famId")
            val msg = if (e is com.google.firebase.firestore.FirebaseFirestoreException && e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "No tienes permisos para eliminar este elemento"
            } else {
                describeFirestoreError(e, "eliminar el elemento")
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }
    suspend fun toggleShoppingItemPurchased(
        item: com.feliz.medfamilia.data.model.ShoppingListItem,
        purchased: Boolean
    ): Result<Unit> {
        getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            if (item.familyId.isNotBlank()) {
                requireFamilyPermission(item.familyId, "actualizar el estado de compra en la lista") { p ->
                    p.shopMarkPurchased
                }
            }
            if (item.stockConfirmado && !purchased) {
                return Result.failure(IllegalStateException("La recepción ya fue confirmada en inventario y no puede revertirse aquí"))
            }
            val now = System.currentTimeMillis()
            val updateMap = mutableMapOf<String, Any>(
                "comprado" to purchased,
                "updatedAt" to now
            )
            updateMap.putAll(legacyShoppingCleanupFields())
            db.collection("shopping_list").document(item.itemId)
                .update(updateMap)
                .await()
            saveAuditLog(
                action = "toggle_shopping_item_purchased",
                entityType = "shopping_item",
                entityId = item.itemId,
                entityName = item.nombre,
                familyId = item.familyId,
                beforeState = if (item.comprado) "comprado" else "pendiente",
                afterState = if (purchased) "comprado" else "pendiente",
                details = "Marcó «${item.nombre}» como ${if (purchased) "comprado" else "pendiente"} en la lista de compras."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logFirestoreError("shopping_list", "toggleShoppingItemPurchased", e, "itemId=${item.itemId} familyId=${item.familyId}")
            val msg = if (e is com.google.firebase.firestore.FirebaseFirestoreException &&
                e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                "No tienes permisos para actualizar el estado de compra de este producto."
            } else {
                describeFirestoreError(e, "actualizar el estado")
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun confirmShoppingItemReceived(
        item: com.feliz.medfamilia.data.model.ShoppingListItem,
        responsibleUserName: String = "",
        receivedPurchaseQty: Double? = null
    ): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            if (item.familyId.isNotBlank()) {
                requireFamilyPermission(item.familyId, "marcar productos como comprados y confirmar recepción") { p ->
                    p.shopMarkPurchased
                }
            }
            val shopRef = db.collection("shopping_list").document(item.itemId)
            val now = System.currentTimeMillis()
            val fecha = java.time.LocalDate.now().toString()
            val hora = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
            val actorName = UserDisplayNameResolver.resolveDisplayName(
                responsibleUserName.ifBlank { runCatching { getUserName(uid) }.getOrNull().orEmpty() },
                uid
            )

            var prevComprado = item.comprado
            var finalFullyReceived = false
            var finalToReceivePurchaseQty = 0.0
            var finalPurchaseUnit = item.purchaseUnit
            var finalNombre = item.nombre
            var finalFamilyId = item.familyId

            db.runTransaction { transaction ->
                val shopSnap = transaction.get(shopRef)
                if (!shopSnap.exists()) {
                    throw IllegalStateException("El artículo ya no existe en la lista de compras.")
                }
                val freshFamilyId = shopSnap.getString("familyId").orEmpty()
                if (freshFamilyId != item.familyId) {
                    throw SecurityException("El artículo pertenece a otro espacio (personal/familiar).")
                }
                val freshCantidad = shopSnap.getDouble("cantidad") ?: 0.0
                val freshAlreadyInv = shopSnap.getDouble("quantityToReceiveInventoryUnits") ?: 0.0
                val freshUnitsPerPurchase = shopSnap.getDouble("unitsPerPurchase") ?: 1.0
                val freshTipo = shopSnap.getString("medicationTipo").orEmpty().ifBlank { "pastilla" }
                val freshInvUnit = shopSnap.getString("inventoryUnit").orEmpty().ifBlank { item.inventoryUnit }
                val freshPurchUnit = shopSnap.getString("purchaseUnit").orEmpty().ifBlank { item.purchaseUnit }
                val freshStockConfirmado = shopSnap.getBoolean("stockConfirmado") == true
                val freshComprado = shopSnap.getBoolean("comprado") == true
                val freshLinkedMedId = shopSnap.getString("linkedMedicationId").orEmpty()
                val freshLinkedSourceType = shopSnap.getString("linkedSourceType").orEmpty()
                val freshLinkedTreatmentId = shopSnap.getString("linkedTreatmentId").orEmpty()
                val freshNombre = shopSnap.getString("nombre").orEmpty().ifBlank { item.nombre }

                val calc = com.feliz.medfamilia.util.ShoppingReceiptPolicy.compute(
                    snapshot = com.feliz.medfamilia.util.ShoppingReceiptPolicy.Snapshot(
                        cantidad = freshCantidad,
                        quantityToReceiveInventoryUnits = freshAlreadyInv,
                        unitsPerPurchase = freshUnitsPerPurchase,
                        medicationTipo = freshTipo,
                        stockConfirmado = freshStockConfirmado,
                        comprado = freshComprado
                    ),
                    requestedPurchaseQty = receivedPurchaseQty
                ).getOrThrow()

                val isTreatmentMed = freshLinkedMedId.isNotBlank() && freshLinkedSourceType == "TREATMENT_MEDICATION"
                val isStandaloneMed = freshLinkedMedId.isNotBlank() && freshLinkedSourceType == "MEDICATION"
                val tmRef = if (isTreatmentMed) db.collection("treatment_medications").document(freshLinkedMedId) else null
                val tmSnap = if (tmRef != null) transaction.get(tmRef) else null
                if (isTreatmentMed && (tmSnap == null || !tmSnap.exists())) {
                    throw IllegalStateException("El medicamento vinculado ya no existe en el tratamiento.")
                }
                val linkedInvId = tmSnap?.getString("inventoryItemId").orEmpty().trim()
                val useCentralized = isStandaloneMed || linkedInvId.isNotBlank()
                val targetMedId = if (linkedInvId.isNotBlank()) linkedInvId else freshLinkedMedId
                val medRef = when {
                    useCentralized && targetMedId.isNotBlank() -> db.collection("medications").document(targetMedId)
                    isTreatmentMed -> tmRef
                    else -> null
                }
                val medSnap = when {
                    medRef == null -> null
                    useCentralized -> transaction.get(medRef)
                    else -> tmSnap
                }
                if (medRef != null) {
                    if (medSnap == null || !medSnap.exists()) {
                        throw IllegalStateException(
                            if (useCentralized) "El medicamento vinculado ya no existe en el inventario."
                            else "El medicamento vinculado ya no existe en el tratamiento."
                        )
                    }
                    val medFamId = medSnap.getString("familyId").orEmpty()
                    if (medFamId != freshFamilyId) {
                        throw SecurityException("El medicamento vinculado pertenece a otro espacio (personal/familiar).")
                    }
                }

                // All reads finished; perform atomic writes.
                if (medRef != null && medSnap != null) {
                    val prevStock = if (useCentralized) medSnap.getDouble("stockCantidad") ?: 0.0
                    else medSnap.getDouble("stockActual") ?: 0.0
                    val newStock = prevStock + calc.inventoryUnitsToAdd
                    if (useCentralized) {
                        transaction.update(
                            medRef,
                            mapOf(
                                "stockCantidad" to newStock,
                                "stockDisponible" to (newStock > 0.0),
                                "updatedAt" to now
                            )
                        )
                    } else {
                        transaction.update(medRef, "stockActual", newStock)
                    }
                    val movId = UUID.randomUUID().toString()
                    val movRef = db.collection("stock_movements").document(movId)
                    transaction.set(
                        movRef,
                        com.feliz.medfamilia.data.model.StockMovement(
                            movementId = movId,
                            familyId = freshFamilyId,
                            treatmentId = if (isTreatmentMed) freshLinkedTreatmentId else "",
                            medicationId = targetMedId,
                            medicationName = freshNombre,
                            fecha = fecha,
                            hora = hora,
                            accion = "reposicion",
                            cantidadModificada = calc.inventoryUnitsToAdd,
                            usuarioResponsable = actorName,
                            estadoAnterior = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(prevStock),
                            estadoNuevo = com.feliz.medfamilia.util.StockMovementPolicy.formatNumber(newStock),
                            userId = uid,
                            tipoMovimiento = "ENTRADA",
                            observaciones = "Reposición desde compra (+${trimQty(calc.inventoryUnitsToAdd)} $freshInvUnit)",
                            timestampMillis = now,
                            itemType = "MEDICATION",
                            unit = freshInvUnit,
                            stockBefore = prevStock,
                            stockAfter = newStock
                        )
                    )
                }

                val shopUpdates = mutableMapOf<String, Any>(
                    "comprado" to calc.fullyReceived,
                    "stockConfirmado" to calc.fullyReceived,
                    "quantityToReceiveInventoryUnits" to calc.totalReceivedInventoryUnits,
                    "updatedAt" to now
                )
                shopUpdates.putAll(legacyShoppingCleanupFields())
                transaction.update(shopRef, shopUpdates)

                prevComprado = freshComprado
                finalFullyReceived = calc.fullyReceived
                finalToReceivePurchaseQty = calc.toReceivePurchaseQty
                finalPurchaseUnit = freshPurchUnit
                finalNombre = freshNombre
                finalFamilyId = freshFamilyId
            }.await()

            saveAuditLog(
                action = "confirm_shopping_purchase",
                entityType = "shopping_item",
                entityId = item.itemId,
                entityName = finalNombre,
                familyId = finalFamilyId,
                beforeState = "comprado=$prevComprado",
                afterState = "comprado=$finalFullyReceived; stockConfirmado=$finalFullyReceived",
                details = "Confirmó compra/recepción de «$finalNombre» (+${trimQty(finalToReceivePurchaseQty)} $finalPurchaseUnit)."
            )
            Result.success(Unit)
        } catch (e: Exception) {
            logFirestoreError("shopping_list", "confirmShoppingItemReceived", e, "itemId=${item.itemId} familyId=${item.familyId}")
            val msg = if (e is com.google.firebase.firestore.FirebaseFirestoreException && e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED)
                "No tienes permisos para confirmar la recepción en esta lista de compras." else describeFirestoreError(e, "confirmar la recepción")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private fun trimQty(value: Double): String {
        return if (kotlin.math.abs(value - kotlin.math.round(value)) < 0.0001) kotlin.math.round(value).toLong().toString()
        else String.format(java.util.Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
    }

    // --- Directorio de profesionales, farmacias y centros de salud ---

    suspend fun getDirectoryCatalogs(): com.feliz.medfamilia.data.model.DirectoryCatalogs {
        return try {
            val uid = getCurrentUserId() ?: "default"
            val snap = db.collection("directory_catalogs").document(uid).get().await()
            val d = com.feliz.medfamilia.data.model.DefaultDirectoryCatalogs
            if (!snap.exists()) return com.feliz.medfamilia.data.model.DirectoryCatalogs(d.specialties, d.facilityTypes, d.facilityNatures, d.phoneLabels)
            fun list(key: String, fallback: List<String>): List<String> {
                val raw = (snap.get(key) as? List<*>)?.mapNotNull { it?.toString()?.trim() }?.filter { it.isNotBlank() }.orEmpty()
                return if (raw.isEmpty()) fallback else (raw + fallback.filter { fb -> raw.none { it.equals(fb, true) } })
            }
            com.feliz.medfamilia.data.model.DirectoryCatalogs(
                specialties = list("specialties", d.specialties),
                facilityTypes = list("facilityTypes", d.facilityTypes),
                facilityNatures = list("facilityNatures", d.facilityNatures),
                phoneLabels = list("phoneLabels", d.phoneLabels)
            )
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getDirectoryCatalogs failed", e)
            val d = com.feliz.medfamilia.data.model.DefaultDirectoryCatalogs
            com.feliz.medfamilia.data.model.DirectoryCatalogs(d.specialties, d.facilityTypes, d.facilityNatures, d.phoneLabels)
        }
    }

    suspend fun saveDirectoryCatalogs(catalogs: com.feliz.medfamilia.data.model.DirectoryCatalogs): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return runCatching {
            db.collection("directory_catalogs").document(uid).set(catalogs).await(); Unit
        }.onFailure { Log.e("FirebaseRepo", "saveDirectoryCatalogs failed", it) }
    }

    suspend fun getDoctors(limit: Long = 300): List<com.feliz.medfamilia.data.model.DoctorContact> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = runCatching {
                db.collection("directory_doctors").whereEqualTo("userId", uid).orderBy("fullName").limit(limit).get().await()
            }.getOrElse {
                db.collection("directory_doctors").whereEqualTo("userId", uid).limit(limit).get().await()
            }
            snap.documents.mapNotNull { it.toObject(com.feliz.medfamilia.data.model.DoctorContact::class.java)?.copy(doctorId = it.id) }
                .sortedWith(compareByDescending<com.feliz.medfamilia.data.model.DoctorContact> { it.isFavorite }.thenBy { it.fullName.lowercase() })
        } catch (e: Exception) { Log.e("FirebaseRepo", "getDoctors failed", e); emptyList() }
    }

    suspend fun saveDoctor(item: com.feliz.medfamilia.data.model.DoctorContact): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val clean = com.feliz.medfamilia.util.DirectoryValidators.sanitizeDoctor(item)
        val err = com.feliz.medfamilia.util.DirectoryValidators.validateDoctor(clean)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        return try {
            val existing = getDoctors().filter { it.doctorId != item.doctorId }
            val dup = existing.firstOrNull { it.primaryPhoneNormalized == clean.primaryPhoneNormalized && it.fullName.equals(clean.fullName, true) }
            if (dup != null) return Result.failure(IllegalArgumentException("Ya existe un médico con el mismo nombre y teléfono"))
            val ref = if (item.doctorId.isNotBlank()) db.collection("directory_doctors").document(item.doctorId) else db.collection("directory_doctors").document()
            val now = System.currentTimeMillis()
            val toSave = clean.copy(doctorId = ref.id, userId = uid, updatedAt = now, createdAt = if (item.doctorId.isBlank()) now else item.createdAt,
                workplaceFacilityIds = clean.workplaces.map { it.facilityId }.filter { it.isNotBlank() }.distinct())
            ref.set(toSave).await(); Result.success(ref.id)
        } catch (e: Exception) { Log.e("FirebaseRepo", "saveDoctor failed", e); Result.failure(e) }
    }

    suspend fun deleteDoctor(id: String): Result<Unit> = runCatching {
        val name = runCatching { db.collection("directory_doctors").document(id).get().await().getString("fullName") ?: "" }.getOrDefault("")
        db.collection("directory_doctors").document(id).delete().await()
        saveAuditLog(
            action = "delete", entityType = "directory_doctor", entityId = id,
            entityName = name,
            details = "Médico eliminado del directorio. Consultas e historiales asociados conservados."
        )
        Unit
    }.onFailure { Log.e("FirebaseRepo", "deleteDoctor failed", it) }
    suspend fun toggleDoctorFavorite(id: String, value: Boolean): Boolean =
        runCatching { db.collection("directory_doctors").document(id).update(mapOf("isFavorite" to value, "updatedAt" to System.currentTimeMillis())).await() }.isSuccess

    suspend fun getPharmacies(limit: Long = 300): List<com.feliz.medfamilia.data.model.PharmacyContact> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = runCatching {
                db.collection("directory_pharmacies").whereEqualTo("userId", uid).orderBy("commercialName").limit(limit).get().await()
            }.getOrElse {
                db.collection("directory_pharmacies").whereEqualTo("userId", uid).limit(limit).get().await()
            }
            snap.documents.mapNotNull { it.toObject(com.feliz.medfamilia.data.model.PharmacyContact::class.java)?.copy(pharmacyId = it.id) }
                .sortedWith(compareByDescending<com.feliz.medfamilia.data.model.PharmacyContact> { it.isFavorite }.thenBy { it.commercialName.lowercase() })
        } catch (e: Exception) { Log.e("FirebaseRepo", "getPharmacies failed", e); emptyList() }
    }

    suspend fun savePharmacy(item: com.feliz.medfamilia.data.model.PharmacyContact): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val clean = com.feliz.medfamilia.util.DirectoryValidators.sanitizePharmacy(item)
        val err = com.feliz.medfamilia.util.DirectoryValidators.validatePharmacy(clean)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        return try {
            val existing = getPharmacies().filter { it.pharmacyId != item.pharmacyId }
            val dup = existing.firstOrNull { it.primaryPhoneNormalized == clean.primaryPhoneNormalized && it.commercialName.equals(clean.commercialName, true) && it.address.equals(clean.address, true) }
            if (dup != null) return Result.failure(IllegalArgumentException("Ya existe una farmacia con el mismo nombre, teléfono y dirección"))
            val ref = if (item.pharmacyId.isNotBlank()) db.collection("directory_pharmacies").document(item.pharmacyId) else db.collection("directory_pharmacies").document()
            val now = System.currentTimeMillis()
            val toSave = clean.copy(pharmacyId = ref.id, userId = uid, updatedAt = now, createdAt = if (item.pharmacyId.isBlank()) now else item.createdAt)
            ref.set(toSave).await(); Result.success(ref.id)
        } catch (e: Exception) { Log.e("FirebaseRepo", "savePharmacy failed", e); Result.failure(e) }
    }

    suspend fun deletePharmacy(id: String): Result<Unit> = runCatching {
        val name = runCatching { db.collection("directory_pharmacies").document(id).get().await().getString("commercialName") ?: "" }.getOrDefault("")
        db.collection("directory_pharmacies").document(id).delete().await()
        saveAuditLog(
            action = "delete", entityType = "directory_pharmacy", entityId = id,
            entityName = name,
            details = "Farmacia eliminada del directorio."
        )
        Unit
    }.onFailure { Log.e("FirebaseRepo", "deletePharmacy failed", it) }
    suspend fun togglePharmacyFavorite(id: String, value: Boolean): Boolean =
        runCatching { db.collection("directory_pharmacies").document(id).update(mapOf("isFavorite" to value, "updatedAt" to System.currentTimeMillis())).await() }.isSuccess

    suspend fun getFacilities(limit: Long = 300): List<com.feliz.medfamilia.data.model.HealthFacilityContact> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = runCatching {
                db.collection("directory_facilities").whereEqualTo("userId", uid).orderBy("name").limit(limit).get().await()
            }.getOrElse {
                db.collection("directory_facilities").whereEqualTo("userId", uid).limit(limit).get().await()
            }
            snap.documents.mapNotNull { it.toObject(com.feliz.medfamilia.data.model.HealthFacilityContact::class.java)?.copy(facilityId = it.id) }
                .sortedWith(compareByDescending<com.feliz.medfamilia.data.model.HealthFacilityContact> { it.isFavorite }.thenBy { it.name.lowercase() })
        } catch (e: Exception) { Log.e("FirebaseRepo", "getFacilities failed", e); emptyList() }
    }

    suspend fun saveFacility(item: com.feliz.medfamilia.data.model.HealthFacilityContact): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        val clean = com.feliz.medfamilia.util.DirectoryValidators.sanitizeFacility(item)
        val err = com.feliz.medfamilia.util.DirectoryValidators.validateFacility(clean)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        return try {
            val existing = getFacilities().filter { it.facilityId != item.facilityId }
            val dup = existing.firstOrNull { it.primaryPhoneNormalized == clean.primaryPhoneNormalized && it.name.equals(clean.name, true) && it.address.equals(clean.address, true) }
            if (dup != null) return Result.failure(IllegalArgumentException("Ya existe un establecimiento con el mismo nombre, teléfono y dirección"))
            val ref = if (item.facilityId.isNotBlank()) db.collection("directory_facilities").document(item.facilityId) else db.collection("directory_facilities").document()
            val now = System.currentTimeMillis()
            val toSave = clean.copy(facilityId = ref.id, userId = uid, updatedAt = now, createdAt = if (item.facilityId.isBlank()) now else item.createdAt)
            ref.set(toSave).await(); Result.success(ref.id)
        } catch (e: Exception) { Log.e("FirebaseRepo", "saveFacility failed", e); Result.failure(e) }
    }

    suspend fun deleteFacility(id: String): Result<Unit> = runCatching {
        val name = runCatching { db.collection("directory_facilities").document(id).get().await().getString("name") ?: "" }.getOrDefault("")
        db.collection("directory_facilities").document(id).delete().await()
        saveAuditLog(
            action = "delete", entityType = "directory_facility", entityId = id,
            entityName = name,
            details = "Establecimiento eliminado del directorio. Consultas e historiales asociados conservados."
        )
        Unit
    }.onFailure { Log.e("FirebaseRepo", "deleteFacility failed", it) }
    suspend fun toggleFacilityFavorite(id: String, value: Boolean): Boolean =
        runCatching { db.collection("directory_facilities").document(id).update(mapOf("isFavorite" to value, "updatedAt" to System.currentTimeMillis())).await() }.isSuccess

    // --- Primer y Último Acceso + Privacidad de Perfil Familiar ---

    suspend fun recordUserAccessOnLogin(uid: String) {
        if (uid.isBlank()) return
        try {
            val userRef = db.collection("users").document(uid)
            val now = System.currentTimeMillis()
            db.runTransaction { transaction ->
                val snap = transaction.get(userRef)
                val existingFirst = snap.getLong("firstAccessAt") ?: 0L
                val existingCreated = snap.getLong("createdAt") ?: 0L
                val updates = mutableMapOf<String, Any>("lastAccessAt" to now)
                if (existingFirst <= 0L) {
                    updates["firstAccessAt"] = now
                }
                if (existingCreated <= 0L) {
                    updates["createdAt"] = now
                }
                transaction.set(userRef, updates, com.google.firebase.firestore.SetOptions.merge())
            }.await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "recordUserAccessOnLogin failed", e)
        }
    }

    suspend fun updateUserProfilePrivacy(isPublic: Boolean, bio: String): Result<Unit> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val cleanBio = bio.trim().take(300)
            db.collection("users").document(uid)
                .set(
                    mapOf(
                        "profilePublic" to isPublic,
                        "bio" to cleanBio
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updateUserProfilePrivacy failed", e)
            Result.failure(e)
        }
    }

    suspend fun getVisibleFamilyMemberProfile(
        targetUid: String,
        familyId: String
    ): com.feliz.medfamilia.data.model.FamilyMemberProfileView? {
        val callerUid = getCurrentUserId() ?: return null
        if (familyId.isBlank() || targetUid.isBlank()) return null
        return try {
            val callerMember = db.collection("families").document(familyId)
                .collection("members").document(callerUid).get().await()
            val targetMember = db.collection("families").document(familyId)
                .collection("members").document(targetUid).get().await()
            if (!callerMember.exists() || !targetMember.exists()) return null

            val targetUser = getUser(targetUid) ?: return null
            val familyName = getFamily(familyId)?.name.orEmpty()
            val joinedAt = targetMember.getLong("joinedAt") ?: 0L
            val role = targetMember.getString("role") ?: "cuidador"

            if (targetUser.profilePublic || callerUid == targetUid) {
                com.feliz.medfamilia.data.model.FamilyMemberProfileView(
                    uid = targetUid,
                    displayName = targetUser.nombre.ifBlank { "Integrante" },
                    username = targetUser.username,
                    bio = targetUser.bio,
                    familyName = familyName,
                    role = role,
                    joinedAt = joinedAt,
                    isPublic = targetUser.profilePublic,
                    userForAvatar = targetUser
                )
            } else {
                com.feliz.medfamilia.data.model.FamilyMemberProfileView(
                    uid = targetUid,
                    displayName = targetUser.nombre.ifBlank { "Integrante" },
                    username = "",
                    bio = "",
                    familyName = familyName,
                    role = role,
                    joinedAt = 0L,
                    isPublic = false,
                    userForAvatar = null
                )
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getVisibleFamilyMemberProfile failed", e)
            null
        }
    }

    // ─── PROGRESO Y COMPLETADO AUTOMÁTICO DE TRATAMIENTOS ─────────────

    data class TreatmentCompletionResult(
        val treatment: Treatment,
        val progress: com.feliz.medfamilia.util.TreatmentProgress
    )

    private class AlreadyCompletedSentinel : Exception()

    suspend fun getAllTreatmentLogs(
        treatmentId: String,
        familyId: String = ""
    ): List<MedicationLog> {
        return try {
            val uid = getCurrentUserId() ?: return emptyList()
            var query = db.collection("medication_log")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", familyId)
            if (familyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)
            }
            val logs = query.get().await().toObjects(MedicationLog::class.java)
            backfillLogSnapshots(logs)
            logs.sortedBy { "${it.fecha} ${it.horaProgramada}" }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllTreatmentLogs failed for $treatmentId", e)
            emptyList()
        }
    }

    data class TreatmentsDashboardMetrics(
        val progressMap: Map<String, com.feliz.medfamilia.util.TreatmentProgress> = emptyMap(),
        val complianceInputs: List<com.feliz.medfamilia.util.TreatmentComplianceInput> = emptyList(),
        val complianceSummary: com.feliz.medfamilia.util.TreatmentComplianceSummary = com.feliz.medfamilia.util.TreatmentComplianceSummary()
    )

    suspend fun loadTreatmentComplianceInput(
        treatment: Treatment,
        preloadedLogs: List<MedicationLog>? = null
    ): com.feliz.medfamilia.util.TreatmentComplianceInput = coroutineScope {
        val medsDeferred = async { getTreatmentMedicationsIncludingArchived(treatment.treatmentId, treatment.familyId) }
        val plansDeferred = async {
            getAdministrationPlans(
                treatmentId = treatment.treatmentId,
                treatmentFamilyId = treatment.familyId
            ).groupBy { it.medicationId }
        }
        val logsDeferred = async {
            preloadedLogs ?: getAllTreatmentLogs(treatment.treatmentId, treatment.familyId)
        }
        val adminLogsDeferred = async {
            getAdministrationLogs(
                treatmentId = treatment.treatmentId,
                treatmentFamilyId = treatment.familyId
            )
        }
        val allMedications = medsDeferred.await()
        val logs = logsDeferred.await()
        val allMedIds = (allMedications.map { it.medicationId } + logs.map { it.medicationId })
            .filter { it.isNotBlank() }.distinct()
        val schedulesMap = if (allMedIds.isNotEmpty()) {
            getSchedulesForMedications(allMedIds, familyId = treatment.familyId)
        } else emptyMap()

        com.feliz.medfamilia.util.TreatmentComplianceInput(
            treatment = treatment,
            medications = allMedications,
            schedulesByMedication = schedulesMap,
            plansByMedication = plansDeferred.await(),
            logs = logs,
            adminLogs = adminLogsDeferred.await()
        )
    }

    suspend fun loadTreatmentsProgressAndCompliance(
        treatments: List<Treatment>
    ): TreatmentsDashboardMetrics {
        if (treatments.isEmpty()) {
            return TreatmentsDashboardMetrics(
                progressMap = emptyMap(),
                complianceInputs = emptyList(),
                complianceSummary = com.feliz.medfamilia.util.TreatmentComplianceSummary()
            )
        }
        return coroutineScope {
            val evaluated = treatments.map { treatment ->
                async {
                    val input = runCatching { loadTreatmentComplianceInput(treatment) }.getOrElse {
                        com.feliz.medfamilia.util.TreatmentComplianceInput(treatment = treatment)
                    }
                    val progress = com.feliz.medfamilia.util.TreatmentProgressCalculator.calculate(
                        treatment = input.treatment,
                        medications = input.medications,
                        schedulesByMedication = input.schedulesByMedication,
                        plansByMedication = input.plansByMedication,
                        logs = input.logs,
                        adminLogs = input.adminLogs
                    )
                    Triple(treatment.treatmentId, progress, input)
                }
            }.awaitAll()

            val progressMap = evaluated.associate { it.first to it.second }
            val inputs = evaluated.map { it.third }
            val summary = com.feliz.medfamilia.util.TreatmentProgressCalculator.calculateCompliance(inputs)
            TreatmentsDashboardMetrics(
                progressMap = progressMap,
                complianceInputs = inputs,
                complianceSummary = summary
            )
        }
    }

    suspend fun computeTreatmentProgress(
        treatment: Treatment,
        preloadedLogs: List<MedicationLog>? = null
    ): Pair<com.feliz.medfamilia.util.TreatmentProgress, List<MedicationLog>> {
        val input = loadTreatmentComplianceInput(treatment, preloadedLogs)
        val progress = com.feliz.medfamilia.util.TreatmentProgressCalculator.calculate(
            treatment = input.treatment,
            medications = input.medications,
            schedulesByMedication = input.schedulesByMedication,
            plansByMedication = input.plansByMedication,
            logs = input.logs,
            adminLogs = input.adminLogs
        )
        return progress to input.logs
    }

    suspend fun getTreatmentsProgress(
        treatments: List<Treatment>
    ): Map<String, com.feliz.medfamilia.util.TreatmentProgress> {
        return loadTreatmentsProgressAndCompliance(treatments).progressMap
    }

    suspend fun checkAndCompleteTreatment(treatmentId: String): TreatmentCompletionResult? {
        if (treatmentId.isBlank()) return null
        val uid = getCurrentUserId() ?: return null
        val treatment = getTreatment(treatmentId) ?: return null
        if (!treatment.estado.equals("Activo", ignoreCase = true) || treatment.completionRecorded) {
            return null
        }

        val (progress, _) = computeTreatmentProgress(treatment)
        if (!progress.hasReached100Percent) {
            return null
        }

        val nowMillis = System.currentTimeMillis()
        val nowDate = DateTimeUtils.getTodayString()
        val nowTime = java.time.LocalTime.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
        val actorName = getUserName(uid).ifBlank { "Usuario" }
        val completionDateParsed = TreatmentTimeCalculator.parseDate(nowDate) ?: java.time.LocalDate.now()
        val durationText = com.feliz.medfamilia.util.TreatmentProgressCalculator
            .formatInclusiveDuration(treatment, completionDateParsed)
            .ifBlank { progress.durationText.ifBlank { "1 día" } }
        val resolvedFechaFin = treatment.fechaFin.ifBlank { nowDate }
        val completionReason = "Completado automáticamente al alcanzar el 100 % de las sesiones programadas"

        val updatedTreatment = try {
            val treatmentRef = db.collection("treatments").document(treatmentId)
            db.runTransaction { transaction ->
                val snap = transaction.get(treatmentRef)
                val current = snap.toObject(Treatment::class.java)
                    ?: throw IllegalStateException("Tratamiento no encontrado")
                if (!current.estado.equals("Activo", ignoreCase = true) || current.completionRecorded) {
                    throw AlreadyCompletedSentinel()
                }
                val effectiveFechaFin = current.fechaFin.ifBlank { nowDate }
                transaction.update(
                    treatmentRef,
                    mapOf(
                        "estado" to "Completado",
                        "fechaFin" to effectiveFechaFin,
                        "finalizedAt" to nowDate,
                        "finalizedBy" to uid,
                        "finalizationReason" to completionReason,
                        "completedAt" to nowMillis,
                        "completedDate" to nowDate,
                        "completedTime" to nowTime,
                        "completedByUid" to uid,
                        "completedByName" to actorName,
                        "completionTotalSessions" to progress.totalSessions,
                        "completionCompletedSessions" to progress.completedSessions,
                        "completionPercentage" to 100,
                        "completionDurationText" to durationText,
                        "completionRecorded" to true
                    )
                )
                current.copy(
                    estado = "Completado",
                    fechaFin = effectiveFechaFin,
                    finalizedAt = nowDate,
                    finalizedBy = uid,
                    finalizationReason = completionReason,
                    completedAt = nowMillis,
                    completedDate = nowDate,
                    completedTime = nowTime,
                    completedByUid = uid,
                    completedByName = actorName,
                    completionTotalSessions = progress.totalSessions,
                    completionCompletedSessions = progress.completedSessions,
                    completionPercentage = 100,
                    completionDurationText = durationText,
                    completionRecorded = true
                )
            }.await()
        } catch (_: AlreadyCompletedSentinel) {
            return null
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "checkAndCompleteTreatment transaction failed", e)
            return null
        }

        // Actualizar el expediente permanente del paciente cuando existe patientId asociado.
        if (updatedTreatment.patientId.isNotBlank()) {
            updatePatientExpedienteOnCompletion(updatedTreatment)
        }

        saveAuditLog(
            action = "complete_treatment",
            entityType = "treatment",
            entityId = treatmentId,
            entityName = updatedTreatment.nombre,
            familyId = updatedTreatment.familyId,
            reason = completionReason,
            beforeState = "estado=Activo",
            afterState = "estado=Completado; fecha=$nowDate; hora=$nowTime; sesiones=${progress.completedSessions}/${progress.totalSessions}",
            details = "¡Tratamiento completado al 100 %! (${progress.completedSessions}/${progress.totalSessions} sesiones). Duración: $durationText."
        )

        val completionMsg = "¡Tratamiento completado! ${updatedTreatment.nombre} de ${updatedTreatment.patientName.ifBlank { "Paciente" }} alcanzó el 100 % (${progress.completedSessions}/${progress.totalSessions} sesiones)."
        if (updatedTreatment.familyId.isNotBlank()) {
            notifyFamilyMembers(
                familyId = updatedTreatment.familyId,
                message = completionMsg,
                type = "treatment_completed",
                targetRoute = "treatment_detail/$treatmentId",
                treatmentId = treatmentId,
                excludeUid = ""
            )
        } else {
            runCatching {
                saveNotification(
                    com.feliz.medfamilia.data.model.AppNotification(
                        id = java.util.UUID.randomUUID().toString(),
                        userId = uid,
                        familyId = "",
                        treatmentId = treatmentId,
                        patientId = updatedTreatment.patientId,
                        type = "treatment_completed",
                        targetRoute = "treatment_detail/$treatmentId",
                        mensaje = completionMsg,
                        fecha = nowDate,
                        hora = nowTime.take(5),
                        leido = false,
                        createdAt = nowMillis
                    )
                )
            }
        }

        val completedProgress = progress.copy(
            percentage = 100,
            pendingSessions = 0,
            omittedSessions = 0,
            hasReached100Percent = false,
            isAlreadyCompleted = true,
            expectedEndDate = resolvedFechaFin,
            durationText = durationText
        )
        return TreatmentCompletionResult(updatedTreatment, completedProgress)
    }

    private suspend fun updatePatientExpedienteOnCompletion(treatment: Treatment) {
        if (treatment.patientId.isBlank()) return
        try {
            val patientRef = db.collection("patients").document(treatment.patientId)
            val record = com.feliz.medfamilia.data.model.CompletedTreatmentRecord(
                treatmentId = treatment.treatmentId,
                treatmentName = treatment.nombre,
                treatmentType = treatment.tipoTratamiento,
                description = treatment.notas,
                startDate = treatment.fechaInicio,
                completedDate = treatment.completedDate,
                completedTime = treatment.completedTime,
                completedAt = treatment.completedAt,
                durationText = treatment.completionDurationText,
                totalSessions = treatment.completionTotalSessions,
                completedSessions = treatment.completionCompletedSessions,
                completionPercentage = 100,
                responsibleProfessional = treatment.responsibleProfessional,
                completedByUid = treatment.completedByUid,
                completedByName = treatment.completedByName
            )
            db.runTransaction { transaction ->
                val snap = transaction.get(patientRef)
                val patient = snap.toObject(com.feliz.medfamilia.data.model.Patient::class.java)
                    ?: return@runTransaction null
                if (patient.completedTreatments.any { it.treatmentId == treatment.treatmentId }) {
                    return@runTransaction null
                }
                val updatedList = patient.completedTreatments + record
                transaction.update(
                    patientRef,
                    mapOf(
                        "completedTreatments" to updatedList,
                        "updatedAt" to treatment.completedAt
                    )
                )
                true
            }.await()
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "updatePatientExpedienteOnCompletion failed for patient=${treatment.patientId}", e)
        }
    }

    suspend fun getAllTreatmentsIncludingCompletedForPatient(
        patientId: String,
        patientName: String = ""
    ): List<Treatment> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val primaryFamilyId = getUserFamilyId()
            val permsMap = runCatching { getAllMyFamilyPermissions() }.getOrDefault(emptyMap())
            val allFamilyIds = (permsMap.keys + listOfNotNull(primaryFamilyId.takeIf { it.isNotBlank() })).distinct()
            val personal = getPersonalTreatments(uid)
            val familyTreatments = allFamilyIds.flatMap { fid -> getTreatments(fid) }
            val archived = getAllArchivedTreatmentsForUser(uid, allFamilyIds).filter { tr ->
                if (tr.familyId.isBlank()) tr.userId == uid || tr.ownerId == uid || tr.createdBy == uid
                else {
                    val ctx = permsMap[tr.familyId]
                    ctx != null && !ctx.isSuspended && (ctx.isPrimaryAdmin || ctx.permissions.treatView)
                }
            }
            (personal + familyTreatments + archived)
                .distinctBy { it.treatmentId }
                .filter { t ->
                    com.feliz.medfamilia.util.TreatmentPatientAssociationHelper
                        .classifyPatientTreatmentLink(t, patientId, patientName) != null
                }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAllTreatmentsIncludingCompletedForPatient failed", e)
            emptyList()
        }
    }

    // ─── REPORTES OPTIMIZADOS, PROGRAMACIONES E HISTORIAL ────────────────

    private suspend fun fetchAllQuerySnapshotsPaged(
        baseQuery: Query,
        pageSize: Long = 500L,
        onBatchFetched: (Int) -> Unit = {}
    ): List<DocumentSnapshot> {
        val docs = mutableListOf<DocumentSnapshot>()
        val seenIds = mutableSetOf<String>()
        var lastDoc: DocumentSnapshot? = null

        while (true) {
            val pagedQuery = if (lastDoc != null) {
                baseQuery.startAfter(lastDoc).limit(pageSize)
            } else {
                baseQuery.limit(pageSize)
            }
            val snap = pagedQuery.get().await()
            if (snap.isEmpty) break

            var addedInPage = 0
            for (doc in snap.documents) {
                if (seenIds.add(doc.id)) {
                    docs.add(doc)
                    addedInPage++
                }
            }
            onBatchFetched(docs.size)
            lastDoc = snap.documents.lastOrNull()
            if (snap.documents.size < pageSize || addedInPage == 0) break
        }
        return docs
    }

    suspend fun getMedicationLogsForPeriodOptimized(
        treatmentId: String,
        familyId: String,
        startDate: String,
        endDate: String,
        onBatchFetched: (Int) -> Unit = {}
    ): List<MedicationLog> {
        return try {
            val uid = getCurrentUserId() ?: return emptyList()
            var query: Query = db.collection("medication_log")
                .whereEqualTo("treatmentId", treatmentId)
                .whereEqualTo("familyId", familyId)
            if (familyId.isBlank()) {
                query = query.whereEqualTo("userId", uid)
            }
            val docs = fetchAllQuerySnapshotsPaged(query, onBatchFetched = onBatchFetched)
            val logs = docs.mapNotNull { doc ->
                doc.toObject(MedicationLog::class.java)?.let {
                    if (it.logId.isBlank()) it.copy(logId = doc.id) else it
                }
            }.distinctBy { it.logId }
            val filtered = logs.filter { log ->
                log.fecha.isNotBlank() &&
                    (startDate.isBlank() || log.fecha >= startDate) &&
                    (endDate.isBlank() || log.fecha <= endDate)
            }
            backfillLogSnapshots(filtered)
            filtered.sortedWith(compareBy({ it.fecha }, { it.horaReal ?: it.horaProgramada }, { it.horaProgramada }))
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getMedicationLogsForPeriodOptimized failed for $treatmentId", e)
            throw e
        }
    }

    suspend fun getStandaloneMedicationLogsPaged(
        familyIds: List<String>,
        startDate: String,
        endDate: String,
        onBatchFetched: (Int) -> Unit = {}
    ): List<MedicationLog> {
        val uid = getCurrentUserId() ?: return emptyList()
        val collected = mutableListOf<MedicationLog>()
        try {
            val personalQuery = db.collection("medication_log")
                .whereEqualTo("familyId", "")
                .whereEqualTo("userId", uid)
            val personalDocs = fetchAllQuerySnapshotsPaged(personalQuery, onBatchFetched = onBatchFetched)
            personalDocs.mapNotNull { doc ->
                doc.toObject(MedicationLog::class.java)?.let {
                    if (it.logId.isBlank()) it.copy(logId = doc.id) else it
                }
            }.filterTo(collected) { it.treatmentId.isBlank() }

            for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
                val ctx = getEffectiveFamilyPermissions(fid, uid)
                val canRead = ctx.isPrimaryAdmin || (!ctx.isSuspended && (ctx.permissions.medViewHistory || ctx.permissions.medView || ctx.permissions.treatView))
                if (!canRead) continue
                val famQuery = db.collection("medication_log").whereEqualTo("familyId", fid)
                val famDocs = fetchAllQuerySnapshotsPaged(famQuery, onBatchFetched = onBatchFetched)
                famDocs.mapNotNull { doc ->
                    doc.toObject(MedicationLog::class.java)?.let {
                        if (it.logId.isBlank()) it.copy(logId = doc.id) else it
                    }
                }.filterTo(collected) { it.treatmentId.isBlank() }
            }

            val deduped = collected.distinctBy { it.logId }.filter { log ->
                log.fecha.isNotBlank() &&
                    (startDate.isBlank() || log.fecha >= startDate) &&
                    (endDate.isBlank() || log.fecha <= endDate)
            }
            backfillLogSnapshots(deduped)
            return deduped.sortedWith(compareBy({ it.fecha }, { it.horaReal ?: it.horaProgramada }, { it.horaProgramada }))
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getStandaloneMedicationLogsPaged failed", e)
            throw e
        }
    }

    suspend fun getMedicationsForReport(
        patientIds: List<String>,
        familyIds: List<String>
    ): List<Medication> {
        val uid = getCurrentUserId() ?: return emptyList()
        val result = mutableListOf<Medication>()
        try {
            val personalActive = db.collection("medications")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
                .get().await().toObjects(Medication::class.java)
            result.addAll(personalActive)

            for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
                val ctx = getEffectiveFamilyPermissions(fid, uid)
                if (!ctx.isPrimaryAdmin && (ctx.isSuspended || (!ctx.permissions.medView && !ctx.permissions.stockView))) continue
                val famMeds = db.collection("medications")
                    .whereEqualTo("familyId", fid)
                    .get().await().toObjects(Medication::class.java)
                result.addAll(famMeds)
            }

            if (patientIds.isNotEmpty() && result.isEmpty()) {
                for (pid in patientIds.distinct().filter { it.isNotBlank() }) {
                    result.addAll(getAllMedications(pid))
                    result.addAll(getArchivedMedications(pid, ""))
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getMedicationsForReport failed", e)
        }
        return result.filter { it.deletedAt == null }.distinctBy { it.medicationId }
    }

    suspend fun getAdministrationPlansForReportPaged(
        treatmentId: String = "",
        onBatchFetched: (Int) -> Unit = {}
    ): List<AdministrationPlan> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            var query: Query = db.collection("administration_plans").whereEqualTo("userId", uid)
            if (treatmentId.isNotBlank()) {
                query = query.whereEqualTo("treatmentId", treatmentId)
            }
            val docs = fetchAllQuerySnapshotsPaged(query, onBatchFetched = onBatchFetched)
            docs.mapNotNull { doc ->
                doc.toObject(AdministrationPlan::class.java)?.copy(planId = doc.id)
            }.distinctBy { it.planId }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAdministrationPlansForReportPaged failed", e)
            emptyList()
        }
    }

    suspend fun getAdministrationLogsForReportPaged(
        treatmentId: String = "",
        patientId: String = "",
        onBatchFetched: (Int) -> Unit = {}
    ): List<AdministrationLog> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            var query: Query = db.collection("administration_logs").whereEqualTo("userId", uid)
            if (treatmentId.isNotBlank()) {
                query = query.whereEqualTo("treatmentId", treatmentId)
            }
            if (patientId.isNotBlank()) {
                query = query.whereEqualTo("patientId", patientId)
            }
            val docs = fetchAllQuerySnapshotsPaged(query, onBatchFetched = onBatchFetched)
            docs.mapNotNull { doc ->
                doc.toObject(AdministrationLog::class.java)?.copy(logId = doc.id)
            }.distinctBy { it.logId }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAdministrationLogsForReportPaged failed", e)
            emptyList()
        }
    }

    suspend fun getStockMovementsForReportPaged(
        familyIds: List<String>,
        personalTreatmentIds: List<String>,
        onBatchFetched: (Int) -> Unit = {}
    ): List<StockMovement> {
        val uid = getCurrentUserId() ?: return emptyList()
        val result = mutableListOf<StockMovement>()
        try {
            for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
                val ctx = getEffectiveFamilyPermissions(fid, uid)
                val canView = ctx.isPrimaryAdmin || (!ctx.isSuspended && (ctx.permissions.stockViewMovements || ctx.permissions.treatViewHistory))
                if (!canView) continue
                val famQuery = db.collection("stock_movements").whereEqualTo("familyId", fid)
                val docs = fetchAllQuerySnapshotsPaged(famQuery, onBatchFetched = onBatchFetched)
                docs.mapNotNullTo(result) { doc ->
                    doc.toObject(StockMovement::class.java)?.let {
                        if (it.movementId.isBlank()) it.copy(movementId = doc.id) else it
                    }
                }
            }
            val personalStandaloneQuery = db.collection("stock_movements")
                .whereEqualTo("familyId", "")
                .whereEqualTo("userId", uid)
            val personalStandaloneDocs = fetchAllQuerySnapshotsPaged(personalStandaloneQuery, onBatchFetched = onBatchFetched)
            personalStandaloneDocs.mapNotNullTo(result) { doc ->
                doc.toObject(StockMovement::class.java)?.let {
                    if (it.movementId.isBlank()) it.copy(movementId = doc.id) else it
                }
            }
            for (tid in personalTreatmentIds.distinct().filter { it.isNotBlank() }) {
                val trQuery = db.collection("stock_movements")
                    .whereEqualTo("treatmentId", tid)
                    .whereEqualTo("familyId", "")
                val docs = fetchAllQuerySnapshotsPaged(trQuery, onBatchFetched = onBatchFetched)
                docs.mapNotNullTo(result) { doc ->
                    doc.toObject(StockMovement::class.java)?.let {
                        if (it.movementId.isBlank()) it.copy(movementId = doc.id) else it
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getStockMovementsForReportPaged failed", e)
        }
        return result.distinctBy { it.movementId }
            .sortedWith(compareBy({ it.fecha }, { it.hora }))
    }

    suspend fun getAuditLogsPaged(
        familyIds: List<String>,
        onBatchFetched: (Int) -> Unit = {}
    ): List<AuditLog> {
        val uid = getCurrentUserId() ?: return emptyList()
        val result = mutableListOf<AuditLog>()
        try {
            val personalQuery = db.collection("audit_logs").whereEqualTo("userId", uid)
            val personalDocs = fetchAllQuerySnapshotsPaged(personalQuery, onBatchFetched = onBatchFetched)
            personalDocs.mapNotNullTo(result) { doc ->
                doc.toObject(AuditLog::class.java)?.let {
                    if (it.auditId.isBlank()) it.copy(auditId = doc.id) else it
                }
            }
            for (fid in familyIds.distinct().filter { it.isNotBlank() }) {
                val ctx = getEffectiveFamilyPermissions(fid, uid)
                val canViewAll = ctx.isPrimaryAdmin || (!ctx.isSuspended && ctx.permissions.familyViewAuditLog)
                if (!canViewAll) continue
                val famQuery = db.collection("audit_logs").whereEqualTo("familyId", fid)
                val famDocs = fetchAllQuerySnapshotsPaged(famQuery, onBatchFetched = onBatchFetched)
                famDocs.mapNotNullTo(result) { doc ->
                    doc.toObject(AuditLog::class.java)?.let {
                        if (it.auditId.isBlank()) it.copy(auditId = doc.id) else it
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getAuditLogsPaged failed", e)
        }
        return result.distinctBy { it.auditId }.sortedBy { it.timestamp }
    }

    suspend fun saveReportSchedule(schedule: ReportScheduleConfig): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val docRef = if (schedule.scheduleId.isNotBlank()) {
                db.collection("report_schedules").document(schedule.scheduleId)
            } else {
                db.collection("report_schedules").document()
            }
            val now = System.currentTimeMillis()
            val toSave = schedule.copy(
                scheduleId = docRef.id,
                userId = uid,
                createdAt = schedule.createdAt.takeIf { it > 0L } ?: now,
                updatedAt = now
            )
            docRef.set(toSave).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveReportSchedule failed", e)
            Result.failure(e)
        }
    }

    suspend fun getReportSchedules(): List<ReportScheduleConfig> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = db.collection("report_schedules")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(ReportScheduleConfig::class.java)?.copy(scheduleId = doc.id)
            }.sortedByDescending { it.updatedAt }
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getReportSchedules failed", e)
            emptyList()
        }
    }

    suspend fun deleteReportSchedule(scheduleId: String): Result<Unit> {
        if (scheduleId.isBlank()) return Result.success(Unit)
        return try {
            db.collection("report_schedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "deleteReportSchedule failed", e)
            Result.failure(e)
        }
    }

    suspend fun saveReportHistoryEntry(entry: ReportHistoryEntry): Result<String> {
        val uid = getCurrentUserId() ?: return Result.failure(IllegalStateException("Usuario no autenticado"))
        return try {
            val docRef = if (entry.entryId.isNotBlank()) {
                db.collection("report_history").document(entry.entryId)
            } else {
                db.collection("report_history").document()
            }
            val toSave = entry.copy(
                entryId = docRef.id,
                userId = uid,
                generatedAt = entry.generatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
            docRef.set(toSave).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "saveReportHistoryEntry failed", e)
            Result.failure(e)
        }
    }

    suspend fun getReportHistory(limit: Long = 40): List<ReportHistoryEntry> {
        val uid = getCurrentUserId() ?: return emptyList()
        return try {
            val snap = db.collection("report_history")
                .whereEqualTo("userId", uid)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                doc.toObject(ReportHistoryEntry::class.java)?.copy(entryId = doc.id)
            }.sortedByDescending { it.generatedAt }.take(limit.toInt())
        } catch (e: Exception) {
            Log.e("FirebaseRepo", "getReportHistory failed", e)
            emptyList()
        }
    }

    /**
     * Observa cambios en tiempo real relevantes para tratamientos y cumplimiento
     * (tratamientos, medicamentos de tratamiento, horarios, planes, logs y pertenencia familiar),
     * ignorando la entrega inicial de cada listener para evitar recargas redundantes al suscribir.
     */
    fun observeTreatmentDashboardChanges(
        familyPermissions: Map<String, EffectiveFamilyPermissionContext>,
        treatmentIds: List<String>,
        medicationIds: List<String>,
        onChanged: () -> Unit
    ): ListenerRegistration {
        val uid = getCurrentUserId().orEmpty()
        if (uid.isBlank()) return ListenerRegistration { }

        val regs = mutableListOf<ListenerRegistration>()
        fun attachSkippingInitial(query: com.google.firebase.firestore.Query) {
            var initialDelivered = false
            regs += query.addSnapshotListener { _, err ->
                if (err != null) return@addSnapshotListener
                if (!initialDelivered) {
                    initialDelivered = true
                    return@addSnapshotListener
                }
                onChanged()
            }
        }

        // Documento de usuario para detectar cambios en grupos familiares.
        run {
            var initialDelivered = false
            regs += db.collection("users").document(uid).addSnapshotListener { _, err ->
                if (err != null) return@addSnapshotListener
                if (!initialDelivered) {
                    initialDelivered = true
                    return@addSnapshotListener
                }
                onChanged()
            }
        }

        // Tratamientos personales y familiares autorizados.
        attachSkippingInitial(
            db.collection("treatments")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
        )
        // Logs de tomas personales y planes/administraciones propios.
        attachSkippingInitial(
            db.collection("medication_log")
                .whereEqualTo("familyId", "")
                .whereEqualTo("userId", uid)
        )
        attachSkippingInitial(
            db.collection("administration_plans").whereEqualTo("userId", uid)
        )
        attachSkippingInitial(
            db.collection("administration_logs").whereEqualTo("userId", uid)
        )
        // Medicamentos de tratamiento personales del usuario.
        attachSkippingInitial(
            db.collection("treatment_medications")
                .whereEqualTo("familyId", "")
                .whereEqualTo("userId", uid)
        )

        // Familias autorizadas según permisos reales.
        val treatFamilyIds = familyPermissions.filterValues { it.isPrimaryAdmin || it.permissions.treatView }.keys
        treatFamilyIds.forEach { fid ->
            if (fid.isNotBlank()) {
                attachSkippingInitial(db.collection("treatments").whereEqualTo("familyId", fid))
            }
        }
        val logFamilyIds = familyPermissions.filterValues {
            it.isPrimaryAdmin || it.permissions.treatView || it.permissions.medView || it.permissions.medViewHistory
        }.keys
        logFamilyIds.forEach { fid ->
            if (fid.isNotBlank()) {
                attachSkippingInitial(db.collection("medication_log").whereEqualTo("familyId", fid))
            }
        }
        val medStockFamilyIds = familyPermissions.filterValues {
            it.isPrimaryAdmin || it.permissions.medView || it.permissions.stockView
        }.keys
        medStockFamilyIds.forEach { fid ->
            if (fid.isNotBlank()) {
                attachSkippingInitial(db.collection("treatment_medications").whereEqualTo("familyId", fid))
                attachSkippingInitial(db.collection("medication_schedule").whereEqualTo("familyId", fid))
            }
        }
        val adminPlanFamilyIds = familyPermissions.filterValues { it.isPrimaryAdmin || it.permissions.medView }.keys
        adminPlanFamilyIds.forEach { fid ->
            if (fid.isNotBlank()) {
                attachSkippingInitial(db.collection("administration_plans").whereEqualTo("familyId", fid))
            }
        }
        val adminLogFamilyIds = familyPermissions.filterValues { it.isPrimaryAdmin || it.permissions.medViewHistory }.keys
        adminLogFamilyIds.forEach { fid ->
            if (fid.isNotBlank()) {
                attachSkippingInitial(db.collection("administration_logs").whereEqualTo("familyId", fid))
            }
        }

        // Horarios de medicamentos personales (los familiares ya se observan por familyId arriba).
        medicationIds.filter { it.isNotBlank() }.distinct().chunked(30).forEach { chunk ->
            attachSkippingInitial(
                db.collection("medication_schedule")
                    .whereEqualTo("familyId", "")
                    .whereIn("medicationId", chunk)
            )
        }
        treatmentIds.filter { it.isNotBlank() }.distinct().chunked(30).forEach { chunk ->
            attachSkippingInitial(
                db.collection("treatment_medications")
                    .whereEqualTo("familyId", "")
                    .whereIn("treatmentId", chunk)
            )
        }

        return ListenerRegistration {
            regs.forEach { runCatching { it.remove() } }
            regs.clear()
        }
    }

    /**
     * Observa cambios en tiempo real sobre medicamentos sueltos y sus registros diarios en Home.
     */
    fun observeHomeMedicationChanges(
        familyPermissions: Map<String, EffectiveFamilyPermissionContext>,
        medicationIds: List<String>,
        onChanged: () -> Unit
    ): ListenerRegistration {
        val uid = getCurrentUserId().orEmpty()
        if (uid.isBlank()) return ListenerRegistration { }

        val regs = mutableListOf<ListenerRegistration>()
        fun attachSkippingInitial(query: com.google.firebase.firestore.Query) {
            var initialDelivered = false
            regs += query.addSnapshotListener { _, err ->
                if (err != null) return@addSnapshotListener
                if (!initialDelivered) {
                    initialDelivered = true
                    return@addSnapshotListener
                }
                onChanged()
            }
        }

        attachSkippingInitial(
            db.collection("medications")
                .whereEqualTo("userId", uid)
                .whereEqualTo("familyId", "")
        )
        attachSkippingInitial(
            db.collection("medication_log")
                .whereEqualTo("familyId", "")
                .whereEqualTo("userId", uid)
        )

        familyPermissions.forEach { (fid, ctx) ->
            if (fid.isBlank()) return@forEach
            if (ctx.isPrimaryAdmin || ctx.permissions.medView || ctx.permissions.stockView) {
                attachSkippingInitial(db.collection("medications").whereEqualTo("familyId", fid))
                attachSkippingInitial(db.collection("medication_schedule").whereEqualTo("familyId", fid))
            }
            if (ctx.isPrimaryAdmin || ctx.permissions.medView || ctx.permissions.medViewHistory || ctx.permissions.treatView) {
                attachSkippingInitial(db.collection("medication_log").whereEqualTo("familyId", fid))
            }
        }
        medicationIds.filter { it.isNotBlank() }.distinct().chunked(30).forEach { chunk ->
            attachSkippingInitial(
                db.collection("medication_schedule")
                    .whereEqualTo("familyId", "")
                    .whereIn("medicationId", chunk)
            )
        }

        return ListenerRegistration {
            regs.forEach { runCatching { it.remove() } }
            regs.clear()
        }
    }
}

