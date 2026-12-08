package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.mapper.toOwnBenefits
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.remote.dto.*
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.repository.OwnBenefitsRepository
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
class OwnBenefitsRepositoryImpl(private val api: MemberApi, private val database: GymVipDatabase, private val tokens: SecureTokenStore) : OwnBenefitsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val uuid = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
    private data class Session(val account: String, val token: String, val origin: String)
    @Serializable private data class Stored(val account: String, val origin: String, val label: String, val preparedAt: String, val command: OwnBenefitCommandDto)
    private suspend fun current(s: Session): Boolean = tokens.getAccountId() == s.account && tokens.getAccessToken() == s.token && api.snapshotOrigin == s.origin && GymVipHttpClient.baseUrl.trimEnd('/') == s.origin && tokens.getAccountRoles().all { it.equals("CLIENTE", ignoreCase = true) } && tokens.getAccountId() == s.account && tokens.getAccessToken() == s.token
    private suspend fun capture(account: String): Session { val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: throw AppError.Unauthorized(); return Session(account, token, api.snapshotOrigin).also { if (!current(it)) throw AppError.Unauthorized() } }
    private suspend fun cacheAllowed() = tokens.getAccountRoles().let { it.isNotEmpty() && it.all { role -> role.equals("CLIENTE", ignoreCase = true) } }
    private fun cacheKey(s: Session) = "own_benefits_snapshot_v1:" + s.origin
    private fun pendingKey(s: Session) = "own_benefits_pending_v1:" + s.origin
    private suspend fun <T> guarded(block: suspend () -> Result<T>): Result<T> = try { block() } catch (cancelled: CancellationException) { throw cancelled } catch (error: AppError) { Result.failure(error) } catch (_: Exception) { Result.failure(AppError.Sync("No pudimos recuperar beneficios o su intento guardado. Actualiza la consulta antes de otro cambio.")) }
    private fun validate(c: OwnBenefitCommandDto) {
        if (listOf(c.requestId, c.expectedClientId, c.expectedOrganizationId, c.expectedBranchId).any { !uuid.matches(it) } || c.action !in setOf("PREFERENCES", "REDEEM", "CANCEL") || !c.confirmed || c.expectedRevision !in 0..2147483646) throw AppError.Validation("El intento de beneficio está incompleto.")
        if (c.action == "PREFERENCES") {
            if (c.entityId != null || c.expectedBalanceRevision != null || c.categories.isNullOrEmpty() || c.categories.size > 3 || c.categories.distinct().size != c.categories.size || !benefitCategories.keys.containsAll(c.categories) || c.sortOrder !in benefitSortOrders || c.onlyAffordable == null) throw AppError.Validation("Revisa las opciones del intento de personalización.")
        } else if (c.entityId == null || !uuid.matches(c.entityId) || c.expectedBalanceRevision == null || c.expectedBalanceRevision !in 0..2147483646 || c.categories != null || c.sortOrder != null || c.onlyAffordable != null) throw AppError.Validation("Revisa la solicitud y el saldo del intento guardado.")
    }
    private fun stored(s: Session): Stored? {
        val raw = database.gymVipDatabaseQueries.selectPreference(s.account, pendingKey(s)).executeAsOneOrNull() ?: return null
        val value = json.decodeFromString<Stored>(raw); validate(value.command)
        if (value.account != s.account || value.origin != s.origin || value.label.length !in 8..100) throw AppError.Sync("El intento pertenece a otra cuenta o servidor.")
        Instant.parse(value.preparedAt); return value
    }
    private fun cache(s: Session, page: Int, requestPage: Int): OwnBenefits? {
        val data = latest(s)
        return data?.takeIf { it.page == page && it.requestPage == requestPage }
    }
    private fun latest(s: Session): OwnBenefits? {
        val raw = database.gymVipDatabaseQueries.selectPreference(s.account, cacheKey(s)).executeAsOneOrNull() ?: return null
        val dto = json.decodeFromString<OwnBenefitsDto>(raw)
        return dto.toOwnBenefits(s.account, s.origin, dto.page, dto.requestPage, cached = true)
    }
    override suspend fun latestCached(accountId: String): Result<OwnBenefits?> = mutex.withLock { guarded {
        val s = capture(accountId); val data = if (cacheAllowed()) latest(s) else null
        if (current(s)) Result.success(data) else Result.failure(AppError.Unauthorized())
    } }
    override suspend fun cached(accountId: String, page: Int, requestPage: Int): Result<OwnBenefits?> = mutex.withLock { guarded {
        val s = capture(accountId); val data = if (cacheAllowed()) cache(s, page, requestPage) else null
        if (current(s)) Result.success(data) else Result.failure(AppError.Unauthorized())
    } }
    override suspend fun load(accountId: String, page: Int, requestPage: Int): Result<OwnBenefits> = mutex.withLock { guarded {
        val s = capture(accountId); val result = api.getOwnBenefits(s.token, s.origin, page, requestPage)
        if (!current(s)) return@guarded Result.failure(AppError.Unauthorized())
        val dto = result.getOrNull()
        if (dto != null) {
            val value = dto.toOwnBenefits(accountId, s.origin, page, requestPage)
            if (!current(s)) return@guarded Result.failure(AppError.Unauthorized())
            database.gymVipDatabaseQueries.upsertPreference(accountId, cacheKey(s), json.encodeToString(dto))
            return@guarded if (current(s)) Result.success(value) else Result.failure(AppError.Unauthorized())
        }
        val failure = result.exceptionOrNull()
        if (failure is AppError.Unauthorized || failure is AppError.Forbidden) database.gymVipDatabaseQueries.deletePreference(accountId, cacheKey(s))
        if (failure is AppError.Network || failure is AppError.Server && failure.statusCode >= 500) {
            val value = if (cacheAllowed()) runCatching { cache(s, page, requestPage) }.getOrNull() else null
            if (value != null && current(s)) return@guarded Result.success(value)
        }
        Result.failure(safe(failure))
    } }
    override suspend fun pending(accountId: String): Result<PendingBenefitAction?> = mutex.withLock { guarded {
        val s = capture(accountId); val value = stored(s)
        if (current(s)) Result.success(value?.let { PendingBenefitAction(it.command.action, it.label, it.preparedAt) }) else Result.failure(AppError.Unauthorized())
    } }
    override suspend fun change(accountId: String, draft: BenefitDraft, confirmed: Boolean): Result<Unit> = mutex.withLock { guarded {
        val s = capture(accountId)
        if (draft.accountId != accountId || draft.sourceOrigin != s.origin || !confirmed) return@guarded Result.failure(AppError.Validation("Confirma la operación desde tu cuenta y servidor actuales."))
        if (stored(s) != null) return@guarded Result.failure(AppError.Sync("Recupera el intento de beneficios pendiente antes de registrar otro."))
        val c = OwnBenefitCommandDto(Uuid.random().toString(), draft.action, draft.entityId, draft.expectedRevision, draft.expectedBalanceRevision, draft.categories, draft.sortOrder, draft.onlyAffordable, draft.clientId, draft.organizationId, draft.branchId, true)
        validate(c); val value = Stored(accountId, s.origin, draft.label, Clock.System.now().toString(), c)
        database.gymVipDatabaseQueries.upsertPreference(accountId, pendingKey(s), json.encodeToString(value))
        if (!current(s)) return@guarded Result.failure(AppError.Unauthorized())
        send(s, value)
    } }
    override suspend fun recover(accountId: String): Result<Unit> = mutex.withLock { guarded {
        val s = capture(accountId); val value = stored(s) ?: return@guarded Result.failure(AppError.Validation("No hay un intento pendiente de beneficios."))
        val actual = api.getOwnBenefits(s.token, s.origin, 0, 0).getOrElse { return@guarded Result.failure(safe(it)) }.toOwnBenefits(accountId, s.origin, 0, 0)
        if (!current(s)) return@guarded Result.failure(AppError.Unauthorized())
        if (actual.clientId != value.command.expectedClientId || actual.organizationId != value.command.expectedOrganizationId) return@guarded Result.failure(AppError.Sync("La afiliación o empresa cambió. El responsable debe revisar el intento anterior."))
        // Same company, different branch: replay unchanged. Server returns only an existing result or rejects an unapplied stale context.
        send(s, value)
    } }
    private suspend fun send(s: Session, value: Stored): Result<Unit> {
        if (!current(s)) return Result.failure(AppError.Unauthorized())
        val result = api.changeOwnBenefit(s.token, s.origin, value.command)
        if (!current(s)) return Result.failure(AppError.Unauthorized())
        val response = result.getOrNull(); val c = value.command
        if (response != null) {
            val expectedEntity = if (c.action == "PREFERENCES") c.expectedClientId else if (c.action == "CANCEL") c.entityId else null
            if (response.requestId != c.requestId || !uuid.matches(response.entityId) || expectedEntity != null && response.entityId != expectedEntity || response.revision != (if (c.action == "REDEEM") 0 else c.expectedRevision + 1) || response.balanceRevision != (if (c.action == "PREFERENCES") null else c.expectedBalanceRevision!! + 1)) return Result.failure(AppError.Sync("No se confirmó el resultado del beneficio. Conserva y recupera el mismo intento."))
            database.gymVipDatabaseQueries.deletePreference(s.account, pendingKey(s)); database.gymVipDatabaseQueries.deletePreference(s.account, cacheKey(s))
            return if (current(s)) Result.success(Unit) else Result.failure(AppError.Unauthorized())
        }
        val failure = result.exceptionOrNull()
        if (failure is AppError.Validation || failure is AppError.Conflict) { database.gymVipDatabaseQueries.deletePreference(s.account, pendingKey(s)); database.gymVipDatabaseQueries.deletePreference(s.account, cacheKey(s)) }
        return Result.failure(safe(failure))
    }
    private fun safe(error: Throwable?): AppError = when (error) {
        is AppError.Unauthorized -> AppError.Unauthorized()
        is AppError.Forbidden -> AppError.Forbidden("Tu cuenta o afiliación no permite consultar u operar estos beneficios. Consulta al responsable si está pendiente una revisión.")
        is AppError.Conflict -> AppError.Conflict("BENEFITS_CHANGED", "La solicitud, cupo, saldo o revisión cambió. Actualiza beneficios antes de otra operación.")
        is AppError.Validation -> AppError.Validation("Revisa la selección, las condiciones y la confirmación del beneficio.")
        else -> AppError.Sync("No se confirmó el catálogo o la operación. Consulta con conexión y recupera el mismo intento pendiente.")
    }
}
