package com.gymvip.mobile.domain.model

data class LoyaltyEntry(val code: String, val delta: Int, val reason: String, val recordedAt: String)
data class OwnLoyalty(
    val accountId: String, val clientId: String, val organizationId: String, val branchId: String,
    val branchName: String, val generatedAt: String, val enrolled: Boolean, val pointsBalance: Int,
    val lifetimePoints: Int, val tierLevel: String, val revision: Int, val canManage: Boolean,
    val history: List<LoyaltyEntry>, val hasMore: Boolean, val policyVersion: String,
    val sourceOrigin: String, val isCached: Boolean = false,
    val progress: LoyaltyProgress? = null, val campaignPreference: CampaignPreference? = null,
    val campaigns: List<CampaignMessage> = emptyList(), val hasMoreCampaigns: Boolean = false
)
data class PendingLoyaltyChange(val enrolled: Boolean, val preparedAt: String, val action: String = "ENROLL")
data class CampaignPreference(val enabled: Boolean, val revision: Int, val policyVersion: String)
data class CampaignMessage(val code: String, val title: String, val message: String, val expiresOn: String)
data class LoyaltyProgress(val policyVersion: String, val derivedTier: String, val registeredTierMatches: Boolean,
                           val floorPoints: Int, val nextLevelPoints: Int?, val remainingPoints: Int, val basisPoints: Int)

fun loyaltyProgress(lifetimePoints: Int, registeredTier: String): LoyaltyProgress {
    require(lifetimePoints >= 0)
    val floor = when { lifetimePoints >= 2000 -> 2000; lifetimePoints >= 500 -> 500; else -> 0 }
    val next: Int? = when { lifetimePoints >= 2000 -> null; lifetimePoints >= 500 -> 2000; else -> 500 }
    val tier = when (floor) { 2000 -> "BLACK_VIP"; 500 -> "ORO"; else -> "BRONCE" }
    val basis = if (next == null) 10000 else ((lifetimePoints - floor).toLong() * 10000 / (next - floor)).toInt()
    return LoyaltyProgress("LOYALTY_LEVELS_V1", tier, tier == registeredTier, floor, next, next?.minus(lifetimePoints) ?: 0, basis)
}
