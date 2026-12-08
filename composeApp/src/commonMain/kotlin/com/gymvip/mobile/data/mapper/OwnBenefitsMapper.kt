package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.OwnBenefitsDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

fun OwnBenefitsDto.toOwnBenefits(account: String, origin: String, expectedPage: Int, expectedRequestPage: Int, cached: Boolean = false): OwnBenefits {
    fun invalid(): Nothing = throw AppError.Validation("No se pudo interpretar el catálogo propio. Actualiza beneficios antes de operar.")
    val id = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
    fun day(value: String) { runCatching { LocalDate.parse(value) }.getOrElse { invalid() } }
    if (accountId != account || listOf(accountId, clientId, organizationId, branchId).any { !id.matches(it) } || branchName.isBlank() || pointsBalance < 0 || balanceRevision < 0 || page != expectedPage || page !in 0..5000 || requestPage != expectedRequestPage || requestPage !in 0..5000 || items.size > 20 || requests.size > 30) invalid()
    runCatching { Instant.parse(generatedAt) }.getOrElse { invalid() }; day(today)
    if (preferences.revision < 0 || preferences.categories.isEmpty() || preferences.categories.size > 3 || preferences.categories.distinct().size != preferences.categories.size || !benefitCategories.keys.containsAll(preferences.categories) || preferences.sortOrder !in benefitSortOrders) invalid()
    items.forEach { r ->
        if (!id.matches(r.id) || !Regex("^BEN-[A-F0-9]{8}$").matches(r.code) || r.title.length !in 8..100 || r.terms.length !in 10..1000 || r.category !in benefitCategories || r.pointsCost !in 1..10000 || r.capacity !in 1..10000 || r.remaining !in 0..r.capacity || r.minimumTier !in setOf("BRONCE", "ORO", "BLACK_VIP") || r.status != "ACTIVE" || r.revision < 0 || r.eligibility !in benefitEligibility || r.canRequest != (r.eligibility == "READY") || r.canRequest && (!enrolled || r.pointsCost > pointsBalance || r.remaining == 0) || r.category !in preferences.categories) invalid()
        day(r.expiresOn); if (r.expiresOn < today || preferences.onlyAffordable && !r.canRequest) invalid()
    }
    requests.forEach { r -> if (!id.matches(r.id) || !id.matches(r.benefitId) || !Regex("^CAN-[A-F0-9]{8}$").matches(r.code) || r.title.length !in 8..100 || r.terms.length !in 10..1000 || r.pointsCost !in 1..10000 || r.status !in benefitRequestStates || r.revision < 0 || r.branchName.isBlank() || r.canFulfil || r.canCancel && r.status != "REQUESTED") invalid(); day(r.expiresOn); r.appointment?.let { a -> a.toBenefitAppointment(); if (r.status == "CANCELLED" && a.status != "CANCELLED" || r.status == "REQUESTED" && a.status == "COMPLETED" || r.status == "FULFILLED" && a.status == "SCHEDULED") invalid() } }
    if (items.map { it.id }.distinct().size != items.size || requests.map { it.id }.distinct().size != requests.size) invalid()
    return OwnBenefits(accountId, clientId, organizationId, branchId, branchName, generatedAt, today, enrolled, pointsBalance, balanceRevision, BenefitPreferences(preferences.categories, preferences.sortOrder, preferences.onlyAffordable, preferences.revision), items.map { OwnBenefit(it.id,it.code,it.title,it.terms,it.category,it.pointsCost,it.capacity,it.remaining,it.minimumTier,it.expiresOn,it.status,it.revision,it.canRequest,it.eligibility) }, page, hasNext, requests.map { OwnBenefitRequest(it.id,it.code,it.benefitId,it.title,it.terms,it.expiresOn,it.pointsCost,it.status,it.revision,it.branchName,it.canCancel,it.appointment?.toBenefitAppointment()) }, requestPage, hasMoreRequests, origin, cached)
}
