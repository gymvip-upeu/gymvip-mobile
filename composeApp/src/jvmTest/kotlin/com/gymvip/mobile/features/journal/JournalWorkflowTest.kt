@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.gymvip.mobile.features.journal

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class JournalWorkflowTest {
    private fun entry(identity: JournalDraftIdentity) = JournalEntry(
        identity.id, identity.clientSyncId, "2026-11-25", "09:00", 30, "Fuerza",
        createdAt = identity.createdAt, updatedAt = "2026-11-25T14:00:00Z"
    )

    @Test fun committedEntrySurvivesFailedRefreshAndReadRetriesNeverWriteAgain() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val repository = JournalRepository(GymVipDatabase(driver))
            var writes = 0
            var reads = 0
            var failRead = true
            val workflow = JournalWorkflow("account-a", persist = { account, value ->
                writes++
                repository.save(account, value)
            }, read = { account ->
                reads++
                if (failRead) error("Injected post-commit read failure")
                repository.snapshot(account)
            })
            val draft = JournalDraftIdentity.forEntry(null)
            val saved = entry(draft)
            workflow.save(saved)
            repeat(3) { assertNull(workflow.refresh()) }
            assertEquals(1, writes)
            assertEquals(3, reads)
            assertEquals(listOf(draft.id), repository.list("account-a").map { it.id })
            assertEquals(draft.clientSyncId, repository.list("account-a").single().clientSyncId)
            assertTrue(repository.list("account-b").isEmpty())
            failRead = false
            assertEquals(draft.id, workflow.refresh()!!.days.single().entries.single().id)
            assertEquals(1, writes)
            assertEquals(4, reads)
        } finally { driver.close() }
    }

    @Test fun retryingSameDraftKeepsItsIdentityAndUpsertsOneRecord() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val repository = JournalRepository(GymVipDatabase(driver))
            val draft = JournalDraftIdentity.forEntry(null)
            var writes = 0
            val workflow = JournalWorkflow("account-a", persist = { account, value ->
                writes++
                repository.save(account, value)
            }, read = repository::snapshot)
            workflow.save(entry(draft))
            workflow.save(entry(draft).copy(updatedAt = "2026-11-25T14:01:00Z", energy = 4))
            assertEquals(2, writes)
            val persisted = repository.list("account-a").single()
            assertEquals(draft.id, persisted.id)
            assertEquals(draft.clientSyncId, persisted.clientSyncId)
            assertEquals(draft.createdAt, persisted.createdAt)
            assertEquals(4, persisted.energy)
            assertEquals(draft, JournalDraftIdentity.forEntry(persisted))
            assertTrue(repository.list("account-b").isEmpty())
        } finally { driver.close() }
    }

    @Test fun disposedAccountDiscardsLateReadAndNeverAppliesItToNextAccount() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val repository = JournalRepository(GymVipDatabase(driver))
            val gate = CompletableDeferred<Unit>()
            var writes = 0
            val previous = JournalWorkflow("account-a", persist = { account, value ->
                writes++
                repository.save(account, value)
            }, read = { account ->
                gate.await()
                repository.snapshot(account)
            })
            previous.save(entry(JournalDraftIdentity.forEntry(null)))
            val applied = mutableListOf<JournalSnapshot>()
            val lateRead = async { previous.refresh()?.let(applied::add) }
            runCurrent()
            previous.close()
            val next = JournalWorkflow("account-b", repository::save, repository::snapshot)
            assertTrue(next.refresh()!!.days.isEmpty())
            gate.complete(Unit)
            assertFailsWith<CancellationException> { lateRead.await() }
            assertTrue(applied.isEmpty())
            assertEquals(1, writes)
            assertEquals(1, repository.list("account-a").size)
            assertTrue(repository.list("account-b").isEmpty())
            assertFailsWith<CancellationException> { previous.save(entry(JournalDraftIdentity.forEntry(null))) }
            assertEquals(1, writes)
        } finally { driver.close() }
    }

    @Test fun accountChangeAfterCommitDiscardsPendingSaveConfirmation() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val repository = JournalRepository(GymVipDatabase(driver))
            val committed = CompletableDeferred<Unit>()
            val releaseConfirmation = CompletableDeferred<Unit>()
            var writes = 0
            var appliedConfirmation = false
            val previous = JournalWorkflow("account-a", persist = { account, value ->
                writes++
                repository.save(account, value)
                committed.complete(Unit)
                releaseConfirmation.await()
            }, read = repository::snapshot)
            val pendingSave = async {
                previous.save(entry(JournalDraftIdentity.forEntry(null)))
                appliedConfirmation = true
            }
            committed.await()
            previous.close()
            val next = JournalWorkflow("account-b", repository::save, repository::snapshot)
            assertTrue(next.refresh()!!.days.isEmpty())
            releaseConfirmation.complete(Unit)
            assertFailsWith<CancellationException> { pendingSave.await() }
            assertFalse(appliedConfirmation)
            assertEquals(1, writes)
            assertEquals(1, repository.list("account-a").size)
            assertTrue(repository.list("account-b").isEmpty())
        } finally { driver.close() }
    }
}
