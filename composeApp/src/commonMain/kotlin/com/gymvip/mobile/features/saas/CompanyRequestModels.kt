package com.gymvip.mobile.features.saas

import kotlinx.serialization.Serializable

@Serializable
data class CompanyRequestDto(
    val id: String, val businessName: String, val status: String,
    val commercialName: String? = null, val ruc: String = "", val city: String = "", val district: String = "",
    val address: String? = null, val contactName: String = "", val contactEmail: String = "", val contactPhone: String = "",
    val branchesCount: Int = 0, val estimatedMembers: Int = 0, val requestedPlanCode: String? = null,
    val message: String? = null, val reviewNotes: String? = null, val createdAtUtc: String? = null,
    val updatedAtUtc: String? = null, val fiscalStatus: String? = null, val fiscalCondition: String? = null,
    val verifiedBusinessName: String? = null, val representativeEvidence: String? = null,
    val verifiedContactAt: String? = null, val invitationStatus: String? = null
) {
    val canApprove: Boolean get() = status !in setOf("APROBADA", "INVITACION_ENVIADA", "ACTIVADA", "RECHAZADA", "ARCHIVADA") &&
        fiscalStatus == "ACTIVO" && fiscalCondition == "HABIDO" && !verifiedContactAt.isNullOrBlank() && !representativeEvidence.isNullOrBlank()
    override fun toString() = "CompanyRequestDto(datos omitidos)"
}

@Serializable
data class ReviewCompanyRequest(val status: String, val notes: String)
@Serializable
data class AffiliationDeviceRequest(val token: String, val installationId: String, val consent: Boolean = true, val platform: String = "ANDROID") {
    override fun toString() = "AffiliationDeviceRequest(datos omitidos)"
}
@Serializable
data class AffiliationDeviceResponse(val subscriptionId: String? = null, val registered: Boolean = true)
