package com.gymvip.mobile.data.remote.dto

import kotlinx.serialization.Serializable
@Serializable data class BenefitAppointmentDto(val id: String, val code: String, val startsAt: String, val endsAt: String, val responsibleName: String, val status: String, val revision: Int)
@Serializable data class AssignedBenefitEntryDto(val requestId: String, val requestCode: String, val requestRevision: Int, val requestStatus: String, val benefitTitle: String, val memberName: String, val branchName: String, val expiresOn: String, val appointment: BenefitAppointmentDto, val responsibleId: String, val canManage: Boolean)
@Serializable data class AssignedBenefitAgendaDto(val accountId: String, val organizationId: String, val branchId: String, val generatedAt: String, val items: List<AssignedBenefitEntryDto>, val page: Int, val hasNext: Boolean, val canManage: Boolean, val assignedOnly: Boolean, val today: String, val from: String, val until: String)
