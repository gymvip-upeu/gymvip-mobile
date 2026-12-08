package com.gymvip.mobile.domain.repository
import com.gymvip.mobile.domain.model.AssignedBenefitAgenda
interface BenefitAgendaRepository { suspend fun loadAssigned(accountId: String, page: Int): Result<AssignedBenefitAgenda> }
