package com.gymvip.mobile.domain.model

enum class AccountStatus {
    ACTIVO,
    INACTIVO,
    BLOQUEADO
}

data class MemberProfile(
    val accountId: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val documentType: String,
    val documentNumber: String,
    val phone: String?,
    val status: AccountStatus,
    val lastSyncedAt: String,
    val roles: List<String> = emptyList(),
    val permissions: List<String>? = null,
    val organizationId: String? = null,
    val branchId: String? = null
) {
    val fullName: String get() = "$firstName $lastName"
}

data class MemberCheckInResult(
    val status: String,
    val recorded: Boolean,
    val message: String,
    val attendanceDate: String? = null,
    val checkedAtUtc: String? = null,
    val memberName: String? = null,
    val memberCode: String? = null
)
