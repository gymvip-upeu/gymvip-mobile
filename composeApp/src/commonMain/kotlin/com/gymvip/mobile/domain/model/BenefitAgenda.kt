package com.gymvip.mobile.domain.model

val benefitAppointmentStates = mapOf("SCHEDULED" to "Programada", "COMPLETED" to "Completada", "CANCELLED" to "Anulada")
data class BenefitAppointment(val id: String, val code: String, val startsAt: String, val endsAt: String, val responsibleName: String, val status: String, val revision: Int)
data class AssignedBenefitEntry(val requestCode: String, val requestStatus: String, val benefitTitle: String, val memberName: String, val branchName: String, val appointment: BenefitAppointment)
data class AssignedBenefitAgenda(val accountId: String, val organizationId: String, val branchId: String, val generatedAt: String, val from: String, val until: String, val items: List<AssignedBenefitEntry>, val page: Int, val hasNext: Boolean)
