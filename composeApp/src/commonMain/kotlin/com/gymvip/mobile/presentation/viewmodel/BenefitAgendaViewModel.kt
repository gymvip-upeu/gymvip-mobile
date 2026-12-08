package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.AssignedBenefitAgenda
import com.gymvip.mobile.domain.usecase.GetAssignedBenefitAgendaUseCase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class BenefitAgendaUiState(val loading: Boolean = false, val data: AssignedBenefitAgenda? = null, val page: Int = 0, val error: String? = null)
class BenefitAgendaViewModel(private val load: GetAssignedBenefitAgendaUseCase, private val account: String, private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)) {
    private val mutable = MutableStateFlow(BenefitAgendaUiState()); val uiState: StateFlow<BenefitAgendaUiState> = mutable.asStateFlow(); private var started = false
    fun loadOnce() { if (!started) { started = true; refresh() } }
    fun refresh() { if (!mutable.value.loading) fetch(mutable.value.page) }
    private fun fetch(page: Int) { mutable.value = BenefitAgendaUiState(loading = true, page = page); scope.launch { val result = load(account, page); mutable.value = BenefitAgendaUiState(data = result.getOrNull(), page = page, error = result.exceptionOrNull()?.message) } }
    fun page(delta: Int) { val s = mutable.value; if (s.loading || delta !in setOf(-1, 1) || s.page + delta !in 0..5000 || delta > 0 && s.data?.hasNext != true) return; fetch(s.page + delta) }
    fun onCleared() { scope.cancel() }
}
