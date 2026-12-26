package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember

/**
 * Reglas puras de administracion familiar.
 *
 * Se mantienen separadas de Firestore para poder probarlas sin emulador y para
 * que la sucesion sea determinista: nunca una familia activa queda sin
 * administrador y nunca existen dos propietarios principales.
 */
object FamilySuccessionPolicy {

    /** Propietario actual; retrocompatible con familias antiguas. */
    fun ownerId(family: Family): String =
        family.ownerId.ifBlank { family.createdBy }

    fun isOwner(family: Family, uid: String): Boolean =
        uid.isNotBlank() && ownerId(family) == uid

    fun isCreator(family: Family, uid: String): Boolean =
        uid.isNotBlank() && family.createdBy == uid

    fun activeMembers(members: List<FamilyMember>): List<FamilyMember> =
        members.filter { it.uid.isNotBlank() }

    /**
     * Elige al nuevo propietario cuando el actual abandona la familia.
     *
     * Prioridad:
     * 1. Otros administradores designados.
     * 2. Si no hay, el integrante con mayor antiguedad.
     * Desempate estable: fecha de incorporacion y luego UID.
     */
    fun selectOwnerSuccessor(members: List<FamilyMember>, leavingUid: String): String? {
        val remaining = activeMembers(members).filter { it.uid != leavingUid }
        if (remaining.isEmpty()) return null
        val admins = remaining.filter { it.role == "admin" }
        val pool = if (admins.isNotEmpty()) admins else remaining
        return pool.minWithOrNull(
            compareBy<FamilyMember>({ seniorityKey(it) }, { it.uid })
        )?.uid
    }

    /**
     * Un administrador que no es propietario no puede expulsar al creador ni a
     * otro administrador. El propietario si puede administrar a los demas,
     * pero el creador original solo puede salir por voluntad propia.
     */
    fun canRemoveMember(
        family: Family,
        actorUid: String,
        actorRole: String,
        target: FamilyMember
    ): Boolean {
        if (target.uid.isBlank() || target.uid == actorUid) return false
        if (isCreator(family, target.uid)) return false
        val actorIsOwner = isOwner(family, actorUid)
        if (actorIsOwner) return true
        if (actorRole != "admin") return false
        return target.role != "admin" && !isOwner(family, target.uid)
    }

    fun canRemoveMember(
        family: Family,
        actorUid: String,
        actorMember: FamilyMember?,
        target: FamilyMember
    ): Boolean {
        if (target.uid.isBlank() || target.uid == actorUid) return false
        if (isCreator(family, target.uid)) return false
        val actorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, actorMember)
        if (actorCtx.isPrimaryAdmin) return true
        if (actorCtx.isSuspended) return false
        if (!actorCtx.permissions.familyManageMembers) return false
        return target.role != "admin" && !isOwner(family, target.uid)
    }

    /** El creador/ultimo propietario necesita un flujo especial antes de salir. */
    fun requiresSoleOwnerConfirmation(
        family: Family,
        members: List<FamilyMember>,
        leavingUid: String
    ): Boolean {
        val remaining = activeMembers(members).filter { it.uid != leavingUid }
        return remaining.isEmpty() && isOwner(family, leavingUid)
    }

    /**
     * Determina si una salida exige sucesion: el propietario siempre transfiere,
     * y un administrador transfiere si es el ultimo que queda.
     */
    fun shouldTransferOnLeave(
        family: Family,
        members: List<FamilyMember>,
        leavingUid: String
    ): Boolean {
        val leaving = activeMembers(members).firstOrNull { it.uid == leavingUid } ?: return false
        val remaining = activeMembers(members).filter { it.uid != leavingUid }
        if (remaining.isEmpty()) return false
        if (isOwner(family, leavingUid)) return true
        return leaving.role == "admin" && remaining.none { it.role == "admin" }
    }

    fun transferableTargets(
        family: Family,
        members: List<FamilyMember>,
        actorUid: String
    ): List<FamilyMember> {
        if (!isOwner(family, actorUid)) return emptyList()
        return activeMembers(members).filter { it.uid != actorUid }
    }

    private fun seniorityKey(member: FamilyMember): Long =
        if (member.joinedAt > 0L) member.joinedAt else Long.MIN_VALUE
}
