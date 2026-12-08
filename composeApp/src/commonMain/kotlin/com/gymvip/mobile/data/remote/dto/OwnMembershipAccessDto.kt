package com.gymvip.mobile.data.remote.dto

import kotlinx.serialization.Serializable

@Serializable
data class OwnAccessPeriodDto(
    val id: String, val planName: String, val mode: String,
    val startDate: String, val endExclusive: String, val paid: Boolean, val cancelled: Boolean,
    val beneficiary: Boolean, val eligibleToday: Boolean, val maxMembers: Int,
    val assignedMembers: Int? = null, val includedSessions: Int? = null,
    val usedSessions: Int? = null, val remainingSessions: Int? = null
)

@Serializable
data class OwnMembershipAccessDto(
    val accountId: String, val organizationId: String, val branchId: String, val branchName: String,
    val asOfDate: String, val generatedAt: String, val studentValidUntil: String? = null,
    val periods: List<OwnAccessPeriodDto>, val historyLimited: Boolean
)
