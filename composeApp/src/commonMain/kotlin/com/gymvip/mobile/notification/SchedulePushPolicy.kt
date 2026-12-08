package com.gymvip.mobile.notification

import com.gymvip.mobile.domain.model.isScheduleNoticeId
import com.gymvip.mobile.domain.model.normalizedAccountRoles

/** Routing is only a hint. Backend eligibility remains mandatory before native display or tap. */
object SchedulePushPolicy {
    const val TYPE = "GYMVIP_SCHEDULE"
    private val staff = setOf("ADMIN_EMPRESA", "ADMIN", "GERENTE_GENERAL", "GERENTE", "GERENTE_SEDE",
        "RECEPCION", "CAJERO", "ENTRENADOR", "ENTRENADOR_JEFE", "INVENTARIO", "COMPRAS",
        "AUDITOR_EMPRESA", "AUDITOR", "CONTADOR", "RECURSOS_HUMANOS", "MARKETING", "ATENCION_CLIENTE", "MANTENIMIENTO")
    fun canRegisterStaff(roles: Iterable<String>): Boolean {
        val canonical = roles.normalizedAccountRoles().toSet()
        return canonical.none { it in setOf("SUPER_ADMIN", "SOPORTE_PLATAFORMA", "CLIENTE") } && canonical.any { it in staff }
    }
    fun allowed(roles: Iterable<String>, item: String): Boolean {
        if (!isScheduleNoticeId(item)) return false
        val canonical = roles.normalizedAccountRoles().toSet()
        if (canonical.any { it in setOf("SUPER_ADMIN", "SOPORTE_PLATAFORMA") }) return false
        return if (item.startsWith("schedule:")) canRegisterStaff(canonical) else canonical == setOf("CLIENTE")
    }
}
