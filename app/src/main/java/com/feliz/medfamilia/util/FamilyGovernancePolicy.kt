package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyCapacityStatus
import com.feliz.medfamilia.data.model.FamilyInvitation
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.InvitationPreviewResult
import com.feliz.medfamilia.data.model.InviteValidationStatus
import com.feliz.medfamilia.data.model.ParsedInviteInput
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/**
 * Reglas puras y generadores seguros para creación, identificadores, códigos,
 * enlaces, capacidad máxima y permisos administrativos de familias.
 *
 * Política sobre invitaciones pendientes:
 * Las invitaciones emitidas NO reservan ni descuentan cupo hasta que un usuario
 * autenticado completa su aceptación. Al aceptar (o aprobar una solicitud), la
 * capacidad real se valida de forma atómica en Firestore.
 */
object FamilyGovernancePolicy {

    const val FAMILY_NAME_MIN = 3
    const val FAMILY_NAME_MAX = 60
    const val FAMILY_DESCRIPTION_MAX = 250
    const val MIN_MEMBERS_LIMIT = 2
    const val MAX_MEMBERS_LIMIT = 50
    const val DEFAULT_MAX_MEMBERS = 10

    const val ROLE_ADMIN = "admin"
    const val ROLE_MEMBER_CAREGIVER = "cuidador"
    const val ROLE_MEMBER_READONLY = "readonly"

    const val WEB_BASE_URL = "https://medfamily-app.netlify.app"
    const val WEB_JOIN_PATH = "/join"
    const val APP_SCHEME = "medfamily"
    const val APP_INVITE_HOST = "invite"

    const val FULL_FAMILY_TITLE = "FAMILIA COMPLETA"
    const val FULL_FAMILY_MESSAGE =
        "Esta familia ha alcanzado su capacidad máxima de integrantes. No es posible aceptar nuevas incorporaciones hasta que exista un espacio disponible o se amplíe el límite autorizado."

    // Alfabeto de 31 caracteres sin ambigüedad visual (sin 0, O, 1, I, L).
    private const val SAFE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private val HAS_ALPHANUM = Regex("[\\p{L}\\p{N}]")
    private val CODE_CLEAN_REGEX = Regex("[^A-Z0-9]")
    private val TOKEN_REGEX = Regex("^[A-Za-z0-9_-]{16,128}$")
    private val secureRandom = SecureRandom()

