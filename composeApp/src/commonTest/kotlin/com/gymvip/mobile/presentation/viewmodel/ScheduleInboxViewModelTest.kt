package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.model.InboxCategory
import com.gymvip.mobile.domain.model.InboxItem
import com.gymvip.mobile.domain.repository.InboxRepository
import com.gymvip.mobile.domain.usecase.GetInboxUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withContext
import kotlin.test.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScheduleInboxViewModelTest {
    private val first = "11111111-1111-4111-8111-111111111111"
    private val second = "22222222-2222-4222-8222-222222222222"
    private fun notice(id: String = first, account: String = "mine") = InboxItem(
        id, account, "Cambio de horario", "Consulta el horario actualizado", InboxCategory.HORARIO,
        "2026-12-08T12:00:00Z", false, true
    )

    private class Repository : InboxRepository {
        val items = MutableStateFlow<List<InboxItem>>(emptyList())
        var response: Result<List<InboxItem>> = Result.success(emptyList())
        var reads = 0
        var archives = 0
        var readAction: suspend () -> Result<Unit> = { Result.success(Unit) }
        override fun observeInbox(accountId: String) = items
        override suspend fun refreshInbox(accountId: String) = response.onSuccess { items.value = it }
        override suspend fun markAsRead(accountId: String, itemId: String): Result<Unit> { reads++; return readAction() }
        override suspend fun archiveItem(accountId: String, itemId: String): Result<Unit> { archives++; return Result.success(Unit) }
        override suspend fun clearInbox(accountId: String) { items.value = emptyList() }
    }

    @Test fun exactScheduleOutsidePreviewOpensWithoutDuplicatingItemsOrAcknowledgingIt() = runTest {
        val repo = Repository()
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> Result.success(notice(id)) })
        runCurrent()
        vm.openFromPush(first, schedule = true); runCurrent()
        assertEquals(first, vm.uiState.value.openedItemId)
        assertEquals(first, vm.uiState.value.pushItem?.id)
        assertTrue(vm.uiState.value.items.isEmpty())
        assertEquals(0, vm.uiState.value.unreadCount)
        assertEquals(0, repo.reads)
        assertFalse(vm.uiState.value.pushItem!!.isRead)
    }

    @Test fun anotherAccountsExactResponseIsRejectedWithoutUsingAnOwnedCachedMessage() = runTest {
        val repo = Repository().apply { response = Result.success(listOf(notice())) }
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> Result.success(notice(id, "other")) })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        assertNull(vm.uiState.value.openedItemId)
        assertNull(vm.uiState.value.pushItem)
        assertNotNull(vm.uiState.value.pushErrorMessage)
        assertEquals(0, repo.reads)
    }

    @Test fun failedExactRequestNeverFallsBackToCachedScheduleAndExplicitRefreshCanRecover() = runTest {
        val repo = Repository().apply { response = Result.success(listOf(notice())) }
        var online = false
        var loads = 0
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id ->
                loads++
                if (online) Result.success(notice(id)) else Result.failure(IllegalStateException("offline"))
            })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        assertNull(vm.uiState.value.openedItemId)
        assertNotNull(vm.uiState.value.pushErrorMessage)
        assertEquals(1, loads)
        online = true
        vm.refresh(); runCurrent()
        assertEquals(first, vm.uiState.value.openedItemId)
        assertEquals(2, loads)
        assertNull(vm.uiState.value.pushErrorMessage)
    }

    @Test fun listFailureDoesNotDiscardAnExactScheduleThatLoadedSuccessfully() = runTest {
        val repo = Repository().apply { response = Result.failure(IllegalStateException("list unavailable")) }
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> Result.success(notice(id)) })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        assertTrue(vm.uiState.value.loadFailed)
        assertEquals(first, vm.uiState.value.openedItemId)
        assertNotNull(vm.uiState.value.pushItem)
        assertNull(vm.uiState.value.pushErrorMessage)
    }

    @Test fun lateResponseOfPreviousTargetCannotReplaceTheNewTargetEvenIfAdapterIgnoresCancellation() = runTest {
        val repo = Repository()
        val old = CompletableDeferred<Result<InboxItem>>()
        val current = CompletableDeferred<Result<InboxItem>>()
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> withContext(NonCancellable) { if (id == first) old.await() else current.await() } })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        vm.openFromPush(second, schedule = true); runCurrent()
        current.complete(Result.success(notice(second))); runCurrent()
        old.complete(Result.success(notice(first))); runCurrent()
        assertEquals(second, vm.uiState.value.pushItemId)
        assertEquals(second, vm.uiState.value.openedItemId)
        assertEquals(second, vm.uiState.value.pushItem?.id)
    }

    @Test fun dismissingPendingTargetPreventsLateReopening() = runTest {
        val pending = CompletableDeferred<Result<InboxItem>>()
        val vm = InboxViewModel(GetInboxUseCase(Repository()), "mine", backgroundScope,
            scheduleNoticeLoader = { _, _ -> withContext(NonCancellable) { pending.await() } })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        vm.dismissPush()
        pending.complete(Result.success(notice())); runCurrent()
        assertNull(vm.uiState.value.openedItemId)
        assertNull(vm.uiState.value.pushItem)
        assertFalse(vm.uiState.value.pushItemLoading)
    }

    @Test fun exactNoticeIsMarkedReadOnlyAfterAckAndCanThenBeArchived() = runTest {
        val repo = Repository()
        val ack = CompletableDeferred<Result<Unit>>()
        repo.readAction = { ack.await() }
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> Result.success(notice(id)) })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        vm.markAsRead(first); vm.markAsRead(first); runCurrent()
        assertEquals(1, repo.reads)
        assertFalse(vm.uiState.value.pushItem!!.isRead)
        ack.complete(Result.success(Unit)); runCurrent()
        assertTrue(vm.uiState.value.pushItem!!.isRead)
        vm.archive(first); runCurrent()
        assertEquals(1, repo.archives)
        assertNull(vm.uiState.value.pushItem)
        assertNull(vm.uiState.value.pushItemId)
    }

    @Test fun actionFailureRetainsItsOwnIdWhenAnotherNoticeIsOpened() = runTest {
        val repo = Repository()
        val ack = CompletableDeferred<Result<Unit>>()
        repo.readAction = { ack.await() }
        val vm = InboxViewModel(GetInboxUseCase(repo), "mine", backgroundScope,
            scheduleNoticeLoader = { _, id -> Result.success(notice(id)) })
        runCurrent(); vm.openFromPush(first, schedule = true); runCurrent()
        vm.markAsRead(first); runCurrent()
        vm.openFromPush(second, schedule = true); runCurrent()
        ack.complete(Result.failure(IllegalStateException("read failed"))); runCurrent()
        assertEquals(second, vm.uiState.value.pushItem?.id)
        assertEquals(first, vm.uiState.value.actionItemId)
        assertNotNull(vm.uiState.value.readErrorMessage)
        assertFalse(vm.uiState.value.pushItem!!.isRead)
    }
}
