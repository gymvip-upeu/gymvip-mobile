package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.mapper.toOwnAccess
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.remote.dto.OwnMembershipAccessDto
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.OwnMembershipAccess
import com.gymvip.mobile.domain.repository.OwnMembershipAccessRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class OwnMembershipAccessRepositoryImpl(private val api: MemberApi, private val database: GymVipDatabase,
                                        private val tokens: SecureTokenStore) : OwnMembershipAccessRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    override suspend fun load(accountId: String): Result<OwnMembershipAccess> = mutex.withLock {
        try {
            val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: return@withLock Result.failure(AppError.Unauthorized())
            val origin = api.snapshotOrigin
            suspend fun current(): Boolean = tokens.getAccountId() == accountId && tokens.getAccessToken() == token
                && api.snapshotOrigin == origin && GymVipHttpClient.baseUrl.trimEnd('/') == origin
                // Missing local role storage never grants cache access; the fresh endpoint still authorizes CLIENTE server-side.
                && tokens.getAccountRoles().all { it.equals("CLIENTE", ignoreCase = true) }
                && tokens.getAccountId() == accountId && tokens.getAccessToken() == token
            if (!current()) return@withLock Result.failure(AppError.Unauthorized())
            val key = "own_membership_access_v1:" + origin
            val result = api.getOwnMembershipAccess(token, origin)
            if (!current()) return@withLock Result.failure(AppError.Unauthorized())
            val remote = result.getOrNull()
            if (remote != null) {
                val value = remote.toOwnAccess(accountId)
                if (!current()) return@withLock Result.failure(AppError.Unauthorized())
                database.gymVipDatabaseQueries.upsertPreference(accountId, key, json.encodeToString(remote))
                // A logout during storage must not publish data into a new account's UI.
                if (!current()) return@withLock Result.failure(AppError.Unauthorized())
                return@withLock Result.success(value)
            }
            val failure = result.exceptionOrNull()
            if (failure is AppError.Unauthorized || failure is AppError.Forbidden) database.gymVipDatabaseQueries.deletePreference(accountId, key)
            if (failure is AppError.Network || failure is AppError.Server && failure.statusCode >= 500) {
                val cached = database.gymVipDatabaseQueries.selectPreference(accountId, key).executeAsOneOrNull()
                val value = cached?.let { runCatching { json.decodeFromString<OwnMembershipAccessDto>(it).toOwnAccess(accountId, cached = true) }.getOrNull() }
                if (value != null && current() && tokens.getAccountRoles().let { roles -> roles.isNotEmpty() && roles.all { it.equals("CLIENTE", ignoreCase = true) } })
                    return@withLock Result.success(value)
            }
            Result.failure(if (failure is AppError.Unauthorized) AppError.Unauthorized() else if (failure is AppError.Forbidden)
                AppError.Forbidden("No tienes acceso a esta consulta propia.") else AppError.Validation("No pudimos consultar modalidades y sesiones. Reintenta cuando tengas conexión."))
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            Result.failure(AppError.Validation("No pudimos recuperar las modalidades de tu cuenta. Reintenta la consulta."))
        }
    }
}
