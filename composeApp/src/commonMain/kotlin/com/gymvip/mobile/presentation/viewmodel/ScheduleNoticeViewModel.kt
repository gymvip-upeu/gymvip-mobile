package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.ScheduleNoticeDetail
import com.gymvip.mobile.domain.usecase.GetScheduleNoticeUseCase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ScheduleNoticeUiState(val itemId: String? = null, val loading: Boolean = false,
    val detail: ScheduleNoticeDetail? = null, val error: String? = null)

class ScheduleNoticeViewModel(private val load: GetScheduleNoticeUseCase, private val accountId: String,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)) {
    private val state = MutableStateFlow(ScheduleNoticeUiState())
    val uiState: StateFlow<ScheduleNoticeUiState> = state.asStateFlow()
    private var request: Job? = null
    private var generation = 0L
    fun open(itemId: String) {
        request?.cancel()
        val version = ++generation
        state.value = ScheduleNoticeUiState(itemId = itemId, loading = true)
        request = scope.launch {
            val result = load(accountId, itemId)
            if (version != generation) return@launch
            state.value = ScheduleNoticeUiState(itemId = itemId, detail = result.getOrNull(), error = result.exceptionOrNull()?.let(::message))
        }
    }
    fun close() { generation++; request?.cancel(); state.value = ScheduleNoticeUiState() }
    fun onCleared() { close(); scope.cancel() }
    private fun message(error: Throwable): String = when (error) {
        is AppError.Network -> "Sin conexión. El aviso es histórico; consulta el horario actual cuando vuelva la red."
        is AppError.Unauthorized -> "Tu sesión cambió o venció. Vuelve a ingresar."
        is AppError.Forbidden, is AppError.NotFound -> "El horario ya no está disponible para esta cuenta o sede. Consulta al gimnasio."
        is AppError.Server -> "No pudimos consultar el horario actual. Reintenta más tarde."
        else -> "No se pudo confirmar el horario actual. Reintenta con conexión."
    }
}
