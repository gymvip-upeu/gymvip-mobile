package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.OwnMembershipAccessDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

fun OwnMembershipAccessDto.toOwnAccess(account: String, cached: Boolean = false): OwnMembershipAccess {
    fun invalid(): Nothing = throw AppError.Validation("No se pudo interpretar la cobertura. Consulta nuevamente antes de usar sus datos.")
    val id = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
    if (accountId != account || !id.matches(accountId) || !id.matches(organizationId) || !id.matches(branchId) || branchName.isBlank()
        || periods.size > 60 || periods.map { it.id }.distinct().size != periods.size) invalid()
    val today = runCatching { LocalDate.parse(asOfDate) }.getOrElse { invalid() }
    runCatching { Instant.parse(generatedAt) }.getOrElse { invalid() }
    studentValidUntil?.let { runCatching { LocalDate.parse(it) }.getOrElse { invalid() } }
    val values = periods.map { row ->
        val start = runCatching { LocalDate.parse(row.startDate) }.getOrElse { invalid() }
        val end = runCatching { LocalDate.parse(row.endExclusive) }.getOrElse { invalid() }
        val mode = runCatching { MembershipAccessMode.valueOf(row.mode) }.getOrElse { invalid() }
        val memberLimit = if (mode == MembershipAccessMode.CORPORATE) 200 else 20
        if (!id.matches(row.id) || row.planName.isBlank() || end <= start || row.maxMembers !in 1..memberLimit
            || row.eligibleToday && (!row.paid || row.cancelled || today < start || today >= end)) invalid()
        if (mode == MembershipAccessMode.SESSIONS) {
            val total = row.includedSessions ?: invalid()
            if (total !in 1..10000 || row.beneficiary || row.maxMembers != 1) invalid()
            val used = row.usedSessions
            val left = row.remainingSessions
            if (used == null || left == null) {
                if (row.paid || row.eligibleToday || used != null || left != null) invalid()
            } else if (used !in 0..total || left != total - used || row.eligibleToday && left == 0) invalid()
        } else if (row.includedSessions != null || row.usedSessions != null || row.remainingSessions != null) invalid()
        if (mode == MembershipAccessMode.FAMILY) {
            if (row.maxMembers < 2 || row.beneficiary && row.assignedMembers != null || !row.beneficiary && (row.assignedMembers == null || row.assignedMembers !in 1..row.maxMembers)) invalid()
        } else if (mode == MembershipAccessMode.CORPORATE) {
            // A payer's paid period is not an access grant. Preserve server eligibility and hide the roster.
            if (row.assignedMembers != null) invalid()
        } else if (row.beneficiary || row.maxMembers != 1 || row.assignedMembers != null) invalid()
        OwnAccessPeriod(row.id, row.planName, mode, row.startDate, row.endExclusive, row.paid, row.cancelled, row.beneficiary,
            row.eligibleToday, row.maxMembers, row.assignedMembers, row.includedSessions, row.usedSessions, row.remainingSessions)
    }
    return OwnMembershipAccess(accountId, organizationId, branchId, branchName, asOfDate, generatedAt, studentValidUntil, values, historyLimited, cached)
}
