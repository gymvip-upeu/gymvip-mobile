package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.OwnLoyalty
import com.gymvip.mobile.domain.model.PendingLoyaltyChange
import com.gymvip.mobile.domain.usecase.OwnLoyaltyUseCases
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class OwnLoyaltyUiState(
    val loading: Boolean = false, val data: OwnLoyalty? = null, val pending: PendingLoyaltyChange? = null,
    val error: String? = null, val pendingError: Boolean = false, val writing: Boolean = false,
    val desiredEnrollment: Boolean? = null, val consentReviewed: Boolean = false, val notice: String? = null,
    val desiredCampaignConsent: Boolean? = null
)

class OwnLoyaltyViewModel(private val cases: OwnLoyaltyUseCases, private val accountId: String,
                         private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)) {
    private val mutable = MutableStateFlow(OwnLoyaltyUiState())
    val uiState: StateFlow<OwnLoyaltyUiState> = mutable.asStateFlow()
    private var started = false
    private var changing = false
    fun loadOnce() { if (!started) { started = true; refresh() } }
    fun refresh() {
        if (mutable.value.loading || changing || mutable.value.desiredEnrollment != null || mutable.value.desiredCampaignConsent != null) return
        mutable.value = mutable.value.copy(loading = true, error = null)
        scope.launch {
            val cached = cases.cached(accountId).getOrNull()
            if (cached != null) mutable.value = mutable.value.copy(data = cached)
            update()
        }
    }
    private suspend fun update(message: String? = null, notice: String? = null) {
        val pending = cases.pending(accountId)
        val data = cases.load(accountId)
        mutable.value = mutable.value.copy(loading = false, data = data.getOrNull(), pending = pending.getOrNull(),
            pendingError = pending.isFailure, writing = false,
            error = message ?: pending.exceptionOrNull()?.message ?: data.exceptionOrNull()?.message,
            notice = notice ?: mutable.value.notice)
    }
    fun prepare() {
        val state = mutable.value; val data = state.data ?: return
        if (state.writing || state.loading || state.pending != null || state.pendingError || data.isCached || !data.canManage) return
        mutable.value = state.copy(desiredEnrollment = !data.enrolled, desiredCampaignConsent = null, consentReviewed = false, error = null)
    }
    fun externalPointsChanged() {
        val state = mutable.value
        if (state.loading || changing || state.desiredEnrollment != null || state.desiredCampaignConsent != null) mutable.value = state.copy(notice = "Se registró una operación de beneficio. Cierra o termina el cambio actual y actualiza fidelización para consultar el saldo.")
        else refresh()
    }
    fun prepareCampaignConsent() {
        val state = mutable.value; val data = state.data ?: return; val preference = data.campaignPreference ?: return
        if (state.writing || state.loading || state.pending != null || state.pendingError || data.isCached || !data.canManage) return
        mutable.value = state.copy(desiredEnrollment = null, desiredCampaignConsent = !preference.enabled, consentReviewed = false, error = null)
    }
    fun reviewConsent(confirmed: Boolean) { if (!changing) mutable.value = mutable.value.copy(consentReviewed = confirmed) }
    fun dismiss() { if (!changing) mutable.value = mutable.value.copy(desiredEnrollment = null, desiredCampaignConsent = null, consentReviewed = false) }
    fun confirm() {
        val state = mutable.value; val data = state.data ?: return; val target = state.desiredCampaignConsent ?: state.desiredEnrollment ?: return
        if (changing || state.pending != null || state.pendingError || !state.consentReviewed) return
        mutate { if (state.desiredCampaignConsent != null) cases.campaignConsent(accountId, data, target, state.consentReviewed) else cases.enroll(accountId, data, target, state.consentReviewed) }
    }
    fun recover() { if (!changing && mutable.value.pending != null) mutate { cases.recover(accountId) } }
    private fun mutate(action: suspend () -> Result<Unit>) {
        if (changing) return
        changing = true; mutable.value = mutable.value.copy(writing = true, error = null)
        scope.launch {
            try {
                val result = action()
                mutable.value = mutable.value.copy(desiredEnrollment = null, desiredCampaignConsent = null, consentReviewed = false)
                update(message = result.exceptionOrNull()?.message, notice = if (result.isSuccess) "Cambio voluntario registrado. Actualizamos el estado de puntos y novedades; no cambian pagos, correo o WhatsApp." else null)
            } finally { changing = false; mutable.value = mutable.value.copy(writing = false) }
        }
    }
    fun onCleared() { scope.cancel() }
}