    fun validateFamilyName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "El nombre de la familia es obligatorio"
        if (trimmed.length < FAMILY_NAME_MIN) {
            return "El nombre debe tener al menos $FAMILY_NAME_MIN caracteres"
        }
        if (trimmed.length > FAMILY_NAME_MAX) {
            return "El nombre no puede superar los $FAMILY_NAME_MAX caracteres"
        }
        if (!HAS_ALPHANUM.containsMatchIn(trimmed)) {
            return "Ingresa un nombre válido con letras o números"
        }
        return null
    }

    fun validateFamilyDescription(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.length > FAMILY_DESCRIPTION_MAX) {
            return "La descripción no puede superar los $FAMILY_DESCRIPTION_MAX caracteres"
        }
        return null
    }

    fun validateMaxMembers(newLimit: Int, currentActiveMembers: Int): String? {
        if (newLimit < MIN_MEMBERS_LIMIT) {
            return "El límite mínimo permitido es de $MIN_MEMBERS_LIMIT integrantes"
        }
        if (newLimit > MAX_MEMBERS_LIMIT) {
            return "El límite máximo configurable es de $MAX_MEMBERS_LIMIT integrantes"
        }
        if (newLimit < currentActiveMembers) {
            return "No puedes establecer un límite ($newLimit) inferior a los integrantes actuales ($currentActiveMembers)"
        }
        return null
    }

    /** ID público único legible (ej. MF-8K4P-9W2N), distinto al ID interno de Firestore. */
    fun generatePublicFamilyId(): String {
        val part1 = randomFromAlphabet(4)
        val part2 = randomFromAlphabet(4)
        return "MF-$part1-$part2"
    }

    /**
     * Código aleatorio criptográfico difícil de adivinar (10 caracteres del alfabeto seguro:
     * 31^10 ≈ 8.19×10^14 combinaciones).
     */
    fun generateInviteCode(): String = randomFromAlphabet(10)

    /** Token criptográfico exclusivo para enlaces de invitación (192 bits de entropía). */
    fun generateInviteToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun normalizeInviteCode(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).replace(CODE_CLEAN_REGEX, "")

    fun formatInviteCode(raw: String): String {
        val norm = normalizeInviteCode(raw)
        return when (norm.length) {
            10 -> "${norm.substring(0, 4)}-${norm.substring(4, 8)}-${norm.substring(8, 10)}"
            8 -> "${norm.substring(0, 4)}-${norm.substring(4, 8)}"
            else -> norm
        }
    }

    fun buildInviteLink(token: String): String {
        val encoded = URLEncoder.encode(token.trim(), Charsets.UTF_8.name())
        return "$WEB_BASE_URL$WEB_JOIN_PATH?invite=$encoded"
    }

    fun buildAppDeepLink(token: String): String {
        val encoded = URLEncoder.encode(token.trim(), Charsets.UTF_8.name())
        return "$APP_SCHEME://$APP_INVITE_HOST?invite=$encoded"
    }

    fun buildShareInviteText(
        familyName: String,
        publicId: String,
        inviteCode: String,
        inviteLink: String,
        expiresAt: Long?
    ): String {
        val formattedCode = formatInviteCode(inviteCode)
        val expiryLine = if (expiresAt != null && expiresAt > 0L) {
            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            "\nVence el: ${fmt.format(Date(expiresAt))}"
        } else {
            ""
        }
        val idLine = if (publicId.isNotBlank()) " ($publicId)" else ""
        return buildString {
            append("¡Te invito a unirte a la familia \"$familyName\"$idLine en MedFamily!")
            append("\n\nEnlace de invitación:\n$inviteLink")
            append("\n\nCódigo de invitación:\n$formattedCode")
            append(expiryLine)
            append("\n\nSi aún no tienes MedFamily instalada, descárgala en:\n$WEB_BASE_URL/")
        }
    }

    /**
     * Extrae un token o código válido desde enlaces web HTTPS, deep links `medfamily://`,
     * texto compartido completo de WhatsApp/Telegram/SMS o un código ingresado manualmente.
     */
    fun parseInviteInput(rawInput: String): ParsedInviteInput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParsedInviteInput.EmptyOrInvalid

        // 1. Buscar cualquier URL dentro del texto (por si pegaron todo el mensaje compartido).
        val urlRegex = Regex("(https?://[^\\s]+|medfamily://[^\\s]+)", RegexOption.IGNORE_CASE)
        for (match in urlRegex.findAll(trimmed)) {
            val parsedFromUrl = parseUriString(match.value)
            if (parsedFromUrl != ParsedInviteInput.EmptyOrInvalid) {
                return parsedFromUrl
            }
        }

        // 2. Verificar líneas del texto buscando código después de etiqueta o formato XXXX-XXXX-XX / 6-10 alfanum.
        val formattedMatch = Regex("\\b([2-9A-Za-z]{4}-[2-9A-Za-z]{4}-[2-9A-Za-z]{2})\\b")
            .find(trimmed)
        if (formattedMatch != null) {
            return ParsedInviteInput.ByCode(normalizeInviteCode(formattedMatch.groupValues[1]))
        }

        // 3. Token directo pegado
        if (TOKEN_REGEX.matches(trimmed) && (trimmed.contains('_') || trimmed.contains('-') || trimmed.any { it.isLowerCase() })) {
            return ParsedInviteInput.ByToken(trimmed)
        }

        // 4. Código directo (soporta 10 caracteres nuevos o códigos legados de 6+)
        val normalized = normalizeInviteCode(trimmed)
        if (normalized.length in 6..16) {
            return ParsedInviteInput.ByCode(normalized)
        }

        return ParsedInviteInput.EmptyOrInvalid
    }

    private fun parseUriString(urlText: String): ParsedInviteInput {
        return try {
            val uri = URI(urlText.trimEnd('.', ',', ';', ')'))
            val query = uri.rawQuery.orEmpty()
            val params = parseQueryParams(query)
            val token = params["invite"] ?: params["token"]
            if (!token.isNullOrBlank() && token.length >= 16) {
                return ParsedInviteInput.ByToken(token.trim())
            }
            val code = params["code"] ?: params["codigo"]
            if (!code.isNullOrBlank()) {
                val norm = normalizeInviteCode(code)
                if (norm.length in 6..16) return ParsedInviteInput.ByCode(norm)
            }
            // Soporte por path ej. /join/<token>
            val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
            if (segments.size >= 2 && (segments[0].equals("join", true) || segments[0].equals("unirse", true))) {
                val candidate = segments[1].trim()
                if (TOKEN_REGEX.matches(candidate)) {
                    return ParsedInviteInput.ByToken(candidate)
                }
            }
            ParsedInviteInput.EmptyOrInvalid
        } catch (_: Exception) {
            ParsedInviteInput.EmptyOrInvalid
        }
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), Charsets.UTF_8.name())
                val value = URLDecoder.decode(pair.substring(idx + 1), Charsets.UTF_8.name())
                result[key] = value
            }
        }
        return result
    }

    fun effectiveMaxMembers(family: Family): Int =
        if (family.maxMembers in MIN_MEMBERS_LIMIT..MAX_MEMBERS_LIMIT) {
            family.maxMembers
        } else {
            DEFAULT_MAX_MEMBERS
        }

    fun computeCapacity(family: Family, actualMemberCount: Int? = null): FamilyCapacityStatus {
        val max = effectiveMaxMembers(family)
        val active = (actualMemberCount ?: family.activeMemberCount).coerceAtLeast(0)
        val available = (max - active).coerceAtLeast(0)
        val fraction = if (max > 0) (active.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 1f
        return FamilyCapacityStatus(
            maxMembers = max,
            activeMembers = active,
            availableSpaces = available,
            isFull = active >= max,
            occupancyFraction = fraction
        )
    }

    fun resolveInviteDisplayStatus(invite: FamilyInvitation, nowMillis: Long = System.currentTimeMillis()): String {
        if (invite.revoked) return "REVOKED"
        if (invite.expiresAt != null && invite.expiresAt > 0L && nowMillis > invite.expiresAt) {
            return "EXPIRED"
        }
        if (invite.maxUses > 0 && invite.usedCount >= invite.maxUses) {
            return "USED"
        }
        return "ACTIVE"
    }

    fun validateInvitationEligibility(
        family: Family?,
        invitation: FamilyInvitation?,
        actualMemberCount: Int,
        userId: String,
        alreadyMember: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): InvitationPreviewResult {
        if (family == null) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.NOT_FOUND,
                title = "Invitación no válida",
                message = "No se encontró ninguna familia asociada a ese código o enlace."
            )
        }
        if (family.deleted) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.FAMILY_DELETED,
                family = family,
                invitation = invitation,
                title = "Familia inactiva",
                message = "Esta familia fue desactivada y ya no acepta nuevas incorporaciones."
            )
        }
        if (invitation != null && invitation.familyId != family.familyId) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.FAMILY_MISMATCH,
                title = "Invitación inconsistente",
                message = "La invitación no corresponde a esta familia y fue rechazada por seguridad."
            )
        }
        val capacity = computeCapacity(family, actualMemberCount)
        if (alreadyMember) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.ALREADY_MEMBER,
                family = family,
                invitation = invitation,
                capacity = capacity,
                title = "Ya perteneces a esta familia",
                message = "Ya eres integrante activo de ${family.name}."
            )
        }
        val isRevoked = (invitation?.revoked == true) || (invitation == null && family.inviteRevoked)
        if (isRevoked) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.REVOKED,
                family = family,
                invitation = invitation,
                capacity = capacity,
                title = "Invitación revocada",
                message = "Esta invitación fue revocada por un administrador de la familia y ya no es válida."
            )
        }
        val expiresAt = invitation?.expiresAt ?: family.inviteExpiresAt
        if (expiresAt != null && expiresAt > 0L && nowMillis > expiresAt) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.EXPIRED,
                family = family,
                invitation = invitation,
                capacity = capacity,
                title = "Invitación vencida",
                message = "Esta invitación ha expirado. Pide a un administrador que genere una nueva."
            )
        }
        if (invitation != null && invitation.maxUses > 0 && invitation.usedCount >= invitation.maxUses) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.EXHAUSTED,
                family = family,
                invitation = invitation,
                capacity = capacity,
                title = "Invitación ya utilizada",
                message = "Esta invitación alcanzó el máximo de usos permitido y no puede reutilizarse."
            )
        }
        if (capacity.isFull) {
            return InvitationPreviewResult(
                status = InviteValidationStatus.FAMILY_FULL,
                family = family,
                invitation = invitation,
                capacity = capacity,
                title = FULL_FAMILY_TITLE,
                message = FULL_FAMILY_MESSAGE
            )
        }
        return InvitationPreviewResult(
            status = InviteValidationStatus.VALID,
            family = family,
            invitation = invitation,
            capacity = capacity,
            title = "Invitación válida",
            message = "Puedes unirte a ${family.name}. Espacios disponibles: ${capacity.availableSpaces} de ${capacity.maxMembers}."
        )
    }

    fun isAdminRole(role: String): Boolean = role == ROLE_ADMIN

    fun roleDisplayLabel(role: String): String = when (role) {
        ROLE_ADMIN -> "Administrador designado"
        ROLE_MEMBER_READONLY -> "Integrante (Solo lectura)"
        else -> "Integrante de familia"
    }

    fun canManageFamilySettings(actorRole: String): Boolean = isAdminRole(actorRole)

    fun canManageInvitations(actorRole: String): Boolean = isAdminRole(actorRole)

    /**
     * Evalúa cambios de rol respetando la jerarquía protegida:
     * - Nadie modifica su propio rol ni al creador/propietario principal.
     * - Designar un administrador adicional requiere ser Administrador Principal o tener `familyManageAdmins`.
     * - Retirar la administración a otro administrador está reservado al Administrador Principal.
     */
    fun canChangeMemberRole(
        family: Family,
        actorMember: FamilyMember?,
        actorUid: String,
        target: FamilyMember,
        newRole: String
    ): Boolean {
        val actorCtx = FamilyPermissionsPolicy.resolveEffectivePermissions(family, actorMember)
        if (actorCtx.isSuspended) return false
        if (target.uid.isBlank() || target.uid == actorUid) return false
        if (newRole !in setOf(ROLE_ADMIN, ROLE_MEMBER_CAREGIVER, ROLE_MEMBER_READONLY)) return false
        if (target.role == newRole) return false
        if (FamilySuccessionPolicy.isOwner(family, target.uid) || FamilySuccessionPolicy.isCreator(family, target.uid)) {
            return false
        }
        return when {
            newRole == ROLE_ADMIN ->
                FamilyPermissionsPolicy.canDesignateAdmin(family, actorMember, target, actorUid)
            target.role == ROLE_ADMIN ->
                FamilyPermissionsPolicy.canRevokeAdmin(family, actorMember, target, actorUid)
            else ->
                actorCtx.isPrimaryAdmin ||
                    actorCtx.permissions.familyManageMembers ||
                    actorCtx.permissions.familyManagePermissions
        }
    }

    /** Compatibilidad heredada cuando solo se pasa actorRole sin objeto FamilyMember. */
    fun canChangeMemberRole(
        family: Family,
        actorUid: String,
        actorRole: String,
        target: FamilyMember,
        newRole: String
    ): Boolean {
        if (!isAdminRole(actorRole)) return false
        if (target.uid.isBlank() || target.uid == actorUid) return false
        if (newRole !in setOf(ROLE_ADMIN, ROLE_MEMBER_CAREGIVER, ROLE_MEMBER_READONLY)) return false
        if (target.role == newRole) return false
        if (FamilySuccessionPolicy.isOwner(family, target.uid) || FamilySuccessionPolicy.isCreator(family, target.uid)) {
            return false
        }
        if (target.role == ROLE_ADMIN && newRole != ROLE_ADMIN) {
            return FamilySuccessionPolicy.isOwner(family, actorUid)
        }
        return true
    }

    /**
     * Detecta si una familia antigua necesita migración compatible para recibir
     * publicId, token/enlace exclusivo y campos de capacidad sin perder datos previos.
     */
    fun needsLegacyMigration(family: Family, actualMemberCount: Int): Boolean {
        if (family.familyId.isBlank()) return false
        if (family.publicId.isBlank()) return true
        if (family.inviteCode.isBlank() || family.inviteCode == family.familyId) return true
        if (family.inviteToken.isBlank() || family.inviteToken == family.familyId) return true
        if (family.inviteLink.isBlank()) return true
        if (family.maxMembers !in MIN_MEMBERS_LIMIT..MAX_MEMBERS_LIMIT) return true
        if (actualMemberCount >= 0 && family.activeMemberCount != actualMemberCount) return true
        return false
    }

    private fun randomFromAlphabet(length: Int): String = buildString(length) {
        repeat(length) {
            append(SAFE_ALPHABET[secureRandom.nextInt(SAFE_ALPHABET.length)])
        }
    }
}
