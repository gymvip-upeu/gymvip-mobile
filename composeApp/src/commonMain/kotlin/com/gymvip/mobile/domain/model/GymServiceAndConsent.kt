package com.gymvip.mobile.domain.model

const val CURRENT_TERMS_VERSION = "v2.1-2026-11-29"

data class GymService(
    val id: String,
    val name: String,
    val description: String,
    val schedule: String,
    val location: String,
    val isIncluded: Boolean = true,
    val status: String = "DISPONIBLE",
    val includedPlanTypes: String = "TODOS"
)

data class MemberConsent(
    val accountId: String,
    val termsAccepted: Boolean,
    val privacyAcknowledged: Boolean,
    val whatsappConsent: Boolean,
    val documentVersion: String = "v1.0",
    val acceptedAt: String? = null
)

