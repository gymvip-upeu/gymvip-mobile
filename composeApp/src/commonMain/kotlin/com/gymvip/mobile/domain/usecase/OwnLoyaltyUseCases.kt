package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.OwnLoyalty
import com.gymvip.mobile.domain.repository.OwnLoyaltyRepository
class OwnLoyaltyUseCases(private val repository: OwnLoyaltyRepository) {
    suspend fun load(accountId: String) = repository.load(accountId)
    suspend fun cached(accountId: String) = repository.cached(accountId)
    suspend fun pending(accountId: String) = repository.pending(accountId)
    suspend fun recover(accountId: String) = repository.recover(accountId)
    suspend fun campaignConsent(accountId: String, snapshot: OwnLoyalty, enabled: Boolean, confirmed: Boolean): Result<Unit> {
        val preference = snapshot.campaignPreference
        if (snapshot.accountId != accountId || snapshot.isCached || !snapshot.canManage || !confirmed || preference == null || preference.enabled == enabled || preference.policyVersion != "CRM_IN_APP_V1")
            return Result.failure(AppError.Validation("Actualiza con conexión y confirma tu preferencia de novedades en esta sede."))
        return repository.campaignConsent(accountId, snapshot, enabled, confirmed)
    }
    suspend fun enroll(accountId: String, snapshot: OwnLoyalty, enrolled: Boolean, confirmed: Boolean): Result<Unit> {
        if (snapshot.accountId != accountId || snapshot.isCached || !snapshot.canManage || snapshot.enrolled == enrolled || !confirmed || snapshot.policyVersion != "LOYALTY_V1")
            return Result.failure(AppError.Validation("Actualiza con conexión y confirma voluntariamente el cambio de inscripción."))
        return repository.enroll(accountId, snapshot, enrolled, confirmed)
    }
}
