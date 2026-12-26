package com.feliz.medfamilia.data.model

enum class FamilyPermissionProfile(val label: String, val description: String) {
    PRIMARY_ADMIN(
        "Administrador principal",
        "Control total de la familia, administradores designados, permisos, políticas e incorporación de tratamientos."
    ),
    DESIGNATED_ADMIN(
        "Administrador designado",
        "Administra integrantes, solicitudes de tratamientos, inventarios y compras según las facultades concedidas por el administrador principal."
    ),
    READ_ONLY(
        "Solo lectura",
        "Puede consultar información autorizada, pero no modificar ni registrar acciones."
    ),
    OPERATIONAL(
        "Perfil operativo",
        "Puede ejecutar tareas cotidianas (tomas, compras, stock y tratamientos activos) sin administración ni borrados."
    ),
    CUSTOM(
        "Perfil personalizado",
        "Combinación individual de permisos activados módulo por módulo."
    )
}

/**
 * Matriz granular de permisos por integrante dentro de una familia específica.
 * Nota Firestore: no usar prefijo `is` en nombres de propiedades para evitar ambigüedad JavaBean.
 */
data class FamilyPermissions(
    // A. Módulo de Medicamentos
    val medView: Boolean = true,
    val medCreate: Boolean = false,
    val medEdit: Boolean = false,
    val medDelete: Boolean = false,
    val medViewHistory: Boolean = true,
    val medMarkTaken: Boolean = false,
    val medMarkNotTaken: Boolean = false,
    val medRevertAdministration: Boolean = false,
    val medScheduleReminders: Boolean = false,
    val medEditSchedulesAndDoses: Boolean = false,

    // B. Módulo de Tratamientos
    val treatView: Boolean = true,
    val treatCreate: Boolean = false,
    val treatEdit: Boolean = false,
    val treatDelete: Boolean = false,
    val treatLinkToFamily: Boolean = false,
    val treatAssignMembers: Boolean = false,
    val treatRecordCompliance: Boolean = false,
    val treatEditCompliance: Boolean = false,
    val treatFinalize: Boolean = false,
    val treatViewHistory: Boolean = true,
    val treatApproveRequests: Boolean = false,
    val treatRejectRequests: Boolean = false,

    // C. Módulo de Inventario y Stock
    val stockView: Boolean = true,
    val stockCreateProduct: Boolean = false,
    val stockEditProduct: Boolean = false,
    val stockDeleteProduct: Boolean = false,
    val stockIncrease: Boolean = false,
    val stockDecrease: Boolean = false,
    val stockRegisterIn: Boolean = false,
    val stockRegisterOut: Boolean = false,
    val stockAdjustQuantities: Boolean = false,
    val stockViewMovements: Boolean = true,

    // D. Módulo de Listas de Compras
    val shopView: Boolean = true,
    val shopCreateList: Boolean = false,
    val shopAddItem: Boolean = false,
    val shopEditItem: Boolean = false,
    val shopDeleteItem: Boolean = false,
    val shopMarkPurchased: Boolean = false,
    val shopEditQuantities: Boolean = false,
    val shopDeleteList: Boolean = false,
    val shopViewHistory: Boolean = true,

    // E. Otros Módulos y Administración Familiar
    val patientsView: Boolean = true,
    val patientsManage: Boolean = false,
    val appointmentsView: Boolean = true,
    val appointmentsManage: Boolean = false,
    val reportsView: Boolean = true,
    val reportsExportAndSchedule: Boolean = false,
    val chatParticipate: Boolean = false,
    val familyViewMembers: Boolean = true,
    val familyManageMembers: Boolean = false,
    val familyManageAdmins: Boolean = false,
    val familyManageInvites: Boolean = false,
    val familyManageSettings: Boolean = false,
    val familyManagePermissions: Boolean = false,
    val familyViewAuditLog: Boolean = false,

    // F. Módulo de Terapias
    val therapyView: Boolean = true,
    val therapyCreate: Boolean = false,
    val therapyEdit: Boolean = false,
    val therapyDelete: Boolean = false,
    val therapyScheduleSessions: Boolean = false,
    val therapyMarkCompleted: Boolean = false,
    val therapyMarkNotCompleted: Boolean = false,
    val therapyRevertSession: Boolean = false,
    val therapyViewCosts: Boolean = true,
    val therapyManagePayments: Boolean = false,
    val therapyGenerateReports: Boolean = false
) {
    fun countEnabled(): Int = toBooleanMap().values.count { it }

    fun totalCount(): Int = toBooleanMap().size

    fun toBooleanMap(): Map<String, Boolean> = mapOf(
        "medView" to medView,
        "medCreate" to medCreate,
        "medEdit" to medEdit,
        "medDelete" to medDelete,
        "medViewHistory" to medViewHistory,
        "medMarkTaken" to medMarkTaken,
        "medMarkNotTaken" to medMarkNotTaken,
        "medRevertAdministration" to medRevertAdministration,
        "medScheduleReminders" to medScheduleReminders,
        "medEditSchedulesAndDoses" to medEditSchedulesAndDoses,
        "treatView" to treatView,
        "treatCreate" to treatCreate,
        "treatEdit" to treatEdit,
        "treatDelete" to treatDelete,
        "treatLinkToFamily" to treatLinkToFamily,
        "treatAssignMembers" to treatAssignMembers,
        "treatRecordCompliance" to treatRecordCompliance,
        "treatEditCompliance" to treatEditCompliance,
        "treatFinalize" to treatFinalize,
        "treatViewHistory" to treatViewHistory,
        "treatApproveRequests" to treatApproveRequests,
        "treatRejectRequests" to treatRejectRequests,
        "stockView" to stockView,
        "stockCreateProduct" to stockCreateProduct,
        "stockEditProduct" to stockEditProduct,
        "stockDeleteProduct" to stockDeleteProduct,
        "stockIncrease" to stockIncrease,
        "stockDecrease" to stockDecrease,
        "stockRegisterIn" to stockRegisterIn,
        "stockRegisterOut" to stockRegisterOut,
        "stockAdjustQuantities" to stockAdjustQuantities,
        "stockViewMovements" to stockViewMovements,
        "shopView" to shopView,
        "shopCreateList" to shopCreateList,
        "shopAddItem" to shopAddItem,
        "shopEditItem" to shopEditItem,
        "shopDeleteItem" to shopDeleteItem,
        "shopMarkPurchased" to shopMarkPurchased,
        "shopEditQuantities" to shopEditQuantities,
        "shopDeleteList" to shopDeleteList,
        "shopViewHistory" to shopViewHistory,
        "patientsView" to patientsView,
        "patientsManage" to patientsManage,
        "appointmentsView" to appointmentsView,
        "appointmentsManage" to appointmentsManage,
        "reportsView" to reportsView,
        "reportsExportAndSchedule" to reportsExportAndSchedule,
        "chatParticipate" to chatParticipate,
        "familyViewMembers" to familyViewMembers,
        "familyManageMembers" to familyManageMembers,
        "familyManageAdmins" to familyManageAdmins,
        "familyManageInvites" to familyManageInvites,
        "familyManageSettings" to familyManageSettings,
        "familyManagePermissions" to familyManagePermissions,
        "familyViewAuditLog" to familyViewAuditLog,
        "therapyView" to therapyView,
        "therapyCreate" to therapyCreate,
        "therapyEdit" to therapyEdit,
        "therapyDelete" to therapyDelete,
        "therapyScheduleSessions" to therapyScheduleSessions,
        "therapyMarkCompleted" to therapyMarkCompleted,
        "therapyMarkNotCompleted" to therapyMarkNotCompleted,
        "therapyRevertSession" to therapyRevertSession,
        "therapyViewCosts" to therapyViewCosts,
        "therapyManagePayments" to therapyManagePayments,
        "therapyGenerateReports" to therapyGenerateReports
    )

    companion object {
        fun fullPersonal(): FamilyPermissions = primaryAdmin()

        fun primaryAdmin(): FamilyPermissions = FamilyPermissions(
            medView = true, medCreate = true, medEdit = true, medDelete = true,
            medViewHistory = true, medMarkTaken = true, medMarkNotTaken = true,
            medRevertAdministration = true, medScheduleReminders = true, medEditSchedulesAndDoses = true,
            treatView = true, treatCreate = true, treatEdit = true, treatDelete = true,
            treatLinkToFamily = true, treatAssignMembers = true, treatRecordCompliance = true,
            treatEditCompliance = true, treatFinalize = true, treatViewHistory = true,
            treatApproveRequests = true, treatRejectRequests = true,
            stockView = true, stockCreateProduct = true, stockEditProduct = true, stockDeleteProduct = true,
            stockIncrease = true, stockDecrease = true, stockRegisterIn = true, stockRegisterOut = true,
            stockAdjustQuantities = true, stockViewMovements = true,
            shopView = true, shopCreateList = true, shopAddItem = true, shopEditItem = true,
            shopDeleteItem = true, shopMarkPurchased = true, shopEditQuantities = true,
            shopDeleteList = true, shopViewHistory = true,
            patientsView = true, patientsManage = true,
            appointmentsView = true, appointmentsManage = true,
            reportsView = true, reportsExportAndSchedule = true,
            chatParticipate = true, familyViewMembers = true,
            familyManageMembers = true, familyManageAdmins = true,
            familyManageInvites = true, familyManageSettings = true,
            familyManagePermissions = true, familyViewAuditLog = true,
            therapyView = true, therapyCreate = true, therapyEdit = true, therapyDelete = true,
            therapyScheduleSessions = true, therapyMarkCompleted = true, therapyMarkNotCompleted = true,
            therapyRevertSession = true, therapyViewCosts = true, therapyManagePayments = true,
            therapyGenerateReports = true
        )

        fun readOnly(): FamilyPermissions = FamilyPermissions(
            medView = true, medViewHistory = true,
            treatView = true, treatViewHistory = true,
            stockView = true, stockViewMovements = true,
            shopView = true, shopViewHistory = true,
            patientsView = true, appointmentsView = true,
            reportsView = true, chatParticipate = false,
            familyViewMembers = true,
            therapyView = true, therapyViewCosts = true
        )

        fun operational(): FamilyPermissions = FamilyPermissions(
            medView = true, medCreate = true, medEdit = true, medDelete = false,
            medViewHistory = true, medMarkTaken = true, medMarkNotTaken = true,
            medRevertAdministration = true, medScheduleReminders = true, medEditSchedulesAndDoses = true,
            treatView = true, treatCreate = true, treatEdit = true, treatDelete = false,
            treatLinkToFamily = true, treatAssignMembers = true, treatRecordCompliance = true,
            treatEditCompliance = true, treatFinalize = false, treatViewHistory = true,
            stockView = true, stockCreateProduct = true, stockEditProduct = true, stockDeleteProduct = false,
            stockIncrease = true, stockDecrease = true, stockRegisterIn = true, stockRegisterOut = true,
            stockAdjustQuantities = true, stockViewMovements = true,
            shopView = true, shopCreateList = true, shopAddItem = true, shopEditItem = true,
            shopDeleteItem = true, shopMarkPurchased = true, shopEditQuantities = true,
            shopDeleteList = false, shopViewHistory = true,
            patientsView = true, patientsManage = true,
            appointmentsView = true, appointmentsManage = true,
            reportsView = true, reportsExportAndSchedule = true,
            chatParticipate = true, familyViewMembers = true,
            familyManageInvites = false, familyManageSettings = false,
            familyManagePermissions = false, familyViewAuditLog = false,
            therapyView = true, therapyCreate = true, therapyEdit = true, therapyDelete = false,
            therapyScheduleSessions = true, therapyMarkCompleted = true, therapyMarkNotCompleted = true,
            therapyRevertSession = true, therapyViewCosts = true, therapyManagePayments = true,
            therapyGenerateReports = true
        )

        /** Preset para Administrador Designado: facultades configurables sin auto-delegación de administradores ni permisos protegidos. */
        fun designatedAdmin(): FamilyPermissions = operational().copy(
            medDelete = true,
            treatDelete = true,
            treatFinalize = true,
            treatApproveRequests = true,
            treatRejectRequests = true,
            stockDeleteProduct = true,
            shopDeleteList = true,
            therapyDelete = true,
            familyManageMembers = true,
            familyManageInvites = true,
            familyManageSettings = true,
            familyViewAuditLog = true,
            familyManageAdmins = false,
            familyManagePermissions = false
        )

        /** Delegated admin preset for legacy role='admin' members who aren't the creator/owner. */
        fun legacyAdmin(): FamilyPermissions = designatedAdmin()
    }
}

data class EffectiveFamilyPermissionContext(
    val familyId: String,
    val familyName: String = "",
    val uid: String,
    val profile: FamilyPermissionProfile,
    val effectiveRole: String,
    val permissions: FamilyPermissions,
    val isSuspended: Boolean = false,
    val suspendedUntil: Long? = null,
    val suspendedReason: String = "",
    val isCreator: Boolean = false,
    val isOwner: Boolean = false,
    val isPrimaryAdmin: Boolean = false
)

enum class PermissionModuleCategory(val title: String) {
    MEDICATIONS("Módulo de Medicamentos"),
    TREATMENTS("Módulo de Tratamientos"),
    INVENTORY("Módulo de Inventario y Stock"),
    SHOPPING("Módulo de Listas de Compras"),
    THERAPIES("Módulo de Terapias"),
    OTHER_AND_FAMILY("Pacientes, Citas, Chat y Administración")
}

data class PermissionDescriptor(
    val key: String,
    val label: String,
    val description: String,
    val category: PermissionModuleCategory,
    val sensitive: Boolean = false,
    val getter: (FamilyPermissions) -> Boolean,
    val setter: (FamilyPermissions, Boolean) -> FamilyPermissions
)
