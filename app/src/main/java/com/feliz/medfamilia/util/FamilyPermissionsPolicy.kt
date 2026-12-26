package com.feliz.medfamilia.util

import com.feliz.medfamilia.data.model.EffectiveFamilyPermissionContext
import com.feliz.medfamilia.data.model.Family
import com.feliz.medfamilia.data.model.FamilyMember
import com.feliz.medfamilia.data.model.FamilyPermissionProfile
import com.feliz.medfamilia.data.model.FamilyPermissions
import com.feliz.medfamilia.data.model.PermissionDescriptor
import com.feliz.medfamilia.data.model.PermissionModuleCategory
import com.feliz.medfamilia.data.model.Therapy
import com.feliz.medfamilia.data.model.TherapyStatus
import com.feliz.medfamilia.data.model.Treatment

/**
 * Motor puro de resolución y validación de permisos granulares por familia.
 *
 * Garantías clave:
 * 1. Los permisos son independientes por cada familia.
 * 2. El creador y el propietario principal siempre conservan acceso administrativo completo.
 * 3. Ningún integrante puede modificar sus propios privilegios ni alterar los del creador.
 * 4. La suspensión temporal bloquea modificaciones/acciones conservando la matriz guardada.
 */
object FamilyPermissionsPolicy {

    fun isPrimaryAdmin(family: Family, uid: String): Boolean =
        uid.isNotBlank() && (
            FamilySuccessionPolicy.isCreator(family, uid) ||
                FamilySuccessionPolicy.isOwner(family, uid)
            )

    fun isSuspended(
        family: Family,
        member: FamilyMember?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (member == null) return false
        if (isPrimaryAdmin(family, member.uid)) return false
        if (!member.permissionsSuspended) return false
        val until = member.suspendedUntil
        return until == null || until <= 0L || nowMillis < until
    }

    fun presetFor(profile: FamilyPermissionProfile): FamilyPermissions = when (profile) {
        FamilyPermissionProfile.PRIMARY_ADMIN -> FamilyPermissions.primaryAdmin()
        FamilyPermissionProfile.DESIGNATED_ADMIN -> FamilyPermissions.designatedAdmin()
        FamilyPermissionProfile.READ_ONLY -> FamilyPermissions.readOnly()
        FamilyPermissionProfile.OPERATIONAL -> FamilyPermissions.operational()
        FamilyPermissionProfile.CUSTOM -> FamilyPermissions.readOnly()
    }

    fun defaultPermissionsForLegacyRole(role: String): Pair<FamilyPermissionProfile, FamilyPermissions> = when (role) {
        FamilyGovernancePolicy.ROLE_ADMIN -> FamilyPermissionProfile.DESIGNATED_ADMIN to FamilyPermissions.legacyAdmin()
        FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER -> FamilyPermissionProfile.OPERATIONAL to FamilyPermissions.operational()
        FamilyGovernancePolicy.ROLE_MEMBER_READONLY -> FamilyPermissionProfile.READ_ONLY to FamilyPermissions.readOnly()
        else -> FamilyPermissionProfile.READ_ONLY to FamilyPermissions.readOnly()
    }

    fun detectMatchingProfile(permissions: FamilyPermissions): FamilyPermissionProfile = when (permissions) {
        FamilyPermissions.primaryAdmin() -> FamilyPermissionProfile.PRIMARY_ADMIN
        FamilyPermissions.designatedAdmin() -> FamilyPermissionProfile.DESIGNATED_ADMIN
        FamilyPermissions.readOnly() -> FamilyPermissionProfile.READ_ONLY
        FamilyPermissions.operational() -> FamilyPermissionProfile.OPERATIONAL
        else -> FamilyPermissionProfile.CUSTOM
    }

    fun profileFromString(raw: String, fallbackRole: String): FamilyPermissionProfile {
        return FamilyPermissionProfile.entries.firstOrNull { it.name == raw }
            ?: defaultPermissionsForLegacyRole(fallbackRole).first
    }

