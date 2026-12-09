package com.gymvip.mobile.presentation.loyalty

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.repository.OwnLoyaltyRepository

const val LOYALTY_ACCOUNT = "11111111-1111-4111-8111-111111111111"
fun loyaltySnapshot(account: String = LOYALTY_ACCOUNT) = OwnLoyalty(
    account, "22222222-2222-4222-8222-222222222222", "33333333-3333-4333-8333-333333333333",
    "44444444-4444-4444-8444-444444444444", "Sede de prueba", "2026-12-09T16:00:00Z",
    false, 250, 250, "BRONCE", 0, true,
    listOf(LoyaltyEntry("ASISTENCIA", 25, "Asistencia registrada por el gimnasio", "2026-12-09T15:00:00Z")),
    false, "LOYALTY_V1", "https://fixture.invalid", progress = loyaltyProgress(250, "BRONCE"),
    campaignPreference = CampaignPreference(false, 0, "CRM_IN_APP_V1")
)

/** No HTTP, credentials, persistent storage or provider calls. */
class LoyaltyFixture(var snapshot: OwnLoyalty = loyaltySnapshot()) : OwnLoyaltyRepository {
    var cachedSnapshot: OwnLoyalty? = null
    var pendingValue: PendingLoyaltyChange? = null
    var pendingFailure: AppError? = null
    var loadFailure: AppError? = null
    var beforeLoad: (suspend () -> Unit)? = null
    var beforeCommand: (suspend () -> Unit)? = null
    var uncertain = false
    var loads = 0
    val commands = mutableListOf<String>()
    override suspend fun cached(accountId: String) = Result.success(cachedSnapshot)
    override suspend fun pending(accountId: String): Result<PendingLoyaltyChange?> =
        pendingFailure?.let { Result.failure(it) } ?: Result.success(pendingValue)
    override suspend fun load(accountId: String): Result<OwnLoyalty> {
        loads++; beforeLoad?.invoke()
        return loadFailure?.let { Result.failure(it) } ?: Result.success(snapshot)
    }
    private suspend fun command(action: String, target: Boolean): Result<Unit> {
        commands += action; beforeCommand?.invoke()
        if (uncertain) {
            pendingValue = PendingLoyaltyChange(target, "2026-12-09T16:00:00Z", action)
            return Result.failure(AppError.Sync("Resultado pendiente de confirmar"))
        }
        if (action == "ENROLL") snapshot = snapshot.copy(enrolled = target, revision = snapshot.revision + 1)
        else snapshot = snapshot.copy(campaignPreference = CampaignPreference(target, 1, "CRM_IN_APP_V1"))
        return Result.success(Unit)
    }
    override suspend fun enroll(accountId: String, snapshot: OwnLoyalty, enrolled: Boolean, confirmed: Boolean) = command("ENROLL", enrolled)
    override suspend fun campaignConsent(accountId: String, snapshot: OwnLoyalty, enabled: Boolean, confirmed: Boolean) = command("CAMPAIGNS", enabled)
    override suspend fun recover(accountId: String): Result<Unit> { commands += "RECOVER"; pendingValue = null; return Result.success(Unit) }
}
