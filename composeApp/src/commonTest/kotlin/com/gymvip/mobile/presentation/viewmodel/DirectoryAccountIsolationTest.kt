package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.domain.repository.AuthRepository
import com.gymvip.mobile.domain.repository.AuthState
import com.gymvip.mobile.domain.usecase.ActivateAccountUseCase
import com.gymvip.mobile.domain.usecase.LoginUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DirectoryAccountIsolationTest {
    @Test
    fun loginAcceptsDniWithLeadingZerosAndMemberCode() = runTest {
        val repository = DirectoryAuthRepository()
        val login = LoginUseCase(repository)
        login(" 00123456 ", "test-password")
        assertEquals("00123456", repository.loginIdentifier)
        login("MAR-ABC123", "test-password")
        assertEquals("MAR-ABC123", repository.loginIdentifier)
        repository.loginIdentifier = null
        login("1234567", "test-password")
        assertNull(repository.loginIdentifier)
    }

    @Test
    fun directoryPreferencesUseVerifiedAccountWithoutOpeningMemberFeatures() = runTest {
        val repository = DirectoryAuthRepository()
        val viewModel = AuthViewModel(LoginUseCase(repository), ActivateAccountUseCase(repository), repository, backgroundScope)
        runCurrent()
        repository.state.value = AuthState.DirectoryOnly("account-a")
        runCurrent()
        assertEquals("account-a", viewModel.uiState.value.directoryAccountId)
        assertTrue(viewModel.uiState.value.directoryOnly)
        assertFalse(viewModel.uiState.value.isAuthenticated)
        assertNull(viewModel.uiState.value.authenticatedProfile)

        repository.state.value = AuthState.DirectoryOnly("account-b")
        runCurrent()
        assertEquals("account-b", viewModel.uiState.value.directoryAccountId)
        assertEquals("account-b", viewModel.uiState.value.preferenceAccountId)
        assertFalse(viewModel.uiState.value.isAuthenticated)

        repository.state.value = AuthState.Unauthenticated
        runCurrent()
        assertNull(viewModel.uiState.value.directoryAccountId)
        assertNull(viewModel.uiState.value.preferenceAccountId)
    }
}

private class DirectoryAuthRepository : AuthRepository {
    val state = MutableStateFlow<AuthState>(AuthState.Unauthenticated)
    var loginIdentifier: String? = null
    override fun getAuthState() = state
    override suspend fun getStoredAccountId(): String? = error("Directory identity must travel with its auth event")
    override suspend fun checkExistingSession() = false
    override suspend fun getRememberedIdentifier(): String? = null
    override suspend fun saveRememberedIdentifier(identifier: String) {}
    override suspend fun clearRememberedIdentifier() {}
    override suspend fun login(email: String, password: String): Result<MemberProfile> {
        loginIdentifier = email
        return Result.failure(IllegalStateException("No network in test"))
    }
    override suspend fun logout(): Result<Unit> = Result.success(Unit)
    override suspend fun revokeOtherSessions(): Result<Unit> = Result.success(Unit)
    override suspend fun activateAccount(token: String, newPassword: String): Result<Unit> = Result.success(Unit)
    override suspend fun requestPasswordReset(email: String): Result<String> = error("Unused")
    override suspend fun confirmPasswordReset(token: String, newPassword: String): Result<String> = error("Unused")
}
