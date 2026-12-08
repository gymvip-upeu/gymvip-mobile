package com.gymvip.mobile.domain.model

enum class ScheduleNoticeKind { CLASS, SHIFT }
enum class ScheduleNoticeAction { RESCHEDULE, EDIT, CANCEL }
data class ScheduleNoticeWindow(val startsAt: String, val endsAt: String)
data class ScheduleNoticeDetail(
    val itemId: String, val accountId: String, val kind: ScheduleNoticeKind, val action: ScheduleNoticeAction,
    val eventRevision: Int, val currentRevision: Int, val currentStatus: String,
    val label: String, val branchName: String, val reservationStatus: String?, val changedAt: String,
    val before: ScheduleNoticeWindow?, val announced: ScheduleNoticeWindow?, val current: ScheduleNoticeWindow?
) {
    val changedAgain: Boolean get() = currentRevision > eventRevision
    val cancelled: Boolean get() = currentStatus == "CANCELADA" || currentStatus == "CANCELADO"
}
private val noticeUuid = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
fun isScheduleNoticeId(id: String): Boolean = noticeUuid.matches(id.removePrefix("schedule:"))
val InboxItem.isScheduleNotice: Boolean get() = category == InboxCategory.HORARIO || id.startsWith("schedule:") && isScheduleNoticeId(id)
