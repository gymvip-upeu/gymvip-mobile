package com.gymvip.mobile.domain.usecase
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.AssignedBenefitAgenda
import com.gymvip.mobile.domain.repository.BenefitAgendaRepository
class GetAssignedBenefitAgendaUseCase(private val repository: BenefitAgendaRepository) {
    suspend operator fun invoke(accountId: String, page: Int): Result<AssignedBenefitAgenda> = if (page !in 0..5000 || accountId.isBlank()) Result.failure(AppError.Validation("Selecciona una página de tu agenda.")) else repository.loadAssigned(accountId, page)
}
