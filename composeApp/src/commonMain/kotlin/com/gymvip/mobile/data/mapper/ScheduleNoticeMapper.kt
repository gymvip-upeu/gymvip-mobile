package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.ScheduleNoticeDetailDto
import com.gymvip.mobile.data.remote.dto.ScheduleNoticeWindowDto
import com.gymvip.mobile.data.remote.dto.InboxItemDto
import com.gymvip.mobile.domain.model.*
import kotlinx.datetime.Instant

fun InboxItemDto.toScheduleInboxItem(account: String, item: String): InboxItem {
    require(id == item && accountId == account && isScheduleNoticeId(id) && category == "HORARIO")
    require(title.isNotBlank() && title.length <= 120 && message.isNotBlank() && message.length <= 500)
    require(!archived || archivable)
    Instant.parse(createdAt)
    return InboxItem(id, account, title, message, InboxCategory.HORARIO, createdAt, isRead, archivable, archived)
}

fun ScheduleNoticeDetailDto.toScheduleNotice(account: String, item: String): ScheduleNoticeDetail {
    require(accountId == account && itemId == item && isScheduleNoticeId(item))
    val type = ScheduleNoticeKind.valueOf(kind)
    val change = ScheduleNoticeAction.valueOf(action)
    require(if (type == ScheduleNoticeKind.CLASS) change == ScheduleNoticeAction.RESCHEDULE else change != ScheduleNoticeAction.RESCHEDULE)
    require(eventRevision > 0 && currentRevision >= eventRevision)
    require(label.isNotBlank() && label.length <= 250 && branchName.isNotBlank() && branchName.length <= 250)
    require(Regex("[A-Z_]{1,32}").matches(currentStatus))
    require(reservationStatus == null || type == ScheduleNoticeKind.CLASS && reservationStatus in setOf("RESERVADA", "LISTA_ESPERA", "CANCELADA"))
    Instant.parse(changedAt)
    fun window(value: ScheduleNoticeWindowDto?): ScheduleNoticeWindow? {
        if (value == null) return null
        require(value.startsAt.endsWith("-05:00") && value.endsAt.endsWith("-05:00"))
        val length = (Instant.parse(value.endsAt) - Instant.parse(value.startsAt)).inWholeSeconds
        require(length > 0 && length <= (if (type == ScheduleNoticeKind.CLASS) 480L else 960L) * 60L)
        return ScheduleNoticeWindow(value.startsAt, value.endsAt)
    }
    return ScheduleNoticeDetail(itemId, accountId, type, change, eventRevision, currentRevision, currentStatus,
        label, branchName, reservationStatus, changedAt, window(before), window(announced), window(current))
}
