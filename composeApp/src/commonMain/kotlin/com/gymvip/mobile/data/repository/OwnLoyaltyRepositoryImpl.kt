package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.mapper.toOwnLoyalty
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.remote.dto.*
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.repository.OwnLoyaltyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class OwnLoyaltyRepositoryImpl(private val api: MemberApi, private val database: GymVipDatabase, private val tokens: SecureTokenStore) : OwnLoyaltyRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private data class Session(val account: String, val token: String, val origin: String)
    @Serializable private data class Stored(val account: String, val origin: String, val client: String, val organization: String, val branch: String, val preparedAt: String, val command: OwnLoyaltyCommandDto)
    private suspend fun current(session: Session): Boolean = (tokens.getAccountId() == session.account && tokens.getAccessToken() == session.token
        && api.snapshotOrigin == session.origin && GymVipHttpClient.baseUrl.trimEnd('/') == session.origin
        && tokens.getAccountRoles().let { roles -> roles.isNotEmpty() && roles.all { it.equals("CLIENTE", ignoreCase = true) } }
        && tokens.getAccountId() == session.account && tokens.getAccessToken() == session.token)
    private suspend fun capture(account: String): Session {
        val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: throw AppError.Unauthorized()
        return Session(account, token, api.snapshotOrigin).also { if (!current(it)) throw AppError.Unauthorized() }
    }
    private fun cacheKey(session: Session) = "own_loyalty_snapshot_v1:" + session.origin
    private fun pendingKey(session: Session) = "own_loyalty_pending_v1:" + session.origin
    private fun stored(session: Session): Stored? {
        val raw = database.gymVipDatabaseQueries.selectPreference(session.account, pendingKey(session)).executeAsOneOrNull() ?: return null
        val value = json.decodeFromString<Stored>(raw)
        val id = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
        if (value.account != session.account || value.origin != session.origin || listOf(value.client, value.organization, value.branch, value.command.requestId).any { !id.matches(it) }
            || value.command.expectedRevision !in 0..2147483646 || !value.command.confirmed || value.command.action !in setOf("ENROLL", "CAMPAIGNS") || value.command.policyVersion != (if (value.command.action == "ENROLL") "LOYALTY_V1" else "CRM_IN_APP_V1")
            || value.command.expectedClientId != value.client || value.command.expectedOrganizationId != value.organization || value.command.expectedBranchId != value.branch
            || value.command.reason.length !in 8..200 || value.command.reason != value.command.reason.trim() || value.command.reason.any { it.code < 32 || it.code in 127..159 }) throw AppError.Sync("El intento guardado está incompleto. Consulta el programa antes de otro cambio.")
        Instant.parse(value.preparedAt)
        return value
    }
    private fun reason(enrolled: Boolean) = if (enrolled) "Inscripción voluntaria desde mi cuenta" else "Retiro voluntario desde mi cuenta"
    private suspend fun <T> guarded(block: suspend () -> Result<T>): Result<T> = try { block() } catch (failure: CancellationException) { throw failure } catch (failure: AppError) { Result.failure(failure) } catch (_: Exception) { Result.failure(AppError.Sync("No pudimos recuperar el programa o su intento guardado. Reintenta la consulta.")) }

    override suspend fun cached(accountId: String): Result<OwnLoyalty?> = mutex.withLock { guarded {
        val session = capture(accountId)
        if (!tokens.getAccountRoles().let { roles -> roles.isNotEmpty() && roles.all { it.equals("CLIENTE", ignoreCase = true) } }) return@guarded Result.success(null)
        val raw = database.gymVipDatabaseQueries.selectPreference(accountId, cacheKey(session)).executeAsOneOrNull()
        val value = raw?.let { json.decodeFromString<OwnLoyaltyDto>(it).toOwnLoyalty(accountId, session.origin, cached = true) }
        if (current(session)) Result.success(value) else Result.failure(AppError.Unauthorized())
    } }

    override suspend fun load(accountId: String): Result<OwnLoyalty> = mutex.withLock { guarded {
        val session = capture(accountId); val result = api.getOwnLoyalty(session.token, session.origin)
        if (!current(session)) return@guarded Result.failure(AppError.Unauthorized())
        val remote = result.getOrNull()
        if (remote != null) {
            val value = remote.toOwnLoyalty(accountId, session.origin)
            if (!current(session)) return@guarded Result.failure(AppError.Unauthorized())
            database.gymVipDatabaseQueries.upsertPreference(accountId, cacheKey(session), json.encodeToString(remote))
            return@guarded if (current(session)) Result.success(value) else Result.failure(AppError.Unauthorized())
        }
        val failure = result.exceptionOrNull()
        if (failure is AppError.Unauthorized || failure is AppError.Forbidden) database.gymVipDatabaseQueries.deletePreference(accountId, cacheKey(session))
        if (failure is AppError.Network || failure is AppError.Server && failure.statusCode >= 500) {
            val raw = database.gymVipDatabaseQueries.selectPreference(accountId, cacheKey(session)).executeAsOneOrNull()
            val value = raw?.let { runCatching { json.decodeFromString<OwnLoyaltyDto>(it).toOwnLoyalty(accountId, session.origin, cached = true) }.getOrNull() }
            if (value != null && current(session) && tokens.getAccountRoles().let { roles -> roles.isNotEmpty() && roles.all { it.equals("CLIENTE", ignoreCase = true) } }) return@guarded Result.success(value)
        }
        Result.failure(safe(failure))
    } }
    override suspend fun pending(accountId: String): Result<PendingLoyaltyChange?> = mutex.withLock { guarded {
        val session = capture(accountId); val pending = stored(session)
        if (!current(session)) Result.failure(AppError.Unauthorized()) else Result.success(pending?.let { PendingLoyaltyChange(it.command.enrolled, it.preparedAt, it.command.action) })
    } }
    override suspend fun enroll(accountId: String, snapshot: OwnLoyalty, enrolled: Boolean, confirmed: Boolean) = change(accountId, snapshot, enrolled, confirmed, false)
    override suspend fun campaignConsent(accountId: String, snapshot: OwnLoyalty, enabled: Boolean, confirmed: Boolean) = change(accountId, snapshot, enabled, confirmed, true)
    private suspend fun change(accountId: String, snapshot: OwnLoyalty, enrolled: Boolean, confirmed: Boolean, campaigns: Boolean): Result<Unit> = mutex.withLock { guarded {
        val session = capture(accountId)
        val preference = snapshot.campaignPreference
        val revision = if (campaigns) preference?.revision ?: -1 else snapshot.revision
        val existing = if (campaigns) preference?.enabled else snapshot.enrolled
        if (snapshot.accountId != accountId || snapshot.sourceOrigin != session.origin || snapshot.isCached || !snapshot.canManage || !confirmed || existing == null || existing == enrolled || revision !in 0..2147483646 || campaigns && preference?.policyVersion != "CRM_IN_APP_V1")
            return@guarded Result.failure(AppError.Validation("Actualiza con conexión y confirma el cambio voluntario."))
        if (stored(session) != null) return@guarded Result.failure(AppError.Sync("Recupera el intento pendiente antes de registrar otro."))
        val value = Stored(accountId, session.origin, snapshot.clientId, snapshot.organizationId, snapshot.branchId, Clock.System.now().toString(), OwnLoyaltyCommandDto(Uuid.random().toString(), revision, enrolled, if (campaigns) "Preferencia voluntaria de novedades en la app" else reason(enrolled), snapshot.clientId, snapshot.organizationId, snapshot.branchId, if (campaigns) "CAMPAIGNS" else "ENROLL", true, if (campaigns) "CRM_IN_APP_V1" else "LOYALTY_V1"))
        database.gymVipDatabaseQueries.upsertPreference(accountId, pendingKey(session), json.encodeToString(value))
        if (!current(session)) return@guarded Result.failure(AppError.Unauthorized())
        send(session, value)
    } }
    override suspend fun recover(accountId: String): Result<Unit> = mutex.withLock { guarded {
        val session = capture(accountId); val value = stored(session) ?: return@guarded Result.failure(AppError.Validation("No hay un intento pendiente de recuperar."))
        val actual = api.getOwnLoyalty(session.token, session.origin).getOrElse { return@guarded Result.failure(safe(it)) }.toOwnLoyalty(accountId, session.origin)
        if (!current(session)) return@guarded Result.failure(AppError.Unauthorized())
        if (actual.clientId != value.client || actual.organizationId != value.organization || actual.branchId != value.branch) return@guarded Result.failure(AppError.Sync("La sede o afiliación cambió. Solicita al gimnasio revisar el resultado del intento anterior antes de otra inscripción."))
        send(session, value)
    } }
    private suspend fun send(session: Session, value: Stored): Result<Unit> {
        if (!current(session)) return Result.failure(AppError.Unauthorized())
        val c = value.command
        val result = if (c.action == "CAMPAIGNS") api.changeOwnCampaignConsent(session.token, session.origin, OwnCampaignConsentCommandDto(c.requestId, c.expectedRevision, c.enrolled, c.expectedClientId, c.expectedOrganizationId, c.expectedBranchId, c.confirmed, c.policyVersion)) else api.changeOwnLoyalty(session.token, session.origin, c)
        if (!current(session)) return Result.failure(AppError.Unauthorized())
        val response = result.getOrNull()
        if (response != null) {
            if (response.requestId != value.command.requestId || response.clientId != value.client || response.revision != value.command.expectedRevision + 1) return Result.failure(AppError.Sync("No se confirmó la inscripción. Recupera el mismo intento antes de otro cambio."))
            database.gymVipDatabaseQueries.deletePreference(session.account, pendingKey(session))
            database.gymVipDatabaseQueries.deletePreference(session.account, cacheKey(session))
            return if (current(session)) Result.success(Unit) else Result.failure(AppError.Unauthorized())
        }
        val failure = result.exceptionOrNull()
        if (failure is AppError.Validation || failure is AppError.Conflict) {
            database.gymVipDatabaseQueries.deletePreference(session.account, pendingKey(session))
            database.gymVipDatabaseQueries.deletePreference(session.account, cacheKey(session))
        }
        return Result.failure(safe(failure))
    }
    private fun safe(error: Throwable?): AppError = when (error) {
        is AppError.Unauthorized -> AppError.Unauthorized()
        is AppError.Forbidden -> AppError.Forbidden("Tu cuenta no permite esta consulta propia.")
        is AppError.Conflict -> AppError.Conflict("LOYALTY_CHANGED", "La inscripción o su revisión cambió. Consulta el estado actual.")
        is AppError.Validation -> AppError.Validation("Revisa la confirmación y el estado actual del programa.")
        else -> AppError.Sync("No se confirmó la consulta o inscripción. Reintenta con conexión y conserva el intento pendiente.")
    }
}
