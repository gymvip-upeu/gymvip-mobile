package com.gymvip.mobile.presentation.viewmodel

import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.PendingLoyaltyChange
import com.gymvip.mobile.domain.usecase.OwnLoyaltyUseCases
import com.gymvip.mobile.presentation.loyalty.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class OwnLoyaltyViewModelTest {
    @Test fun pendingFailurePreservesLoadedDataAndBlocksBothChanges() = runTest {
        val repository = LoyaltyFixture().apply { pendingFailure = AppError.Sync("No se pudo consultar el intento") }
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent()
        assertEquals(repository.snapshot, vm.uiState.value.data)
        assertTrue(vm.uiState.value.pendingError)
        vm.prepare(); vm.prepareCampaignConsent(); vm.reviewConsent(true); vm.confirm(); runCurrent()
        assertNull(vm.uiState.value.desiredEnrollment); assertNull(vm.uiState.value.desiredCampaignConsent)
        assertTrue(repository.commands.isEmpty())
    }
    @Test fun failedSnapshotPreservesPendingRecovery() = runTest {
        val repository = LoyaltyFixture().apply {
            loadFailure = AppError.Sync("No se pudo consultar el programa")
            pendingValue = PendingLoyaltyChange(true, "2026-12-09T16:00:00Z", "CAMPAIGNS")
        }
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent()
        assertNull(vm.uiState.value.data); assertEquals("CAMPAIGNS", vm.uiState.value.pending?.action)
        vm.recover(); runCurrent()
        assertEquals(listOf("RECOVER"), repository.commands)
    }
    @Test fun cachedSnapshotIsReadOnlyEvenWhenItsOldManageFlagIsTrue() = runTest {
        val repository = LoyaltyFixture(loyaltySnapshot().copy(isCached = true, canManage = true))
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent(); vm.prepare(); vm.prepareCampaignConsent(); vm.reviewConsent(true); vm.confirm(); runCurrent()
        assertNotNull(vm.uiState.value.data); assertNull(vm.uiState.value.desiredEnrollment)
        assertNull(vm.uiState.value.desiredCampaignConsent); assertTrue(repository.commands.isEmpty())
    }
    @Test fun cancelAndUnreviewedConfirmationNeverSendCommands() = runTest {
        val repository = LoyaltyFixture()
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent(); vm.prepare(); vm.confirm(); runCurrent()
        assertTrue(repository.commands.isEmpty())
        vm.reviewConsent(true); vm.dismiss(); vm.confirm(); runCurrent()
        vm.prepareCampaignConsent(); vm.reviewConsent(true); vm.dismiss(); vm.confirm(); runCurrent()
        assertTrue(repository.commands.isEmpty())
    }
    @Test fun uncertainConsentSendsOnceAndRecoveryDoesNotCreateAnEnrollment() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = LoyaltyFixture().apply { uncertain = true; beforeCommand = { gate.await() } }
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent(); vm.prepareCampaignConsent(); vm.reviewConsent(true)
        vm.confirm(); vm.confirm(); runCurrent()
        assertTrue(vm.uiState.value.writing); assertEquals(listOf("CAMPAIGNS"), repository.commands)
        gate.complete(Unit); runCurrent()
        assertEquals("CAMPAIGNS", vm.uiState.value.pending?.action)
        vm.prepare(); vm.confirm(); runCurrent(); assertEquals(1, repository.commands.size)
        vm.recover(); runCurrent(); assertEquals(listOf("CAMPAIGNS", "RECOVER"), repository.commands)
    }
    @Test fun enrollmentUsesOnlyItsOwnCommandAndRefreshesSnapshot() = runTest {
        val repository = LoyaltyFixture()
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); runCurrent(); vm.prepare(); vm.reviewConsent(true); vm.confirm(); runCurrent()
        assertEquals(listOf("ENROLL"), repository.commands)
        assertTrue(vm.uiState.value.data!!.enrolled); assertNull(vm.uiState.value.pending)
    }
    @Test fun disposedAccountCannotReplaceTheNewAccountsState() = runTest {
        val gate = CompletableDeferred<Unit>()
        val oldRepository = LoyaltyFixture().apply { beforeLoad = { gate.await() } }
        val oldScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val old = OwnLoyaltyViewModel(OwnLoyaltyUseCases(oldRepository), LOYALTY_ACCOUNT, oldScope)
        try {
            old.loadOnce(); runCurrent(); assertTrue(old.uiState.value.loading)
            old.onCleared()
            assertFalse(oldScope.isActive, "Disposing the old account must cancel its work")
            val account = "55555555-5555-4555-8555-555555555555"
            val freshRepository = LoyaltyFixture(loyaltySnapshot(account))
            val fresh = OwnLoyaltyViewModel(OwnLoyaltyUseCases(freshRepository), account, backgroundScope)
            fresh.loadOnce(); runCurrent(); gate.complete(Unit); runCurrent()
            assertNull(old.uiState.value.data, "A disposed account must not publish the held response")
            assertNull(old.uiState.value.pending)
            assertEquals(account, fresh.uiState.value.data?.accountId)
            assertNull(fresh.uiState.value.pending); assertTrue(freshRepository.commands.isEmpty())
        } finally { oldScope.cancel() }
    }
    @Test fun modalAndConcurrentRefreshDoNotDuplicateLoads() = runTest {
        val repository = LoyaltyFixture()
        val vm = OwnLoyaltyViewModel(OwnLoyaltyUseCases(repository), LOYALTY_ACCOUNT, backgroundScope)
        vm.loadOnce(); vm.loadOnce(); vm.refresh(); runCurrent()
        assertEquals(1, repository.loads)
        vm.prepare(); vm.refresh(); vm.externalPointsChanged(); runCurrent()
        assertEquals(1, repository.loads); assertNotNull(vm.uiState.value.notice)
        vm.dismiss(); vm.refresh(); runCurrent(); assertEquals(2, repository.loads)
    }
}