    /**
     * Deriva el rol base compatible con Firestore Security Rules (`admin`, `cuidador`, `readonly`)
     * a partir de la matriz de permisos configurada.
     */
    fun deriveLegacyRole(
        family: Family,
        uid: String,
        profile: FamilyPermissionProfile,
        permissions: FamilyPermissions
    ): String {
        if (isPrimaryAdmin(family, uid)) return FamilyGovernancePolicy.ROLE_ADMIN
        if (profile == FamilyPermissionProfile.PRIMARY_ADMIN ||
            profile == FamilyPermissionProfile.DESIGNATED_ADMIN ||
            permissions.familyManageAdmins ||
            permissions.familyManageMembers ||
            permissions.familyManageSettings ||
            permissions.familyManageInvites ||
            permissions.familyManagePermissions ||
            permissions.treatApproveRequests ||
            permissions.treatRejectRequests
        ) {
            return FamilyGovernancePolicy.ROLE_ADMIN
        }
        val hasAnyWriteOrAction = permissions.medCreate || permissions.medEdit || permissions.medDelete ||
            permissions.medMarkTaken || permissions.medMarkNotTaken || permissions.medRevertAdministration ||
            permissions.medScheduleReminders || permissions.medEditSchedulesAndDoses ||
            permissions.treatCreate || permissions.treatEdit || permissions.treatDelete ||
            permissions.treatLinkToFamily || permissions.treatAssignMembers ||
            permissions.treatRecordCompliance || permissions.treatEditCompliance || permissions.treatFinalize ||
            permissions.stockCreateProduct || permissions.stockEditProduct || permissions.stockDeleteProduct ||
            permissions.stockIncrease || permissions.stockDecrease || permissions.stockRegisterIn ||
            permissions.stockRegisterOut || permissions.stockAdjustQuantities ||
            permissions.shopCreateList || permissions.shopAddItem || permissions.shopEditItem ||
            permissions.shopDeleteItem || permissions.shopMarkPurchased || permissions.shopEditQuantities ||
            permissions.shopDeleteList || permissions.patientsManage || permissions.appointmentsManage ||
            permissions.reportsExportAndSchedule || permissions.chatParticipate ||
            permissions.therapyCreate || permissions.therapyEdit || permissions.therapyDelete ||
            permissions.therapyScheduleSessions || permissions.therapyMarkCompleted ||
            permissions.therapyMarkNotCompleted || permissions.therapyRevertSession ||
            permissions.therapyManagePayments || permissions.therapyGenerateReports
        return if (hasAnyWriteOrAction) FamilyGovernancePolicy.ROLE_MEMBER_CAREGIVER
        else FamilyGovernancePolicy.ROLE_MEMBER_READONLY
    }

    /**
     * Convierte un bloque de permisos a solo lectura temporal sin destruir la configuración almacenada.
     */
    fun applySuspensionMask(stored: FamilyPermissions): FamilyPermissions = FamilyPermissions(
        medView = stored.medView,
        medViewHistory = stored.medViewHistory,
        treatView = stored.treatView,
        treatViewHistory = stored.treatViewHistory,
        stockView = stored.stockView,
        stockViewMovements = stored.stockViewMovements,
        shopView = stored.shopView,
        shopViewHistory = stored.shopViewHistory,
        patientsView = stored.patientsView,
        appointmentsView = stored.appointmentsView,
        reportsView = stored.reportsView,
        familyViewMembers = stored.familyViewMembers,
        therapyView = stored.therapyView,
        therapyViewCosts = stored.therapyViewCosts
    )

    fun resolveEffectivePermissions(
        family: Family?,
        member: FamilyMember?,
        nowMillis: Long = System.currentTimeMillis()
    ): EffectiveFamilyPermissionContext {
        if (family == null || member == null) {
            return EffectiveFamilyPermissionContext(
                familyId = family?.familyId.orEmpty(),
                familyName = family?.name.orEmpty(),
                uid = member?.uid.orEmpty(),
                profile = FamilyPermissionProfile.READ_ONLY,
                effectiveRole = FamilyGovernancePolicy.ROLE_MEMBER_READONLY,
                permissions = FamilyPermissions.readOnly()
            )
        }

        val creator = FamilySuccessionPolicy.isCreator(family, member.uid)
        val owner = FamilySuccessionPolicy.isOwner(family, member.uid)
        val primary = creator || owner
        if (primary) {
            return EffectiveFamilyPermissionContext(
                familyId = family.familyId,
                familyName = family.name,
                uid = member.uid,
                profile = FamilyPermissionProfile.PRIMARY_ADMIN,
                effectiveRole = FamilyGovernancePolicy.ROLE_ADMIN,
                permissions = FamilyPermissions.primaryAdmin(),
                isSuspended = false,
                isCreator = creator,
                isOwner = owner,
                isPrimaryAdmin = true
            )
        }

        val (legacyProfile, legacyPerms) = defaultPermissionsForLegacyRole(member.role)
        val storedPerms = member.permissions ?: legacyPerms
        val storedProfile = if (member.permissionProfile.isNotBlank()) {
            profileFromString(member.permissionProfile, member.role)
        } else {
            legacyProfile
        }
        val suspended = isSuspended(family, member, nowMillis)
        val effectivePerms = if (suspended) applySuspensionMask(storedPerms) else storedPerms
        val effectiveRole = if (suspended) {
            FamilyGovernancePolicy.ROLE_MEMBER_READONLY
        } else {
            deriveLegacyRole(family, member.uid, storedProfile, storedPerms)
        }

        return EffectiveFamilyPermissionContext(
            familyId = family.familyId,
            familyName = family.name,
            uid = member.uid,
            profile = storedProfile,
            effectiveRole = effectiveRole,
            permissions = effectivePerms,
            isSuspended = suspended,
            suspendedUntil = member.suspendedUntil,
            suspendedReason = member.suspendedReason,
            isCreator = false,
            isOwner = false,
            isPrimaryAdmin = false
        )
    }

