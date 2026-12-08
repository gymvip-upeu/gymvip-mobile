package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.mapper.toAssignedBenefitAgenda
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.repository.BenefitAgendaRepository
import kotlinx.coroutines.CancellationException

/** Staff schedules contain member information: fresh authorization required, no persistent cache. */
class BenefitAgendaRepositoryImpl(private val api: MemberApi, private val tokens: SecureTokenStore) : BenefitAgendaRepository {
    private data class Session(val account: String, val token: String, val roles: List<String>, val origin: String)
    private suspend fun current(s: Session): Boolean = tokens.getAccountId() == s.account &&
        tokens.getAccessToken() == s.token && tokens.getAccountRoles().sorted() == s.roles &&
        api.snapshotOrigin == s.origin && GymVipHttpClient.baseUrl.trimEnd('/') == s.origin

    override suspend fun loadAssigned(accountId: String, page: Int): Result<AssignedBenefitAgenda> {
        return try {
            val token = tokens.getAccessToken()?.takeIf { it.isNotBlank() } ?: throw AppError.Unauthorized()
            val s = Session(accountId, token, tokens.getAccountRoles().sorted(), api.snapshotOrigin)
            val normalized = s.roles.normalizedAccountRoles().toSet()
            if (!current(s) || normalized.any { it in setOf("SUPER_ADMIN", "SOPORTE_PLATAFORMA", "CLIENTE") } ||
                normalized.none { it in setOf("ADMIN_EMPRESA", "ADMIN", "GERENTE_GENERAL", "GERENTE", "GERENTE_SEDE", "RECEPCION", "CAJERO", "ENTRENADOR", "ENTRENADOR_JEFE") }) {
                throw AppError.Forbidden("Tu cuenta no tiene una agenda de beneficios de sede.")
            }
            val response = api.getAssignedBenefitAgenda(s.token, s.origin, page)
            if (!current(s)) throw AppError.Unauthorized()
            val dto = response.getOrElse { throw it }
            val value = dto.toAssignedBenefitAgenda(accountId, page)
            if (!current(s)) throw AppError.Unauthorized()
            Result.success(value)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: AppError) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(AppError.Sync("No pudimos consultar tu agenda. Reintenta con conexión."))
        }
    }
}
