package com.gymvip.mobile.features.journal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.Clock
import kotlin.random.Random

/** Identity belongs to the open form, including validation and persistence retries. */
internal data class JournalDraftIdentity(val id: String, val clientSyncId: String, val createdAt: String) {
    companion object {
        fun forEntry(initial: JournalEntry?): JournalDraftIdentity {
            if (initial != null) return JournalDraftIdentity(initial.id, initial.clientSyncId, initial.createdAt)
            val now = Clock.System.now()
            val id = "journal-${now.toEpochMilliseconds()}-${Random.nextLong().toString(16)}"
            return JournalDraftIdentity(id, id, now.toString())
        }
    }
}

/** Account-bound operations used by the screen. A refresh never repeats a write. */
internal class JournalWorkflow(
    private val accountId: String,
    private val persist: suspend (String, JournalEntry) -> Unit,
    private val read: suspend (String) -> JournalSnapshot
) {
    private var closed = false

    constructor(accountId: String, repository: JournalRepository) : this(accountId, repository::save, repository::snapshot)

    fun close() { closed = true }

    private suspend fun ensureCurrentAccount() {
        currentCoroutineContext().ensureActive()
        if (closed) throw CancellationException("Journal account was disposed")
    }

    suspend fun save(entry: JournalEntry) {
        ensureCurrentAccount()
        persist(accountId, entry)
        ensureCurrentAccount()
    }

    /** Null means list refresh failed; it says nothing about an earlier successful save. */
    suspend fun refresh(): JournalSnapshot? {
        ensureCurrentAccount()
        return try {
            read(accountId).also { ensureCurrentAccount() }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            ensureCurrentAccount()
            null
        }
    }
}