    fun isDesignatedAdmin(
        family: Family?,
        member: FamilyMember?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (family == null || member == null) return false
        val ctx = resolveEffectivePermissions(family, member, nowMillis)
        return !ctx.isPrimaryAdmin && !ctx.isSuspended && (
            member.role == FamilyGovernancePolicy.ROLE_ADMIN ||
                ctx.profile == FamilyPermissionProfile.DESIGNATED_ADMIN
            )
    }

    fun canDesignateAdmin(
        family: Family,
        actorMember: FamilyMember?,
        targetMember: FamilyMember,
        actorUid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (actorUid.isBlank() || targetMember.uid.isBlank() || actorUid == targetMember.uid) return false
        if (isPrimaryAdmin(family, targetMember.uid)) return false
        val actorCtx = resolveEffectivePermissions(family, actorMember, nowMillis)
        if (actorCtx.isSuspended) return false
        return actorCtx.isPrimaryAdmin || actorCtx.permissions.familyManageAdmins
    }

    fun canRevokeAdmin(
        family: Family,
        actorMember: FamilyMember?,
        targetMember: FamilyMember,
        actorUid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (actorUid.isBlank() || targetMember.uid.isBlank() || actorUid == targetMember.uid) return false
        if (isPrimaryAdmin(family, targetMember.uid)) return false
        val actorCtx = resolveEffectivePermissions(family, actorMember, nowMillis)
        if (actorCtx.isSuspended) return false
        return actorCtx.isPrimaryAdmin
    }

    /**
     * Solo el creador, propietario o un miembro con `familyManagePermissions` puede administrar permisos
     * de otros integrantes, nunca de sí mismo ni del creador/propietario.
     */
    fun canManageMemberPermissions(
        family: Family,
        actorMember: FamilyMember?,
        targetMember: FamilyMember,
        actorUid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (actorUid.isBlank() || targetMember.uid.isBlank()) return false
        if (actorUid == targetMember.uid) return false
        if (isPrimaryAdmin(family, targetMember.uid)) return false
        val actorCtx = resolveEffectivePermissions(family, actorMember, nowMillis)
        if (actorCtx.isSuspended) return false
        return actorCtx.isPrimaryAdmin || actorCtx.permissions.familyManagePermissions
    }

    fun canGrantAdministrativePermission(
        family: Family,
        actorUid: String
    ): Boolean = isPrimaryAdmin(family, actorUid)

    fun enforceNoUnauthorizedEscalation(
        family: Family,
        actorUid: String,
        requestedProfile: FamilyPermissionProfile,
        requestedPerms: FamilyPermissions
    ): Pair<FamilyPermissionProfile, FamilyPermissions> {
        if (isPrimaryAdmin(family, actorUid)) {
            return requestedProfile to requestedPerms
        }
        // Un administrador designado no puede otorgar privilegios protegidos (gestionar permisos, nombrar administradores o perfil Principal).
        val sanitized = requestedPerms.copy(
            familyManagePermissions = false,
            familyManageAdmins = false
        )
        val safeProfile = if (requestedProfile == FamilyPermissionProfile.PRIMARY_ADMIN) {
            detectMatchingProfile(sanitized)
        } else {
            requestedProfile
        }
        return safeProfile to sanitized
    }

