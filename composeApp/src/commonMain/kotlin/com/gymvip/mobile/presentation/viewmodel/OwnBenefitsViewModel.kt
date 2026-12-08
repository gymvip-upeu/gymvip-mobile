package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.domain.usecase.OwnBenefitsUseCases
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class OwnBenefitsUiState(val loading: Boolean = false, val data: OwnBenefits? = null, val page: Int = 0, val requestPage: Int = 0, val pending: PendingBenefitAction? = null, val pendingError: Boolean = false, val error: String? = null, val writing: Boolean = false, val editing: Boolean = false, val preferences: BenefitPreferences? = null, val proposal: BenefitDraft? = null, val confirmed: Boolean = false, val notice: String? = null, val backPage: Int? = null, val backRequestPage: Int? = null)
class OwnBenefitsViewModel(private val cases: OwnBenefitsUseCases, private val account: String, private val onChanged: () -> Unit = {}, private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)) {
    private val mutable = MutableStateFlow(OwnBenefitsUiState()); val uiState: StateFlow<OwnBenefitsUiState> = mutable.asStateFlow()
    private var started = false; private var changing = false
    fun loadOnce() {
        if (started) return; started = true; mutable.value = mutable.value.copy(loading = true)
        scope.launch {
            val cached = cases.latestCached(account).getOrNull()
            if (cached != null) mutable.value = mutable.value.copy(data = cached, page = cached.page, requestPage = cached.requestPage)
            update()
        }
    }
    fun refresh() {
        val state = mutable.value; if (state.loading || changing || state.editing || state.proposal != null) return
        mutable.value = state.copy(loading = true, error = null)
        scope.launch { val cached = cases.cached(account, state.page, state.requestPage).getOrNull(); if (cached != null) mutable.value = mutable.value.copy(data = cached); update() }
    }
    private suspend fun update(message: String? = null, notice: String? = null) {
        val pending = cases.pending(account); val state = mutable.value; val data = cases.load(account, state.page, state.requestPage)
        val forbidden = data.exceptionOrNull() is AppError.Unauthorized || data.exceptionOrNull() is AppError.Forbidden
        mutable.value = mutable.value.copy(loading = false, writing = false, data = data.getOrNull(), pending = pending.getOrNull(), pendingError = pending.isFailure, error = message ?: pending.exceptionOrNull()?.message ?: data.exceptionOrNull()?.message, notice = notice ?: mutable.value.notice, backPage = if (data.isSuccess || forbidden) null else mutable.value.backPage, backRequestPage = if (data.isSuccess || forbidden) null else mutable.value.backRequestPage)
    }
    private fun writable(): Boolean { val state = mutable.value; return !state.loading && !changing && state.pending == null && !state.pendingError && state.data?.isCached == false }
    fun editPreferences() { if (!writable()) return; mutable.value = mutable.value.copy(editing = true, preferences = mutable.value.data?.preferences, error = null) }
    fun discardPreferences() { if (!changing) mutable.value = mutable.value.copy(editing = false, preferences = null, proposal = null, confirmed = false) }
    fun toggleCategory(category: String) { if (!writable() || category !in benefitCategories) return; val p = mutable.value.preferences ?: return; val categories = if (category in p.categories) p.categories - category else (p.categories + category).sorted(); mutable.value = mutable.value.copy(preferences = p.copy(categories = categories)) }
    fun sortOrder(value: String) { if (writable() && value in benefitSortOrders) mutable.value = mutable.value.copy(preferences = mutable.value.preferences?.copy(sortOrder = value)) }
    fun onlyAffordable(value: Boolean) { if (writable()) mutable.value = mutable.value.copy(preferences = mutable.value.preferences?.copy(onlyAffordable = value)) }
    fun prepare(action: String, entity: String? = null) {
        if (!writable()) return; val data = mutable.value.data ?: return
        try { val value = prepareBenefitAction(data, action, entity, mutable.value.preferences); mutable.value = mutable.value.copy(proposal = value, confirmed = false, error = null) }
        catch (error: AppError) { mutable.value = mutable.value.copy(error = error.message) }
    }
    fun confirmReview(value: Boolean) { if (!changing) mutable.value = mutable.value.copy(confirmed = value) }
    fun dismiss() { if (!changing) mutable.value = mutable.value.copy(proposal = null, confirmed = false) }
    fun confirm() { val state = mutable.value; val value = state.proposal ?: return; if (!state.confirmed || !writable()) return; mutate(value.action) { cases.change(account, value, true) } }
    fun recover() { if (!changing && !mutable.value.loading && mutable.value.pending != null) mutate(mutable.value.pending!!.action) { cases.recover(account) } }
    private fun mutate(action: String, operation: suspend () -> Result<Unit>) {
        if (changing) return; changing = true; mutable.value = mutable.value.copy(writing = true, error = null)
        scope.launch { try {
            val result = operation(); mutable.value = mutable.value.copy(editing = false, preferences = null, proposal = null, confirmed = false, page = if (action == "PREFERENCES") 0 else mutable.value.page, requestPage = if (action != "PREFERENCES") 0 else mutable.value.requestPage, backPage = null, backRequestPage = null)
            if (result.isSuccess && action != "PREFERENCES") onChanged()
            update(message = result.exceptionOrNull()?.message, notice = if (result.isSuccess) if (action == "PREFERENCES") "Personalización guardada en tu sede." else if (action == "CANCEL") "Solicitud cancelada y puntos reintegrados, sin aumentar el acumulado." else "Solicitud registrada. El gimnasio confirmará el cumplimiento; consulta su estado aquí." else null)
        } finally { changing = false; mutable.value = mutable.value.copy(writing = false) } }
    }
    fun page(delta: Int, requests: Boolean = false) {
        val state = mutable.value; val data = state.data ?: return; if (state.loading || changing || state.editing || state.proposal != null) return
        val current = if (requests) data.requestPage else data.page; val next = current + delta
        if (next !in 0..5000 || delta !in setOf(-1, 1) || delta > 0 && !(if (requests) data.hasMoreRequests else data.hasNext)) return
        mutable.value = state.copy(page = if (requests) state.page else next, requestPage = if (requests) next else state.requestPage, data = null, backPage = data.page, backRequestPage = data.requestPage); refresh()
    }
    fun backToSavedPage() {
        val state = mutable.value; val page = state.backPage ?: return; val requestPage = state.backRequestPage ?: return
        if (state.loading || changing || state.editing || state.proposal != null) return
        mutable.value = state.copy(page = page, requestPage = requestPage, data = null, backPage = null, backRequestPage = null); refresh()
    }
    fun onCleared() { scope.cancel() }
}
