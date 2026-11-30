package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.MemberProfile
import com.gymvip.mobile.domain.model.isValidContactPhone
import com.gymvip.mobile.domain.model.isValidPersonName
import com.gymvip.mobile.domain.repository.MemberRepository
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

data class ProfileUiState(
    val profile: MemberProfile? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

class ProfileViewModel(
    private val memberRepository: MemberRepository,
    private val accountId: String,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val isStaff: Boolean = false,
    initialProfile: MemberProfile? = null
) {
    private val _uiState = MutableStateFlow(ProfileUiState(profile = initialProfile))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        if (!isStaff) {
            memberRepository.observeProfile(accountId).onEach { profile ->
                _uiState.value = _uiState.value.copy(profile = profile)
            }.launchIn(scope)
            refresh()
        }
    }

    fun refresh() {
        if (isStaff) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            memberRepository.refreshProfile(accountId)
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }

    fun saveProfile(firstName: String, lastName: String, phone: String, onSaved: () -> Unit) {
        if (isStaff) {
            _uiState.value = _uiState.value.copy(errorMessage = "Actualiza tus datos de personal desde Mi perfil en el portal web.")
            return
        }
        if (!isValidPersonName(firstName) || !isValidPersonName(lastName) || !isValidContactPhone(phone)) {
            _uiState.value = _uiState.value.copy(errorMessage = "Revisa los nombres y el teléfono antes de guardar.")
            return
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            val result = memberRepository.updateOwnProfile(accountId, firstName.trim(), lastName.trim(), phone.trim())
            result.fold(
                onSuccess = { profile ->
                    _uiState.value = _uiState.value.copy(isSaving = false, profile = profile)
                    onSaved()
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "No se pudieron guardar los cambios."
                    )
                }
            )
        }
    }

    fun onCleared() {
        scope.cancel()
    }
}
