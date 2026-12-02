package com.gymvip.mobile.data.remote.api

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.domain.model.OrderCheckoutScope
import kotlinx.coroutines.CancellationException

/** JWT remains in memory; account, exact session and server must survive every network suspension. */
class OrderSessionGuard(
    private val tokenStore: SecureTokenStore,
    private val currentBackend: () -> String = { GymVipHttpClient.baseUrl }
) {
    suspend fun <T> call(scope: OrderCheckoutScope, block: suspend (String) -> Result<T>): Result<T> {
        val token = tokenStore.getAccessToken()
        if (token.isNullOrBlank() || tokenStore.getAccountId() != scope.accountId || !scope.matchesBackend(currentBackend())) {
            throw CancellationException("Session changed")
        }
        val result = block(token)
        if (tokenStore.getAccountId() != scope.accountId || tokenStore.getAccessToken() != token ||
            !scope.matchesBackend(currentBackend())) throw CancellationException("Session changed")
        return result
    }
}
