package com.gymvip.mobile.domain.repository

import com.gymvip.mobile.domain.model.*
interface OwnLoyaltyRepository {
    suspend fun load(accountId: String): Result<OwnLoyalty>
    suspend fun cached(accountId: String): Result<OwnLoyalty?>
    suspend fun pending(accountId: String): Result<PendingLoyaltyChange?>
    suspend fun enroll(accountId: String, snapshot: OwnLoyalty, enrolled: Boolean, confirmed: Boolean): Result<Unit>
    suspend fun campaignConsent(accountId: String, snapshot: OwnLoyalty, enabled: Boolean, confirmed: Boolean): Result<Unit>
    suspend fun recover(accountId: String): Result<Unit>
}
