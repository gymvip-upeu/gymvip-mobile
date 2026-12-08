package com.gymvip.mobile.data.remote.dto

import kotlinx.serialization.Serializable
@Serializable data class LoyaltyEntryDto(val code: String, val delta: Int, val reason: String, val recordedAt: String)
@Serializable data class OwnLoyaltyDto(
    val accountId: String, val clientId: String, val organizationId: String, val branchId: String,
    val branchName: String, val generatedAt: String, val enrolled: Boolean, val pointsBalance: Int,
    val lifetimePoints: Int, val tierLevel: String, val revision: Int, val canManage: Boolean,
    val history: List<LoyaltyEntryDto>, val hasMore: Boolean, val policyVersion: String,
    val progress: LoyaltyProgressDto? = null, val campaigns: CampaignFeedDto? = null
)
@Serializable data class LoyaltyProgressDto(val policyVersion: String, val derivedTier: String, val registeredTierMatches: Boolean,
    val floorPoints: Int, val nextLevelPoints: Int?, val remainingPoints: Int, val basisPoints: Int)
@Serializable data class CampaignPreferenceDto(val enabled: Boolean, val revision: Int, val policyVersion: String)
@Serializable data class CampaignMessageDto(val code: String, val title: String, val message: String, val expiresOn: String)
@Serializable data class CampaignFeedDto(val preference: CampaignPreferenceDto, val items: List<CampaignMessageDto>, val hasMore: Boolean)
@Serializable data class OwnCampaignConsentCommandDto(val requestId: String, val expectedRevision: Int, val enabled: Boolean,
    val expectedClientId: String, val expectedOrganizationId: String, val expectedBranchId: String, val confirmed: Boolean, val policyVersion: String)
@Serializable data class OwnLoyaltyCommandDto(
    val requestId: String, val expectedRevision: Int, val enrolled: Boolean, val reason: String,
    val expectedClientId: String, val expectedOrganizationId: String, val expectedBranchId: String,
    val action: String, val confirmed: Boolean, val policyVersion: String
)
@Serializable data class OwnLoyaltyResultDto(val requestId: String, val clientId: String, val revision: Int)
