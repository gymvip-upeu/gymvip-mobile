package com.gymvip.mobile.data.mapper

import com.gymvip.mobile.data.remote.dto.*
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate

private val agendaId = Regex("^[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}$")
private fun agendaInvalid(): Nothing = throw AppError.Validation("No pudimos interpretar la cita. Actualiza la consulta de beneficios.")
fun BenefitAppointmentDto.toBenefitAppointment(): BenefitAppointment {
    val start = runCatching { Instant.parse(startsAt) }.getOrElse { agendaInvalid() }
    val end = runCatching { Instant.parse(endsAt) }.getOrElse { agendaInvalid() }
    val seconds = end.epochSeconds - start.epochSeconds
    if (!agendaId.matches(id) || code != "CIT-" + id.take(8).uppercase() || responsibleName.isBlank() || responsibleName.length > 241 || revision < 0 || status !in benefitAppointmentStates || seconds !in 900L..10800L || seconds % 900L != 0L || start.nanosecondsOfSecond != 0 || end.nanosecondsOfSecond != 0) agendaInvalid()
    return BenefitAppointment(id, code, startsAt, endsAt, responsibleName, status, revision)
}
fun AssignedBenefitAgendaDto.toAssignedBenefitAgenda(account: String, expectedPage: Int): AssignedBenefitAgenda {
    if (accountId != account || listOf(accountId, organizationId, branchId).any { !agendaId.matches(it) } || !assignedOnly || canManage || page != expectedPage || page !in 0..5000 || items.size > 25 || items.map { it.requestId }.distinct().size != items.size) agendaInvalid()
    runCatching { Instant.parse(generatedAt); val start = LocalDate.parse(from); val end = LocalDate.parse(until); LocalDate.parse(today); require(end.toEpochDays() - start.toEpochDays() in 0..30) }.getOrElse { agendaInvalid() }
    val entries = items.map { r ->
        if (!agendaId.matches(r.requestId) || r.requestCode != "CAN-" + r.requestId.take(8).uppercase() || r.requestRevision < 0 || r.requestStatus !in benefitRequestStates || r.responsibleId != account || r.canManage || r.benefitTitle.isBlank() || r.memberName.isBlank() || r.branchName.isBlank()) agendaInvalid()
        runCatching { LocalDate.parse(r.expiresOn) }.getOrElse { agendaInvalid() }
        AssignedBenefitEntry(r.requestCode, r.requestStatus, r.benefitTitle, r.memberName, r.branchName, r.appointment.toBenefitAppointment())
    }
    return AssignedBenefitAgenda(accountId, organizationId, branchId, generatedAt, from, until, entries, page, hasNext)
}