    fun summarizePermissionDiff(
        before: FamilyPermissions,
        after: FamilyPermissions
    ): Pair<String, String> {
        val beforeMap = before.toBooleanMap()
        val afterMap = after.toBooleanMap()
        val changedKeys = afterMap.keys.filter { beforeMap[it] != afterMap[it] }
        if (changedKeys.isEmpty()) return "sin cambios" to "sin cambios"
        val enabled = changedKeys.filter { afterMap[it] == true }.map { labelForKey(it) }
        val disabled = changedKeys.filter { afterMap[it] == false }.map { labelForKey(it) }
        val beforeSummary = "${before.countEnabled()}/${before.totalCount()} activos"
        val afterSummary = buildString {
            append("${after.countEnabled()}/${after.totalCount()} activos")
            if (enabled.isNotEmpty()) append(" | +${enabled.joinToString(", ")}")
            if (disabled.isNotEmpty()) append(" | -${disabled.joinToString(", ")}")
        }.take(280)
        return beforeSummary to afterSummary
    }

    fun labelForKey(key: String): String =
        allDescriptors.firstOrNull { it.key == key }?.label ?: key

    /**
     * Determina si un usuario debe recibir recordatorios/alarmas locales en su dispositivo
     * para un tratamiento dado (privado o compartido en familia), evaluando estado, permisos
     * y asignacion de participantes.
     */
    fun shouldReceiveTreatmentReminders(
        family: Family?,
        member: FamilyMember?,
        treatment: Treatment,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (uid.isBlank()) return false
        if (!RecordVisibility.isActive(treatment) || !treatment.estado.equals("Activo", ignoreCase = true)) {
            return false
        }
        if (treatment.familyId.isBlank()) {
            val owner = TreatmentPolicies.ownerId(treatment)
            return owner.isBlank() || owner == uid
        }
        if (family == null || member == null || family.deleted) return false
        val ctx = resolveEffectivePermissions(family, member, nowMillis)
        if (ctx.isSuspended) return false
        val hasPerm = ctx.isPrimaryAdmin ||
            ctx.permissions.medScheduleReminders ||
            ctx.permissions.medView ||
            ctx.permissions.treatView
        if (!hasPerm) return false
        if (treatment.assignedMemberUids.isEmpty()) return true
        return uid in treatment.assignedMemberUids ||
            ctx.isPrimaryAdmin ||
            TreatmentPolicies.ownerId(treatment) == uid
    }

