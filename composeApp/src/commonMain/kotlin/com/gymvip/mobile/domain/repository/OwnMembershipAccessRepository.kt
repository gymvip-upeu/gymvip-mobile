package com.gymvip.mobile.domain.repository

import com.gymvip.mobile.domain.model.OwnMembershipAccess

interface OwnMembershipAccessRepository {
    suspend fun load(accountId: String): Result<OwnMembershipAccess>
}
