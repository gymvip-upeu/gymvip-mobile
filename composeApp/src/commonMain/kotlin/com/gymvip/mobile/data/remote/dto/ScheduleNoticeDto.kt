package com.gymvip.mobile.data.remote.dto

import kotlinx.serialization.Serializable

@Serializable
data class ScheduleNoticeWindowDto(val startsAt: String, val endsAt: String)
@Serializable
data class ScheduleNoticeDetailDto(
    val itemId: String, val accountId: String, val kind: String, val action: String,
    val eventRevision: Int, val currentRevision: Int, val currentStatus: String,
    val label: String, val branchName: String, val reservationStatus: String? = null, val changedAt: String,
    val before: ScheduleNoticeWindowDto? = null, val announced: ScheduleNoticeWindowDto? = null,
    val current: ScheduleNoticeWindowDto? = null
)
