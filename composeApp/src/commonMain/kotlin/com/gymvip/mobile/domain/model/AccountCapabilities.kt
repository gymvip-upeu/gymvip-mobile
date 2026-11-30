package com.gymvip.mobile.domain.model

/** Restricciones de navegación; el servidor vuelve a autorizar cada operación. */
data class AccountCapabilities(val roles: List<String>, val permissions: List<String>? = null) {
    private val normalized = roles.normalizedAccountRoles().toSet()
    val isClient = "CLIENTE" in normalized
    val canViewTechnicalDiagnostics = "SUPER_ADMIN" in normalized
    // Platform accounts need an explicit tenant selection, which mobile does not provide.
    private val hasOperationalScope = normalized.none { it in setOf("SUPER_ADMIN", "SOPORTE_PLATAFORMA") }
    val isBranchOperator = !isClient && hasOperationalScope && normalized.any { it in setOf("RECEPCION", "GERENTE_SEDE", "ADMIN", "ADMIN_EMPRESA", "GERENTE_GENERAL", "GERENTE") }
    fun permits(permission: String) = isBranchOperator && permissions?.contains(permission) == true
    val canManageBranch = permits("employees.read") || permits("reports.read") || permits("supplements.stock.adjust")
    val canViewExerciseLibrary = isClient || (hasOperationalScope && permissions?.contains("training.routines.read") == true)
    val canViewClasses = isClient || (hasOperationalScope && permissions?.any {
        it in setOf("training.classes.reserve", "training.classes.roster", "training.classes.manage")
    } == true)
    val canReviewCommercialChanges = !isClient && normalized.any { it == "ADMIN_EMPRESA" || it == "ADMIN" }
    val canBrowseCatalog = if (isClient) true else if (permissions != null) {
        "inventory.read" in permissions || "supplements.stock.read" in permissions
    } else normalized.any {
        it in setOf("CLIENTE", "SUPER_ADMIN", "ADMIN", "ADMIN_EMPRESA", "GERENTE", "GERENTE_GENERAL",
            "GERENTE_SEDE", "RECEPCION", "INVENTARIO")
    }
}
