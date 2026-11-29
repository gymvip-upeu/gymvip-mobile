package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.AccountStatus
import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.domain.model.MembershipSummary
import com.gymvip.mobile.domain.model.PaymentSummary
import com.gymvip.mobile.domain.model.MemberCheckInResult
import com.gymvip.mobile.data.remote.dto.AccountDeletionResultDto
import com.gymvip.mobile.domain.repository.MemberRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StaffProfileAccessTest {
    @Test
    fun everyStaffRoleUsesAuthenticatedIdentityWithoutMemberQueries() = runTest {
        val roles = listOf("SUPER_ADMIN", "SOPORTE_PLATAFORMA", "ADMIN_EMPRESA", "GERENTE_GENERAL",
            "GERENTE_SEDE", "RECEPCION", "ENTRENADOR", "AUDITOR_EMPRESA", "CONTADOR",
            "RECURSOS_HUMANOS", "ADMIN", "GERENTE", "AUDITOR")
        roles.forEach { role ->
            val profile = profile(role)
            val repository = ProfileAccessRepository(profile)
            val viewModel = ProfileViewModel(repository, profile.accountId, backgroundScope,
                isStaff = true, initialProfile = profile)
            runCurrent()
            viewModel.refresh()
            var saved = false
            viewModel.saveProfile("Dato", "Nuevo", "", onSaved = { saved = true })
            runCurrent()
            assertEquals(0, repository.memberCalls, role)
            assertEquals(profile, viewModel.uiState.value.profile, role)
            assertFalse(saved, role)
            assertTrue(viewModel.uiState.value.errorMessage != null, role)
        }
    }

    @Test
    fun clientStillLoadsItsOwnProfileFromMemberRepository() = runTest {
        val profile = profile("CLIENTE")
        val repository = ProfileAccessRepository(profile)
        val viewModel = ProfileViewModel(repository, profile.accountId, backgroundScope)
        runCurrent()
        assertEquals(2, repository.memberCalls)
        assertEquals(profile, viewModel.uiState.value.profile)
    }

    private fun profile(role: String) = MemberProfile("account-$role", "test@example.test", "Cuenta", "Prueba",
        "DNI", "", null, AccountStatus.ACTIVO, "2026-11-29T00:00:00Z", listOf(role))
}

private class ProfileAccessRepository(private val profile: MemberProfile) : MemberRepository {
    var memberCalls = 0
    override fun observeProfile(accountId: String) = flowOf(profile).also { memberCalls++ }
    override fun observeMembership(accountId: String) = flowOf<MembershipSummary?>(null)
    override fun observePayments(accountId: String) = flowOf(emptyList<PaymentSummary>())
    override suspend fun refreshProfile(accountId: String): Result<MemberProfile> {
        memberCalls++
        return Result.success(profile)
    }
    override suspend fun updateOwnProfile(accountId: String, firstName: String, lastName: String, phone: String): Result<MemberProfile> = error("Unexpected member edit")
    override suspend fun refreshMembership(accountId: String): Result<MembershipSummary> = error("Unexpected membership query")
    override suspend fun refreshPayments(accountId: String): Result<List<PaymentSummary>> = error("Unexpected payment query")
    override suspend fun checkInWithReceptionQr(challenge: String): Result<MemberCheckInResult> = error("Unexpected check-in")
    override suspend fun requestAccountDeletion(reason: String): Result<AccountDeletionResultDto> = error("Unexpected deletion")
    override suspend fun clearLocalData(accountId: String) {}
}
