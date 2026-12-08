package com.gymvip.mobile.domain.repository

import com.gymvip.mobile.domain.model.*
interface OwnBenefitsRepository {
    suspend fun load(accountId: String, page: Int, requestPage: Int): Result<OwnBenefits>
    suspend fun cached(accountId: String, page: Int, requestPage: Int): Result<OwnBenefits?>
    suspend fun latestCached(accountId: String): Result<OwnBenefits?>
    suspend fun pending(accountId: String): Result<PendingBenefitAction?>
    suspend fun change(accountId: String, draft: BenefitDraft, confirmed: Boolean): Result<Unit>
    suspend fun recover(accountId: String): Result<Unit>
}
