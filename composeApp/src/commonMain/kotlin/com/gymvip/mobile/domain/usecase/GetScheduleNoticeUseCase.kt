package com.gymvip.mobile.domain.usecase

import com.gymvip.mobile.domain.model.ScheduleNoticeDetail
import com.gymvip.mobile.domain.model.InboxItem
import com.gymvip.mobile.domain.model.isScheduleNoticeId
import com.gymvip.mobile.domain.repository.ScheduleNoticeRepository
import com.gymvip.mobile.domain.error.AppError

class GetScheduleNoticeUseCase(private val repository: ScheduleNoticeRepository) {
    suspend operator fun invoke(accountId: String, itemId: String): Result<ScheduleNoticeDetail> {
        if (!isScheduleNoticeId(itemId)) return Result.failure(AppError.Validation("Selecciona un aviso de horario."))
        return repository.load(accountId, itemId)
    }
    suspend fun notice(accountId: String, itemId: String): Result<InboxItem> {
        if (!isScheduleNoticeId(itemId)) return Result.failure(AppError.Validation("Selecciona un aviso de horario."))
        return repository.loadNotice(accountId, itemId)
    }
}