    /**
     * Filtra los destinatarios familiares que deben recibir alertas y notificaciones de eventos
     * de un tratamiento o medicamento compartido, respetando permisos y relaciones de participacion.
     */
    fun filterAuthorizedNotificationRecipients(
        family: Family?,
        members: List<FamilyMember>,
        treatment: Treatment?,
        actorUid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<FamilyMember> {
        if (family == null || family.deleted) return emptyList()
        return members.filter { member ->
            if (member.uid.isBlank() || member.uid == actorUid) return@filter false
            val ctx = resolveEffectivePermissions(family, member, nowMillis)
            if (ctx.isSuspended) return@filter false
            val canViewOrReceive = ctx.isPrimaryAdmin ||
                ctx.permissions.treatView ||
                ctx.permissions.medView ||
                ctx.permissions.medScheduleReminders
            if (!canViewOrReceive) return@filter false
            if (treatment == null || treatment.assignedMemberUids.isEmpty()) {
                true
            } else {
                member.uid in treatment.assignedMemberUids ||
                    ctx.isPrimaryAdmin ||
                    TreatmentPolicies.ownerId(treatment) == member.uid
            }
        }.distinctBy { it.uid }
    }

    fun shouldReceiveTherapyReminders(
        family: Family?,
        member: FamilyMember?,
        therapy: Therapy,
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (uid.isBlank() || therapy.archived || therapy.deletedAt != null) return false
        if (!therapy.status.equals(TherapyStatus.ACTIVE.name, ignoreCase = true) &&
            !therapy.status.equals(TherapyStatus.ACTIVE.label, ignoreCase = true)
        ) {
            return false
        }
        val owner = therapy.ownerId.ifBlank { therapy.createdBy.ifBlank { therapy.userId } }
        if (therapy.familyId.isBlank()) {
            return owner.isBlank() || owner == uid
        }
        if (family == null || member == null || family.deleted) return false
        val ctx = resolveEffectivePermissions(family, member, nowMillis)
        if (ctx.isSuspended) return false
        if (!ctx.isPrimaryAdmin && !ctx.permissions.therapyView) return false
        if (therapy.assignedMemberUids.isEmpty()) return true
        return uid in therapy.assignedMemberUids || ctx.isPrimaryAdmin || owner == uid
    }

    fun filterAuthorizedTherapyRecipients(
        family: Family?,
        members: List<FamilyMember>,
        therapy: Therapy?,
        actorUid: String,
        requiresCostView: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): List<FamilyMember> {
        if (family == null || family.deleted) return emptyList()
        return members.filter { member ->
            if (member.uid.isBlank() || member.uid == actorUid) return@filter false
            val ctx = resolveEffectivePermissions(family, member, nowMillis)
            if (ctx.isSuspended) return@filter false
            val canView = ctx.isPrimaryAdmin || (ctx.permissions.therapyView && (!requiresCostView || ctx.permissions.therapyViewCosts))
            if (!canView) return@filter false
            if (therapy == null || therapy.assignedMemberUids.isEmpty()) {
                true
            } else {
                val owner = therapy.ownerId.ifBlank { therapy.createdBy.ifBlank { therapy.userId } }
                member.uid in therapy.assignedMemberUids || ctx.isPrimaryAdmin || owner == member.uid
            }
        }.distinctBy { it.uid }
    }

    val allDescriptors: List<PermissionDescriptor> = listOf(
        // A. Medicamentos
        PermissionDescriptor("medView", "Ver medicamentos", "Consultar listado y detalles de medicamentos familiares", PermissionModuleCategory.MEDICATIONS, false, { it.medView }, { p, v -> p.copy(medView = v) }),
        PermissionDescriptor("medCreate", "Crear medicamentos", "Registrar nuevos medicamentos en la familia", PermissionModuleCategory.MEDICATIONS, false, { it.medCreate }, { p, v -> p.copy(medCreate = v) }),
        PermissionDescriptor("medEdit", "Modificar medicamentos", "Editar nombre, tipo o parámetros de medicamentos", PermissionModuleCategory.MEDICATIONS, false, { it.medEdit }, { p, v -> p.copy(medEdit = v) }),
        PermissionDescriptor("medDelete", "Eliminar medicamentos", "Archivar o retirar medicamentos activos", PermissionModuleCategory.MEDICATIONS, true, { it.medDelete }, { p, v -> p.copy(medDelete = v) }),
        PermissionDescriptor("medViewHistory", "Consultar historial de administración", "Ver fechas, horas y responsables de tomas previas", PermissionModuleCategory.MEDICATIONS, false, { it.medViewHistory }, { p, v -> p.copy(medViewHistory = v) }),
        PermissionDescriptor("medMarkTaken", "Marcar medicamentos como TOMADOS", "Regla especial: permite o impide registrar tomas como administradas", PermissionModuleCategory.MEDICATIONS, true, { it.medMarkTaken }, { p, v -> p.copy(medMarkTaken = v) }),
        PermissionDescriptor("medMarkNotTaken", "Marcar medicamentos como NO TOMADOS", "Regla especial: permite o impide registrar dosis como no tomadas", PermissionModuleCategory.MEDICATIONS, true, { it.medMarkNotTaken }, { p, v -> p.copy(medMarkNotTaken = v) }),
        PermissionDescriptor("medRevertAdministration", "Revertir registros de administración", "Revertir estados TOMADO / NO TOMADO dentro de 24 horas", PermissionModuleCategory.MEDICATIONS, true, { it.medRevertAdministration }, { p, v -> p.copy(medRevertAdministration = v) }),
        PermissionDescriptor("medScheduleReminders", "Programar recordatorios", "Activar o ajustar recordatorios de dosis", PermissionModuleCategory.MEDICATIONS, false, { it.medScheduleReminders }, { p, v -> p.copy(medScheduleReminders = v) }),
        PermissionDescriptor("medEditSchedulesAndDoses", "Modificar horarios y dosis", "Editar planes de dosificación, horas y cantidades", PermissionModuleCategory.MEDICATIONS, true, { it.medEditSchedulesAndDoses }, { p, v -> p.copy(medEditSchedulesAndDoses = v) }),

        // B. Tratamientos
        PermissionDescriptor("treatView", "Consultar tratamientos", "Ver tratamientos activos y compartidos con la familia", PermissionModuleCategory.TREATMENTS, false, { it.treatView }, { p, v -> p.copy(treatView = v) }),
        PermissionDescriptor("treatCreate", "Crear tratamientos", "Crear nuevos tratamientos dentro del grupo familiar", PermissionModuleCategory.TREATMENTS, false, { it.treatCreate }, { p, v -> p.copy(treatCreate = v) }),
        PermissionDescriptor("treatEdit", "Modificar tratamientos", "Editar nombre, descripción, fechas y notas de tratamientos", PermissionModuleCategory.TREATMENTS, false, { it.treatEdit }, { p, v -> p.copy(treatEdit = v) }),
        PermissionDescriptor("treatDelete", "Eliminar tratamientos", "Archivar tratamientos de la familia", PermissionModuleCategory.TREATMENTS, true, { it.treatDelete }, { p, v -> p.copy(treatDelete = v) }),
        PermissionDescriptor("treatLinkToFamily", "Vincular tratamientos a la familia", "Compartir tratamientos con el grupo familiar", PermissionModuleCategory.TREATMENTS, false, { it.treatLinkToFamily }, { p, v -> p.copy(treatLinkToFamily = v) }),
        PermissionDescriptor("treatAssignMembers", "Asignar tratamientos a integrantes", "Designar responsables o pacientes del tratamiento", PermissionModuleCategory.TREATMENTS, false, { it.treatAssignMembers }, { p, v -> p.copy(treatAssignMembers = v) }),
        PermissionDescriptor("treatRecordCompliance", "Registrar cumplimiento", "Registrar avances y sesiones cumplidas", PermissionModuleCategory.TREATMENTS, true, { it.treatRecordCompliance }, { p, v -> p.copy(treatRecordCompliance = v) }),
        PermissionDescriptor("treatEditCompliance", "Modificar registros de cumplimiento", "Corregir o revertir registros de sesiones", PermissionModuleCategory.TREATMENTS, true, { it.treatEditCompliance }, { p, v -> p.copy(treatEditCompliance = v) }),
        PermissionDescriptor("treatFinalize", "Finalizar / suspender tratamientos", "Suspender, reactivar o dar por finalizado un tratamiento", PermissionModuleCategory.TREATMENTS, true, { it.treatFinalize }, { p, v -> p.copy(treatFinalize = v) }),
        PermissionDescriptor("treatApproveRequests", "Aprobar solicitudes de tratamientos", "Aprobar la incorporación de tratamientos compartidos a la familia", PermissionModuleCategory.TREATMENTS, true, { it.treatApproveRequests }, { p, v -> p.copy(treatApproveRequests = v) }),
        PermissionDescriptor("treatRejectRequests", "Rechazar solicitudes de tratamientos", "Rechazar solicitudes de incorporación de tratamientos", PermissionModuleCategory.TREATMENTS, true, { it.treatRejectRequests }, { p, v -> p.copy(treatRejectRequests = v) }),
        PermissionDescriptor("treatViewHistory", "Consultar historial de tratamientos", "Acceder a tratamientos finalizados e historiales", PermissionModuleCategory.TREATMENTS, false, { it.treatViewHistory }, { p, v -> p.copy(treatViewHistory = v) }),

        // C. Inventario y Stock
        PermissionDescriptor("stockView", "Consultar inventario", "Ver existencias y estado de stock familiar", PermissionModuleCategory.INVENTORY, false, { it.stockView }, { p, v -> p.copy(stockView = v) }),
        PermissionDescriptor("stockCreateProduct", "Agregar productos al stock", "Incorporar productos nuevos al inventario", PermissionModuleCategory.INVENTORY, false, { it.stockCreateProduct }, { p, v -> p.copy(stockCreateProduct = v) }),
        PermissionDescriptor("stockEditProduct", "Modificar productos", "Editar datos de productos del inventario", PermissionModuleCategory.INVENTORY, false, { it.stockEditProduct }, { p, v -> p.copy(stockEditProduct = v) }),
        PermissionDescriptor("stockDeleteProduct", "Eliminar productos", "Retirar productos del inventario activo", PermissionModuleCategory.INVENTORY, true, { it.stockDeleteProduct }, { p, v -> p.copy(stockDeleteProduct = v) }),
        PermissionDescriptor("stockIncrease", "Aumentar existencias", "Incrementar stock disponible (reposiciones)", PermissionModuleCategory.INVENTORY, false, { it.stockIncrease }, { p, v -> p.copy(stockIncrease = v) }),
        PermissionDescriptor("stockDecrease", "Disminuir existencias", "Reducir existencias o marcar agotado", PermissionModuleCategory.INVENTORY, false, { it.stockDecrease }, { p, v -> p.copy(stockDecrease = v) }),
        PermissionDescriptor("stockRegisterIn", "Registrar entradas", "Registrar movimientos de ingreso al inventario", PermissionModuleCategory.INVENTORY, false, { it.stockRegisterIn }, { p, v -> p.copy(stockRegisterIn = v) }),
        PermissionDescriptor("stockRegisterOut", "Registrar salidas", "Registrar movimientos de egreso o consumo", PermissionModuleCategory.INVENTORY, false, { it.stockRegisterOut }, { p, v -> p.copy(stockRegisterOut = v) }),
        PermissionDescriptor("stockAdjustQuantities", "Ajustar cantidades exactas", "Establecer manualmente el total en inventario", PermissionModuleCategory.INVENTORY, true, { it.stockAdjustQuantities }, { p, v -> p.copy(stockAdjustQuantities = v) }),
        PermissionDescriptor("stockViewMovements", "Consultar movimientos", "Ver historial de entradas, salidas y ajustes", PermissionModuleCategory.INVENTORY, false, { it.stockViewMovements }, { p, v -> p.copy(stockViewMovements = v) }),

        // D. Listas de Compras
        PermissionDescriptor("shopView", "Consultar listas de compras", "Ver productos pendientes y precios estimados", PermissionModuleCategory.SHOPPING, false, { it.shopView }, { p, v -> p.copy(shopView = v) }),
        PermissionDescriptor("shopCreateList", "Crear listas de compras", "Iniciar y organizar listas familiares", PermissionModuleCategory.SHOPPING, false, { it.shopCreateList }, { p, v -> p.copy(shopCreateList = v) }),
        PermissionDescriptor("shopAddItem", "Agregar productos", "Añadir medicamentos o productos a comprar", PermissionModuleCategory.SHOPPING, false, { it.shopAddItem }, { p, v -> p.copy(shopAddItem = v) }),
        PermissionDescriptor("shopEditItem", "Modificar productos", "Editar nombre, marca, precio o notas", PermissionModuleCategory.SHOPPING, false, { it.shopEditItem }, { p, v -> p.copy(shopEditItem = v) }),
        PermissionDescriptor("shopDeleteItem", "Eliminar productos", "Quitar elementos de la lista de compras", PermissionModuleCategory.SHOPPING, true, { it.shopDeleteItem }, { p, v -> p.copy(shopDeleteItem = v) }),
        PermissionDescriptor("shopMarkPurchased", "Marcar como comprados", "Confirmar recepción de compras y reponer stock", PermissionModuleCategory.SHOPPING, false, { it.shopMarkPurchased }, { p, v -> p.copy(shopMarkPurchased = v) }),
        PermissionDescriptor("shopEditQuantities", "Modificar cantidades", "Cambiar unidades a comprar", PermissionModuleCategory.SHOPPING, false, { it.shopEditQuantities }, { p, v -> p.copy(shopEditQuantities = v) }),
        PermissionDescriptor("shopDeleteList", "Eliminar listas completas", "Ejecutar limpiezas masivas de listas", PermissionModuleCategory.SHOPPING, true, { it.shopDeleteList }, { p, v -> p.copy(shopDeleteList = v) }),
        PermissionDescriptor("shopViewHistory", "Consultar historial de compras", "Ver compras y recepciones confirmadas", PermissionModuleCategory.SHOPPING, false, { it.shopViewHistory }, { p, v -> p.copy(shopViewHistory = v) }),

        // E. Terapias
        PermissionDescriptor("therapyView", "Consultar terapias", "Ver listado, calendario y detalle de terapias familiares", PermissionModuleCategory.THERAPIES, false, { it.therapyView }, { p, v -> p.copy(therapyView = v) }),
        PermissionDescriptor("therapyCreate", "Crear terapias", "Crear nuevas terapias y configurar sesiones", PermissionModuleCategory.THERAPIES, false, { it.therapyCreate }, { p, v -> p.copy(therapyCreate = v) }),
        PermissionDescriptor("therapyEdit", "Modificar terapias", "Editar datos generales, profesional, ubicación o estado", PermissionModuleCategory.THERAPIES, false, { it.therapyEdit }, { p, v -> p.copy(therapyEdit = v) }),
        PermissionDescriptor("therapyDelete", "Eliminar terapias", "Archivar o eliminar terapias del grupo familiar", PermissionModuleCategory.THERAPIES, true, { it.therapyDelete }, { p, v -> p.copy(therapyDelete = v) }),
        PermissionDescriptor("therapyScheduleSessions", "Programar sesiones", "Crear, reprogramar o ajustar horarios de sesiones terapéuticas", PermissionModuleCategory.THERAPIES, false, { it.therapyScheduleSessions }, { p, v -> p.copy(therapyScheduleSessions = v) }),
        PermissionDescriptor("therapyMarkCompleted", "Marcar sesiones realizadas", "Registrar asistencia y notas clínicas de sesiones realizadas", PermissionModuleCategory.THERAPIES, true, { it.therapyMarkCompleted }, { p, v -> p.copy(therapyMarkCompleted = v) }),
        PermissionDescriptor("therapyMarkNotCompleted", "Marcar sesiones no realizadas", "Registrar inasistencias o cancelaciones de sesiones", PermissionModuleCategory.THERAPIES, true, { it.therapyMarkNotCompleted }, { p, v -> p.copy(therapyMarkNotCompleted = v) }),
        PermissionDescriptor("therapyRevertSession", "Revertir registros de sesiones", "Revertir con trazabilidad sesiones marcadas como realizadas o no realizadas", PermissionModuleCategory.THERAPIES, true, { it.therapyRevertSession }, { p, v -> p.copy(therapyRevertSession = v) }),
        PermissionDescriptor("therapyViewCosts", "Consultar costos de terapias", "Visualizar tarifas, balances y montos pendientes", PermissionModuleCategory.THERAPIES, false, { it.therapyViewCosts }, { p, v -> p.copy(therapyViewCosts = v) }),
        PermissionDescriptor("therapyManagePayments", "Registrar pagos de terapias", "Registrar cobros, recibos y abonos financieros", PermissionModuleCategory.THERAPIES, true, { it.therapyManagePayments }, { p, v -> p.copy(therapyManagePayments = v) }),
        PermissionDescriptor("therapyGenerateReports", "Generar reportes de terapias", "Consultar y exportar reportes históricos de terapias", PermissionModuleCategory.THERAPIES, false, { it.therapyGenerateReports }, { p, v -> p.copy(therapyGenerateReports = v) }),

        // F. Otros Módulos y Administración
        PermissionDescriptor("patientsView", "Consultar pacientes", "Ver fichas médicas de pacientes familiares", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.patientsView }, { p, v -> p.copy(patientsView = v) }),
        PermissionDescriptor("patientsManage", "Administrar pacientes", "Crear, editar o archivar fichas de pacientes", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.patientsManage }, { p, v -> p.copy(patientsManage = v) }),
        PermissionDescriptor("appointmentsView", "Consultar citas médicas", "Ver citas médicas compartidas", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.appointmentsView }, { p, v -> p.copy(appointmentsView = v) }),
        PermissionDescriptor("appointmentsManage", "Administrar citas médicas", "Crear, completar o cancelar citas", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.appointmentsManage }, { p, v -> p.copy(appointmentsManage = v) }),
        PermissionDescriptor("reportsView", "Visualizar reportes", "Consultar resúmenes y cumplimiento familiar", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.reportsView }, { p, v -> p.copy(reportsView = v) }),
        PermissionDescriptor("reportsExportAndSchedule", "Exportar y programar reportes", "Generar archivos PNG/PDF y programaciones automáticas", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.reportsExportAndSchedule }, { p, v -> p.copy(reportsExportAndSchedule = v) }),
        PermissionDescriptor("chatParticipate", "Participar en chat familiar", "Enviar mensajes, encuestas o multimedia al chat", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.chatParticipate }, { p, v -> p.copy(chatParticipate = v) }),
        PermissionDescriptor("familyViewMembers", "Consultar integrantes", "Ver miembros e información del grupo", PermissionModuleCategory.OTHER_AND_FAMILY, false, { it.familyViewMembers }, { p, v -> p.copy(familyViewMembers = v) }),
        PermissionDescriptor("familyManageMembers", "Gestionar integrantes", "Incorporar o retirar integrantes operativos de la familia", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyManageMembers }, { p, v -> p.copy(familyManageMembers = v) }),
        PermissionDescriptor("familyManageAdmins", "Designar administradores adicionales (Protegido)", "Facultad protegida: permite designar otros administradores designados (no modifica al principal)", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyManageAdmins }, { p, v -> p.copy(familyManageAdmins = v) }),
        PermissionDescriptor("familyManageInvites", "Gestionar invitaciones", "Crear, compartir, regenerar o revocar códigos y enlaces", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyManageInvites }, { p, v -> p.copy(familyManageInvites = v) }),
        PermissionDescriptor("familyManageSettings", "Configurar familia", "Editar nombre, descripción, políticas e incorporación", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyManageSettings }, { p, v -> p.copy(familyManageSettings = v) }),
        PermissionDescriptor("familyManagePermissions", "Modificar permisos (Protegido)", "Cambiar niveles, permisos individuales y suspensiones", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyManagePermissions }, { p, v -> p.copy(familyManagePermissions = v) }),
        PermissionDescriptor("familyViewAuditLog", "Consultar historial y auditoría", "Acceder al registro completo de actividad familiar", PermissionModuleCategory.OTHER_AND_FAMILY, true, { it.familyViewAuditLog }, { p, v -> p.copy(familyViewAuditLog = v) })
    )
}
