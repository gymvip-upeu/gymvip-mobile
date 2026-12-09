package com.gymvip.mobile.domain.model

enum class MembershipAccessMode { INDIVIDUAL, FAMILY, STUDENT, SESSIONS, CORPORATE }

data class OwnAccessPeriod(
    val id: String, val planName: String, val mode: MembershipAccessMode,
    val startDate: String, val endExclusive: String, val paid: Boolean, val cancelled: Boolean,
    val beneficiary: Boolean, val eligibleToday: Boolean, val maxMembers: Int, val assignedMembers: Int?,
    val includedSessions: Int?, val usedSessions: Int?, val remainingSessions: Int?
)

data class OwnMembershipAccess(
    val accountId: String, val organizationId: String, val branchId: String, val branchName: String,
    val asOfDate: String, val generatedAt: String, val studentValidUntil: String?,
    val periods: List<OwnAccessPeriod>, val historyLimited: Boolean, val isCached: Boolean = false
)
