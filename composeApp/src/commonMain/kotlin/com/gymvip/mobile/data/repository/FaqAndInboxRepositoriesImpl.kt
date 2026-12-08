package com.gymvip.mobile.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.gymvip.mobile.data.local.Faq_item
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.local.Inbox_item
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.Faq
import com.gymvip.mobile.domain.model.InboxCategory
import com.gymvip.mobile.domain.model.InboxItem
import com.gymvip.mobile.domain.repository.FaqRepository
import com.gymvip.mobile.domain.repository.InboxRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock

class FaqRepositoryImpl(
    private val memberApi: MemberApi,
    private val database: GymVipDatabase
) : FaqRepository {

    override fun observeFaqs(): Flow<List<Faq>> {
        return database.gymVipDatabaseQueries
            .selectAllFaqs()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { list ->
                list.map {
                    Faq(
                        id = it.id,
                        question = it.question,
                        answer = it.answer,
                        category = it.category,
                        orderIndex = it.orderIndex.toInt()
                    )
                }
            }
    }

    override suspend fun refreshFaqs(): Result<List<Faq>> {
        val remoteResult = memberApi.getFaqs()
        return if (remoteResult.isSuccess) {
            val remoteList = remoteResult.getOrThrow()
            database.gymVipDatabaseQueries.transaction {
                database.gymVipDatabaseQueries.clearFaqs()
                remoteList.forEach { item ->
                    database.gymVipDatabaseQueries.insertOrReplaceFaq(
                        id = item.id,
                        question = item.question,
                        answer = item.answer,
                        category = item.category,
                        orderIndex = item.orderIndex.toLong()
                    )
                }
            }
            Result.success(remoteList.map { Faq(it.id, it.question, it.answer, it.category, it.orderIndex) })
        } else {
            Result.failure(remoteResult.exceptionOrNull() ?: Exception("Error al cargar preguntas frecuentes"))
        }
    }
}

class InboxRepositoryImpl(
    private val memberApi: MemberApi,
    private val database: GymVipDatabase,
    private val tokens: SecureTokenStore
) : InboxRepository {
    private data class Session(val account: String, val token: String, val roles: List<String>, val origin: String)

    private fun changedSession() = AppError.Unauthorized("La sesión cambió; vuelve a consultar con tu cuenta activa.")
    private suspend fun requireCurrent(session: Session) {
        if (session.token.isBlank() || tokens.getAccountId() != session.account ||
            tokens.getAccessToken() != session.token || tokens.getAccountRoles().sorted() != session.roles ||
            memberApi.snapshotOrigin != session.origin || GymVipHttpClient.baseUrl.trimEnd('/') != session.origin ||
            tokens.getAccountId() != session.account) throw changedSession()
    }

    private suspend fun <T> scoped(accountId: String, action: suspend (Session) -> Result<T>): Result<T> = try {
        val session = Session(accountId, tokens.getAccessToken().orEmpty(), tokens.getAccountRoles().sorted(), memberApi.snapshotOrigin)
        requireCurrent(session)
        val result = action(session)
        requireCurrent(session)
        result
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: AppError) {
        Result.failure(error)
    } catch (_: Exception) {
        Result.failure(AppError.Sync("No se pudieron actualizar tus avisos. Reintenta con tu cuenta activa."))
    }

    override fun observeInbox(accountId: String): Flow<List<InboxItem>> {
        return database.gymVipDatabaseQueries
            .selectInboxByAccountId(accountId)
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { list ->
                list.map {
                    val cat = try { InboxCategory.valueOf(it.category) } catch (_: Exception) { InboxCategory.COMUNICADO }
                    InboxItem(
                        id = it.id,
                        accountId = it.accountId,
                        title = it.title,
                        message = it.message,
                        category = cat,
                        createdAt = it.createdAt,
                        isRead = it.isRead == 1L
                    )
                }
            }
    }

    override suspend fun markAsRead(accountId: String, itemId: String): Result<Unit> = scoped(accountId) { session ->
        val remote = memberApi.markInboxAsRead(itemId, expectedAccount = accountId, expectedSession = session.token, expectedOrigin = session.origin)
        requireCurrent(session)
        if (remote.isFailure) return@scoped Result.failure(remote.exceptionOrNull() ?: Exception("No se pudo confirmar la lectura"))
        database.gymVipDatabaseQueries.markInboxAsRead(itemId, accountId)
        Result.success(Unit)
    }

    override suspend fun refreshInbox(accountId: String): Result<List<InboxItem>> = scoped(accountId) { session ->
        val remoteResult = memberApi.getInbox(expectedAccount = accountId, expectedSession = session.token, expectedOrigin = session.origin)
        // body<List<InboxItemDto>>() is complete here; headers alone are not sufficient.
        requireCurrent(session)
        if (remoteResult.isSuccess) {
            val remoteList = remoteResult.getOrThrow()
            database.gymVipDatabaseQueries.transaction {
                database.gymVipDatabaseQueries.deleteInboxByAccountId(accountId)
                remoteList.forEach { item ->
                    database.gymVipDatabaseQueries.insertOrReplaceInboxItem(
                        id = item.id,
                        accountId = accountId,
                        title = item.title,
                        message = item.message,
                        category = item.category,
                        createdAt = item.createdAt,
                        isRead = if (item.isRead) 1L else 0L
                    )
                }
            }
            Result.success(remoteList.map { it.toInboxItem(accountId) })
        } else {
            Result.failure(remoteResult.exceptionOrNull() ?: Exception("Error al cargar avisos"))
        }
    }

    override suspend fun loadArchived(accountId: String): Result<List<InboxItem>> = scoped(accountId) { session ->
        val result = memberApi.getInbox(archived = true, expectedAccount = accountId, expectedSession = session.token, expectedOrigin = session.origin)
        requireCurrent(session)
        result.map { items -> items.map { it.toInboxItem(accountId) } }
    }

    override suspend fun archiveItem(accountId: String, itemId: String): Result<Unit> = scoped(accountId) { session ->
        val result = memberApi.archiveInboxItem(itemId, expectedAccount = accountId, expectedSession = session.token, expectedOrigin = session.origin)
        requireCurrent(session)
        result.onSuccess {
            database.gymVipDatabaseQueries.deleteInboxItem(itemId, accountId)
        }
    }

    private fun com.gymvip.mobile.data.remote.dto.InboxItemDto.toInboxItem(accountId: String): InboxItem =
        InboxItem(id, accountId, title, message,
            InboxCategory.entries.find { it.name == category } ?: InboxCategory.COMUNICADO,
            createdAt, isRead, archivable, archived)

    override suspend fun clearInbox(accountId: String) {
        database.gymVipDatabaseQueries.deleteInboxByAccountId(accountId)
    }
}
