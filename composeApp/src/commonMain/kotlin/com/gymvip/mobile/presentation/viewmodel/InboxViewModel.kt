package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.InboxItem
import com.gymvip.mobile.domain.model.InboxCategory
import kotlinx.coroutines.CancellationException
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.usecase.GetInboxUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InboxUiState(
    val isLoading: Boolean = true,
    val authoritativeUnreadCount: Long? = null,
    val items: List<InboxItem> = emptyList(),
    val archivedItems: List<InboxItem> = emptyList(),
    val archivedLoading: Boolean = false,
    val archivedError: String? = null,
    val archiving: Boolean = false,
    val loadFailed: Boolean = false,
    val loadErrorMessage: String? = null,
    val readingId: String? = null,
    val readFailed: Boolean = false,
    val readErrorMessage: String? = null,
    val actionItemId: String? = null,
    val pushItemId: String? = null,
    val pushIsSchedule: Boolean = false,
    val pushItemLoading: Boolean = false,
    val pushItem: InboxItem? = null,
    val openedItemId: String? = null,
    val pushErrorMessage: String? = null
) {
    val unreadCount: Int get() = authoritativeUnreadCount?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: items.count { !it.isRead }
}

class InboxViewModel(
    private val getInboxUseCase: GetInboxUseCase,
    private val accountId: String,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    private val unreadCountLoader: (suspend (String) -> Result<Long>)? = null,
    private val scheduleNoticeLoader: (suspend (String, String) -> Result<InboxItem>)? = null
) {
    private val _uiState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null
    private var refreshQueued = false
    private var pushJob: Job? = null
    private var pushGeneration = 0L
    private var closed = false

    init {
        getInboxUseCase.observe(accountId).onEach { list ->
            _uiState.update { state ->
                val previous = state.items.associateBy { it.id }
                state.copy(items = list.filter { it.accountId == accountId }.map { item ->
                    item.copy(archivable = previous[item.id]?.archivable ?: item.archivable)
                })
            }
        }.launchIn(scope)

        refresh()
    }

    fun refresh() {
        refreshInternal(retryPush = true)
    }

    private fun refreshInternal(retryPush: Boolean) {
        if (closed) return
        if (retryPush && _uiState.value.pushIsSchedule && _uiState.value.pushItem == null && !_uiState.value.pushItemLoading) {
            _uiState.value.pushItemId?.let(::loadScheduleTarget)
        }
        if (refreshJob?.isActive == true) { refreshQueued = true; return }
        refreshJob = scope.launch {
          try {
            _uiState.update { it.copy(isLoading = true) }
            val result = getInboxUseCase.refresh(accountId)
            val count = unreadCountLoader?.invoke(accountId)?.getOrNull()
            _uiState.update { current ->
                val items = result.getOrNull()?.filter { it.accountId == accountId } ?: current.items
                val target = current.pushItemId
                val found = target != null && items.any { it.id == target }
                current.copy(items = items, authoritativeUnreadCount = count, isLoading = false, loadFailed = result.isFailure,
                    loadErrorMessage = result.exceptionOrNull()?.let(::describeInboxError),
                    openedItemId = if (current.pushIsSchedule) current.pushItem?.id else if (found) target else null,
                    pushErrorMessage = when {
                        current.pushIsSchedule -> current.pushErrorMessage
                        target == null || found -> null
                        result.isFailure -> "No pudimos descargar este aviso. Conéctate y pulsa Reintentar."
                        else -> "Este aviso ya no está disponible para tu cuenta."
                    })
            }
          } finally {
              refreshJob = null
              if (refreshQueued && !closed) { refreshQueued = false; refreshInternal(retryPush = false) }
          }
        }
    }

    fun openFromPush(itemId: String, schedule: Boolean = false) {
        if (closed) return
        pushGeneration++; pushJob?.cancel()
        _uiState.update { it.copy(pushItemId = itemId, pushIsSchedule = schedule, pushItem = null, pushItemLoading = false, pushErrorMessage = null,
            openedItemId = if (schedule) null else it.items.firstOrNull { item -> item.id == itemId && item.accountId == accountId }?.id) }
        if (schedule) loadScheduleTarget(itemId)
        refreshInternal(retryPush = false)
    }

    fun dismissPush() {
        pushGeneration++; pushJob?.cancel()
        _uiState.update { it.copy(pushItemId = null, pushIsSchedule = false, pushItem = null, pushItemLoading = false, openedItemId = null, pushErrorMessage = null) }
    }

    private fun loadScheduleTarget(itemId: String) {
        if (closed) return
        pushJob?.cancel()
        val version = ++pushGeneration
        _uiState.update { it.copy(pushItemLoading = true, pushItem = null, openedItemId = null, pushErrorMessage = null) }
        pushJob = scope.launch {
            val result: Result<InboxItem> = try { scheduleNoticeLoader?.invoke(accountId, itemId) ?: Result.failure(AppError.NotFound()) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) { Result.failure(failure) }
            if (version != pushGeneration || closed) return@launch
            val notice = result.getOrNull()?.takeIf { it.id == itemId && it.accountId == accountId && it.category == InboxCategory.HORARIO }
            _uiState.update { state -> if (state.pushItemId != itemId || !state.pushIsSchedule) state else state.copy(
                pushItem = notice, pushItemLoading = false, openedItemId = notice?.id,
                pushErrorMessage = if (notice != null) null else when (result.exceptionOrNull()) {
                    is AppError.Unauthorized -> "Tu sesión cambió o venció. Vuelve a ingresar."
                    is AppError.Forbidden, is AppError.NotFound -> "El aviso ya no está disponible para esta cuenta o sede."
                    else -> "No pudimos abrir el aviso de horario. Conéctate y pulsa Reintentar."
                }) }
        }
    }

    fun markAsRead(itemId: String) {
        if (_uiState.value.readingId != null) return
        _uiState.update { it.copy(readingId = itemId, actionItemId = itemId, readFailed = false, readErrorMessage = null) }
        scope.launch {
            val result = getInboxUseCase.markAsRead(accountId, itemId)
            if (result.isSuccess) _uiState.update { state -> state.copy(pushItem = state.pushItem?.let { if (it.id == itemId) it.copy(isRead = true, archivable = true) else it }) }
            if (result.isSuccess) refresh()
            _uiState.update { it.copy(readingId = null, readFailed = result.isFailure,
                readErrorMessage = if (it.actionItemId == itemId) result.exceptionOrNull()?.let(::describeInboxError) else it.readErrorMessage) }
        }
    }

    fun loadArchived() {
        if (_uiState.value.archivedLoading) return
        scope.launch {
            _uiState.update { it.copy(archivedLoading = true, archivedError = null) }
            val result = getInboxUseCase.loadArchived(accountId)
            _uiState.update { state -> state.copy(
                archivedItems = result.getOrNull()?.filter { it.accountId == accountId } ?: state.archivedItems,
                archivedLoading = false,
                archivedError = result.exceptionOrNull()?.let(::describeInboxError)
            ) }
        }
    }

    fun archive(itemId: String) {
        if (_uiState.value.archiving) return
        _uiState.update { it.copy(archiving = true, actionItemId = itemId, readErrorMessage = null) }
        scope.launch {
            val result = getInboxUseCase.archive(accountId, itemId)
            if (result.isSuccess && _uiState.value.pushItemId == itemId) dismissPush()
            _uiState.update { state -> state.copy(
                items = if (result.isSuccess) state.items.filterNot { it.id == itemId } else state.items,
                archiving = false,
                readErrorMessage = if (state.actionItemId == itemId) result.exceptionOrNull()?.let(::describeInboxError) else state.readErrorMessage
            ) }
            if (result.isSuccess) refresh()
        }
    }

    fun onCleared() {
        closed = true; pushGeneration++; pushJob?.cancel()
        scope.cancel()
    }
}

private fun describeInboxError(error: Throwable): String = when (error) {
    is AppError.Network -> "Sin conexión a internet. Reintente cuando vuelva la conexión."
    is AppError.Server -> "El servidor no pudo procesar los avisos. Reintente más tarde."
    is AppError.Unauthorized -> "La sesión venció. Inicie sesión de nuevo."
    is AppError.Forbidden -> "Esta cuenta no tiene permiso para esta acción en el servidor actual."
    else -> "No se pudo actualizar el aviso. Reintente o consulte soporte."
}
