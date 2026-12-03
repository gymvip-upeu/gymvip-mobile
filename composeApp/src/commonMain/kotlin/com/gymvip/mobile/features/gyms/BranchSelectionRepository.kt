package com.gymvip.mobile.features.gyms

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.sync.NetworkConnectionState
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.OrderCheckoutScope
import com.gymvip.mobile.domain.repository.ConfigRepository
import com.gymvip.mobile.features.training.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

data class BranchChoices(val branches: List<PublishedBranchDto>, val cached: Boolean = false)

/** Account branches are independent from the public commercial directory. No access entitlement is changed. */
class BranchSelectionRepository(
    private val api: EnterpriseTrainingApi,
    private val database: GymVipDatabase,
    private val config: ConfigRepository,
    private val tokens: SecureTokenStore
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val queries get() = database.gymVipDatabaseQueries
    private suspend fun scope(accountId: String): OrderCheckoutScope {
        if (tokens.getAccountId() != accountId) throw CancellationException("Branch account changed")
        return OrderCheckoutScope.fromBackend(accountId, GymVipHttpClient.baseUrl)
    }
    private suspend fun check(expected: OrderCheckoutScope) {
        if (expected != scope(expected.accountId)) throw CancellationException("Branch backend changed")
    }
    private fun key(scope: OrderCheckoutScope) = "branch_choices:${scope.backendOrigin}"
    private fun read(scope: OrderCheckoutScope): List<PublishedBranchDto>? = try {
        queries.selectPreference(scope.accountId, key(scope)).executeAsOneOrNull()
            ?.let { json.decodeFromString<List<PublishedBranchDto>>(it) }
    } catch (_: SerializationException) { null }

    suspend fun preferredId(accountId: String): String? {
        scope(accountId)
        return queries.selectPreference(accountId, "preferred_branch_id").executeAsOneOrNull()
    }

    suspend fun load(accountId: String): Result<BranchChoices> {
        val scope = scope(accountId)
        val remote = if (NetworkConnectionState.online.value == false)
            Result.failure(AppError.Network("Sin conexión")) else api.listAccountBranches(accountId)
        check(scope)
        return remote.fold(onSuccess = { rows ->
            val active = rows.filter { it.status.equals("ACTIVO", true) }.distinctBy { it.id }.sortedBy { it.name }
            queries.upsertPreference(accountId, key(scope), json.encodeToString(active))
            Result.success(BranchChoices(active))
        }, onFailure = { error ->
            if (error is AppError.Forbidden || error is AppError.Unauthorized) {
                queries.upsertPreference(accountId, key(scope), "[]")
                return@fold Result.failure(error)
            }
            val cached = if (error is AppError.Network || error is AppError.Server) read(scope) else null
            if (cached != null) Result.success(BranchChoices(cached, cached = true)) else Result.failure(error)
        })
    }

    suspend fun select(accountId: String, branchId: String): Result<PublishedBranchDto> {
        val scope = scope(accountId)
        if (NetworkConnectionState.online.value == false) return Result.failure(AppError.Network("Conéctate para confirmar la sede preferida."))
        val branch = read(scope)?.firstOrNull { it.id == branchId && it.status.equals("ACTIVO", true) }
            ?: return Result.failure(AppError.Validation("Actualiza las sedes antes de elegir."))
        val result = api.updatePreferredBranch(branch.id, accountId)
        check(scope)
        return result.fold(onSuccess = { saved ->
            if (saved.preferredBranchId != branch.id) Result.failure(AppError.Sync("No pudimos confirmar la sede. Reintenta la consulta."))
            else {
                config.setPreferredBranchForAccount(accountId, branch.id, branch.name)
                Result.success(branch)
            }
        }, onFailure = { Result.failure(it) })
    }
}
