package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.data.mapper.toScheduleNotice
import com.gymvip.mobile.data.mapper.toScheduleInboxItem
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.ScheduleNoticeDetail
import com.gymvip.mobile.domain.model.InboxItem
import com.gymvip.mobile.domain.repository.ScheduleNoticeRepository
import kotlinx.coroutines.CancellationException

/** Current schedule is network-only. A historical inbox cache is never a fallback for it. */
class ScheduleNoticeRepositoryImpl(private val api: MemberApi, private val tokens: SecureTokenStore) : ScheduleNoticeRepository {
    private data class Session(val account: String, val token: String, val roles: List<String>, val origin: String)
    private suspend fun current(s: Session): Boolean = tokens.getAccountId() == s.account &&
        tokens.getAccessToken() == s.token && tokens.getAccountRoles().sorted() == s.roles &&
        api.snapshotOrigin == s.origin && GymVipHttpClient.baseUrl.trimEnd('/') == s.origin

    override suspend fun load(accountId: String, itemId: String): Result<ScheduleNoticeDetail> = try {
        val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: throw AppError.Unauthorized()
        val captured = Session(accountId, token, tokens.getAccountRoles().sorted(), api.snapshotOrigin)
        if (!current(captured)) throw AppError.Unauthorized()
        val response = api.getScheduleNotice(accountId, itemId, captured.token, captured.origin)
        if (!current(captured)) throw AppError.Unauthorized()
        val detail = response.getOrElse { throw it }.toScheduleNotice(accountId, itemId)
        if (!current(captured)) throw AppError.Unauthorized()
        Result.success(detail)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: AppError) {
        Result.failure(error)
    } catch (_: Exception) {
        Result.failure(AppError.Sync("No se pudo interpretar el horario. Actualiza el aviso con conexión."))
    }
    override suspend fun loadNotice(accountId: String, itemId: String): Result<InboxItem> = try {
        val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: throw AppError.Unauthorized()
        val captured = Session(accountId, token, tokens.getAccountRoles().sorted(), api.snapshotOrigin)
        if (!current(captured)) throw AppError.Unauthorized()
        val response = api.getScheduleInboxNotice(accountId, itemId, captured.token, captured.origin)
        if (!current(captured)) throw AppError.Unauthorized()
        val notice = response.getOrElse { throw it }.toScheduleInboxItem(accountId, itemId)
        if (!current(captured)) throw AppError.Unauthorized()
        Result.success(notice)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: AppError) {
        Result.failure(error)
    } catch (_: Exception) {
        Result.failure(AppError.Sync("No se pudo interpretar el aviso. Reintenta con conexión."))
    }
}
