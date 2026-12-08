package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.repository.OwnBenefitsRepository
class OwnBenefitsUseCases(private val repository: OwnBenefitsRepository) {
    suspend fun load(account: String, page: Int, requestPage: Int): Result<OwnBenefits> = if (page in 0..5000 && requestPage in 0..5000) repository.load(account, page, requestPage) else Result.failure(AppError.Validation("Revisa la página de beneficios."))
    suspend fun cached(account: String, page: Int, requestPage: Int) = repository.cached(account, page, requestPage)
    suspend fun latestCached(account: String) = repository.latestCached(account)
    suspend fun pending(account: String) = repository.pending(account)
    suspend fun change(account: String, draft: BenefitDraft, confirmed: Boolean): Result<Unit> = if (draft.accountId == account && confirmed) repository.change(account, draft, confirmed) else Result.failure(AppError.Validation("Confirma la operación desde tu cuenta."))
    suspend fun recover(account: String) = repository.recover(account)
}
