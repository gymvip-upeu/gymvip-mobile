package com.gymvip.mobile.domain.repository

import com.gymvip.mobile.domain.model.ScheduleNoticeDetail
import com.gymvip.mobile.domain.model.InboxItem

interface ScheduleNoticeRepository {
    suspend fun load(accountId: String, itemId: String): Result<ScheduleNoticeDetail>
    suspend fun loadNotice(accountId: String, itemId: String): Result<InboxItem> = Result.failure(UnsupportedOperationException())
}
