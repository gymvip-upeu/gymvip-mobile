package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.OwnLoyaltyDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

fun OwnLoyaltyDto.toOwnLoyalty(account: String, origin: String, cached: Boolean = false): OwnLoyalty {
    fun invalid(): Nothing = throw AppError.Validation("No se pudo interpretar la fidelización de tu cuenta. Consulta nuevamente el saldo.")
    val id = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
    if (accountId != account || listOf(accountId, clientId, organizationId, branchId).any { !id.matches(it) } || branchName.isBlank()
        || policyVersion != "LOYALTY_V1" || pointsBalance < 0 || lifetimePoints < pointsBalance || revision < 0
        || tierLevel !in setOf("BRONCE", "ORO", "BLACK_VIP") || history.size > 30) invalid()
    runCatching { Instant.parse(generatedAt) }.getOrElse { invalid() }
    history.forEach { row ->
        if (!Regex("^PTO-[A-F0-9]{8}$").matches(row.code) || row.reason.length > 200) invalid()
        runCatching { Instant.parse(row.recordedAt) }.getOrElse { invalid() }
    }
    val expected = loyaltyProgress(lifetimePoints, tierLevel)
    val mappedProgress = progress?.let { LoyaltyProgress(it.policyVersion, it.derivedTier, it.registeredTierMatches, it.floorPoints, it.nextLevelPoints, it.remainingPoints, it.basisPoints) }
    if (mappedProgress != null && mappedProgress != expected || !cached && (mappedProgress == null || campaigns == null)) invalid()
    val feed = campaigns
    if (feed != null) {
        if (feed.preference.policyVersion != "CRM_IN_APP_V1" || feed.preference.revision < 0
            || feed.preference.enabled && feed.preference.revision == 0 || feed.items.size > 10
            || !feed.preference.enabled && (feed.items.isNotEmpty() || feed.hasMore)) invalid()
        feed.items.forEach { row ->
            if (!Regex("^CAM-[A-F0-9]{8}$").matches(row.code) || row.title.length !in 8..100 || row.message.length !in 10..1000) invalid()
            runCatching { LocalDate.parse(row.expiresOn) }.getOrElse { invalid() }
        }
    }
    return OwnLoyalty(accountId, clientId, organizationId, branchId, branchName, generatedAt, enrolled, pointsBalance, lifetimePoints,
        tierLevel, revision, canManage, history.map { LoyaltyEntry(it.code, it.delta, it.reason, it.recordedAt) }, hasMore, policyVersion, origin, cached,
        mappedProgress, feed?.preference?.let { CampaignPreference(it.enabled, it.revision, it.policyVersion) }, feed?.items?.map { CampaignMessage(it.code, it.title, it.message, it.expiresOn) } ?: emptyList(), feed?.hasMore ?: false)
}
