package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.domain.repository.AuthRepository
import com.gymvip.mobile.domain.repository.AuthState
import com.gymvip.mobile.domain.repository.DirectorySessionStarted
import com.gymvip.mobile.domain.repository.MfaChallengePendingException
import com.gymvip.mobile.domain.usecase.ActivateAccountUseCase
import com.gymvip.mobile.domain.usecase.LoginUseCase
import com.gymvip.mobile.domain.usecase.MemberPasswordPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val directoryOnly: Boolean = false,
    val directoryAccountId: String? = null,
    val mustChangePassword: Boolean = false,
    val mfaRequired: Boolean = false,
    val mfaChallengeToken: String? = null,
    val mfaEmail: String? = null,
    val mfaMessage: String? = null,
    val accessEmail: String? = null,
    val isCachedOffline: Boolean = false,
    val authenticatedProfile: MemberProfile? = null,
    val rememberedIdentifier: String? = null,
    val rememberedPassword: String? = null,
    val secureCredentialStorageAvailable: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val preferenceAccountId: String?
        get() = (authenticatedProfile?.accountId?.takeIf { isAuthenticated }
            ?: directoryAccountId?.takeIf { directoryOnly })?.takeIf { it.isNotBlank() }
}

class AuthViewModel(
    private val loginUseCase: LoginUseCase,
    private val activateAccountUseCase: ActivateAccountUseCase,
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) {
    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            val rememberedIdentifier = authRepository.getRememberedIdentifier()
            _uiState.value = _uiState.value.copy(
                rememberedIdentifier = rememberedIdentifier,
                rememberedPassword = null,
                secureCredentialStorageAvailable = false
            )
        }

        authRepository.getAuthState().onEach { state ->
            when (state) {
                AuthState.DirectoryOnly -> {
                    val directoryAccountId = authRepository.getStoredAccountId()
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAuthenticated = false,
                        directoryOnly = true,
                        directoryAccountId = directoryAccountId,
                        mustChangePassword = false,
                        mfaRequired = false,
                        authenticatedProfile = null,
                        errorMessage = null
                    )
                }
                is AuthState.Loading -> {
                    _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
                }
                is AuthState.Authenticated -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        directoryOnly = false,
                        directoryAccountId = null,
                        mustChangePassword = false,
                        mfaRequired = false,
                        mfaChallengeToken = null,
                        mfaEmail = null,
                        mfaMessage = null,
                        accessEmail = null,
                        isCachedOffline = state.isCachedOffline,
                        authenticatedProfile = state.profile,
                        errorMessage = null
                    )
                }
                is AuthState.MfaChallengeRequired -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAuthenticated = false,
                        mfaRequired = true,
                        mfaChallengeToken = state.challengeToken,
                        mfaEmail = state.email,
                        mfaMessage = state.message,
                        errorMessage = null
                    )
                }
                is AuthState.PasswordChangeRequired -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isAuthenticated = false,
                        mustChangePassword = true,
                        accessEmail = state.email,
                        authenticatedProfile = null,
                        errorMessage = null
                    )
                }
                is AuthState.Unauthenticated -> {
                    _uiState.value = _uiState.value.copy(
                        directoryOnly = false,
                        directoryAccountId = null,
                        isLoading = false,
                        isAuthenticated = false,
                        mustChangePassword = false,
                        accessEmail = null,
                        isCachedOffline = false,
                        authenticatedProfile = null
                    )
                }
                is AuthState.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = state.message
                    )
                }
                AuthState.Idle -> Unit
            }
        }.launchIn(scope)

        checkSession()
    }

    fun checkSession() {
        scope.launch {
            authRepository.checkExistingSession()
        }
    }

    fun createFirstPassword(password: String, confirmation: String) {
        if (_uiState.value.isLoading) return
        if (password != confirmation || password.length < 12 || password.encodeToByteArray().size > 72 ||
            !password.any { it in 'A'..'Z' } || !password.any { it in 'a'..'z' } || !password.any { it in '0'..'9' }) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Confirma una contraseña diferente de la temporal, de al menos 12 caracteres, con mayúsculas, minúsculas y números (máximo 72 bytes)."
            )
            return
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = authRepository.createFirstPassword(password)
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                errorMessage = result.exceptionOrNull()?.message,
                successMessage = if (result.isSuccess) "Contraseña creada. Ingresa con tu correo y tu nueva contraseña." else null
            )
        }
    }

    fun login(email: String, pass: String, rememberCredentials: Boolean = false) {
        scope.launch {
            if (!rememberCredentials) {
                authRepository.clearRememberedIdentifier()
                authRepository.clearRememberedPassword()
                _uiState.value = _uiState.value.copy(
                    rememberedIdentifier = null,
                    rememberedPassword = null
                )
            }

            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = loginUseCase(email, pass)
            result.fold(
                onSuccess = { profile ->
                    com.gymvip.mobile.telemetry.VipAnalyticsTracker.logEvent(
                        "login",
                        mapOf("method" to "password", "role" to (profile.roles.firstOrNull() ?: "CLIENTE"))
                    )
                    if (rememberCredentials) {
                        authRepository.saveRememberedIdentifier(email.trim())
                        authRepository.clearRememberedPassword()
                        _uiState.value = _uiState.value.copy(
                            rememberedIdentifier = email.trim(),
                            rememberedPassword = null,
                            secureCredentialStorageAvailable = false
                        )
                    }
                },
                onFailure = { error ->
                    if (_uiState.value.mustChangePassword || error is DirectorySessionStarted) return@fold
                    if (error !is MfaChallengePendingException) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Error al autenticar"
                        )
                    }
                }
            )
        }
    }

    fun verifyMfaLogin(code: String) {
        val challengeToken = _uiState.value.mfaChallengeToken ?: return
        if (code.trim().isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Ingrese su código TOTP o recuperación.")
            return
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = authRepository.verifyMfaLogin(challengeToken, code)
            result.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Código MFA inválido o expirado."
                )
            }
        }
    }

    fun cancelMfaChallenge() {
        _uiState.value = _uiState.value.copy(
            mfaRequired = false,
            mfaChallengeToken = null,
            mfaEmail = null,
            mfaMessage = null,
            errorMessage = null
        )
    }

    fun activateAccount(token: String, newPass: String, confirmPass: String) {
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, successMessage = null)
            val result = activateAccountUseCase(token, newPass, confirmPass)
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        successMessage = "¡Cuenta activada con éxito! Ya puede iniciar sesión con su nueva contraseña."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Error en activación"
                    )
                }
            )
        }
    }

    fun requestOwnPasswordReset(onComplete: (Result<String>) -> Unit) {
        if (_uiState.value.isLoading) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, successMessage = null)
            val result = authRepository.requestOwnPasswordReset()
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                errorMessage = result.exceptionOrNull()?.message,
                successMessage = result.getOrNull()
            )
            onComplete(result)
        }
    }

    fun requestPasswordReset(email: String, onComplete: (Result<String>) -> Unit = {}) {
        val trimmed = email.trim()
        if (!trimmed.contains("@") || trimmed.endsWith("@")) {
            val err = "Ingresa un correo electrónico válido"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            onComplete(Result.failure(IllegalArgumentException(err)))
            return
        }

        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, successMessage = null)
            val result = authRepository.requestPasswordReset(trimmed)
            result.fold(
                onSuccess = { msg ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        successMessage = msg,
                        errorMessage = null
                    )
                    onComplete(Result.success(msg))
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Error al solicitar restablecimiento"
                    )
                    onComplete(Result.failure(error))
                }
            )
        }
    }

    fun confirmPasswordReset(
        token: String,
        newPass: String,
        confirmPass: String,
        onComplete: (Result<String>) -> Unit = {}
    ) {
        val trimmedToken = token.trim()
        if (trimmedToken.isBlank()) {
            val err = "Ingresa el código o token de recuperación"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            onComplete(Result.failure(IllegalArgumentException(err)))
            return
        }
        if (!MemberPasswordPolicy.isValid(newPass)) {
            val err = MemberPasswordPolicy.HINT
            _uiState.value = _uiState.value.copy(errorMessage = err)
            onComplete(Result.failure(IllegalArgumentException(err)))
            return
        }
        if (newPass != confirmPass) {
            val err = "Las contraseñas no coinciden"
            _uiState.value = _uiState.value.copy(errorMessage = err)
            onComplete(Result.failure(IllegalArgumentException(err)))
            return
        }

        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, successMessage = null)
            val result = authRepository.confirmPasswordReset(trimmedToken, newPass)
            result.fold(
                onSuccess = { msg ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        successMessage = msg,
                        errorMessage = null,
                        rememberedIdentifier = null,
                        rememberedPassword = null
                    )
                    onComplete(Result.success(msg))
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Error al actualizar contraseña"
                    )
                    onComplete(Result.failure(error))
                }
            )
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, successMessage = null)
    }

    fun logout() {
        scope.launch {
            authRepository.logout()
        }
    }

    fun onCleared() {
        scope.cancel()
    }
}
