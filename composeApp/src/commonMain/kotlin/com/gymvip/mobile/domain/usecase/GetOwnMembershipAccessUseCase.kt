package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.repository.OwnMembershipAccessRepository

class GetOwnMembershipAccessUseCase(private val repository: OwnMembershipAccessRepository) {
    suspend operator fun invoke(accountId: String) = repository.load(accountId)
}
