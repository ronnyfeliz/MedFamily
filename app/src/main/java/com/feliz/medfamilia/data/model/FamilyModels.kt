package com.feliz.medfamilia.data.model

/**
 * Registro oficial de cada invitación generada para una familia.
 * Permite rastrear creador, fecha de vencimiento, revocación y uso.
 */
data class FamilyInvitation(
    val inviteId: String = "",
    val familyId: String = "",
    val familyPublicId: String = "",
    val familyName: String = "",
    val code: String = "",
    val token: String = "",
    val link: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdAt: Long = 0L,
    val expiresAt: Long? = null,
    val revoked: Boolean = false,
    val revokedAt: Long? = null,
    val revokedByUid: String = "",
    val revocationReason: String = "",
    // maxUses == 0 indica invitación grupal múltiple (hasta alcanzar capacidad o revocarse).
    // maxUses == 1 indica invitación de un solo uso (evita reutilización tras aceptarse).
    val maxUses: Int = 0,
    val usedCount: Int = 0,
    val acceptedByUids: List<String> = emptyList(),
    val lastAcceptedByUid: String = "",
    val lastAcceptedAt: Long? = null,
    // ACTIVE | USED | REVOKED | EXPIRED
    val status: String = "ACTIVE"
)

data class FamilyInvitationAcceptance(
    val acceptanceId: String = "",
    val inviteId: String = "",
    val familyId: String = "",
    val uid: String = "",
    val userName: String = "",
    val acceptedAt: Long = 0L,
    val source: String = "code" // code | link | approval
)

data class FamilyJoinRequest(
    val requestId: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val inviteId: String = "",
    val uid: String = "",
    val userName: String = "",
    val userEmail: String = "",
    // PENDING | APPROVED | REJECTED
    val status: String = "PENDING",
    val createdAt: Long = 0L,
    val reviewedByUid: String = "",
    val reviewedAt: Long? = null,
    val note: String = ""
)

data class FamilyCapacityStatus(
    val maxMembers: Int,
    val activeMembers: Int,
    val availableSpaces: Int,
    val isFull: Boolean,
    val occupancyFraction: Float
)

enum class InviteValidationStatus {
    VALID,
    NOT_FOUND,
    FAMILY_MISMATCH,
    FAMILY_DELETED,
    REVOKED,
    EXPIRED,
    EXHAUSTED,
    FAMILY_FULL,
    ALREADY_MEMBER
}

data class InvitationPreviewResult(
    val status: InviteValidationStatus,
    val family: Family? = null,
    val invitation: FamilyInvitation? = null,
    val capacity: FamilyCapacityStatus? = null,
    val message: String = "",
    val title: String = ""
)

sealed class ParsedInviteInput {
    data class ByToken(val token: String) : ParsedInviteInput()
    data class ByCode(val normalizedCode: String) : ParsedInviteInput()
    data object EmptyOrInvalid : ParsedInviteInput()
}
