package com.gymvip.mobile.features.journal

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class V4JournalCompatibilityTest {
    private fun entry(notes: String = "") = JournalEntry(
        "v4", "sync-v4", "2026-11-25", "09:00", 30, "Fuerza",
        notes = notes, createdAt = "2026-11-25T14:00:00Z", updatedAt = "2026-11-25T14:00:00Z"
    )

    @Test fun rejectsNewNotesBeyondOneHundredWordsWithoutWritingThem() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val repo = JournalRepository(GymVipDatabase(driver))
            assertFailsWith<IllegalArgumentException> {
                repo.save("account-a", entry(List(101) { "nota" }.joinToString(" ")))
            }
            assertTrue(repo.list("account-a").isEmpty())
        } finally { driver.close() }
    }

    @Test fun editingOtherFieldsPreservesLegacyNotesAndAccountIsolation() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val db = GymVipDatabase(driver)
            val repo = JournalRepository(db)
            val legacy = entry(List(300) { "texto histórico" }.joinToString(" "))
            db.gymVipDatabaseQueries.upsertPreference("account-a", "journal_entries_v1_json", Json.encodeToString(listOf(legacy)))
            repo.save("account-a", legacy.copy(energy = 5))
            assertEquals(legacy.notes, repo.list("account-a").single().notes)
            assertEquals(5, repo.list("account-a").single().energy)
            assertTrue(repo.list("account-b").isEmpty())
            assertFailsWith<IllegalArgumentException> { repo.save("account-a", legacy.copy(notes = legacy.notes + " nueva")) }
            assertEquals(legacy.notes, repo.list("account-a").single().notes)
        } finally { driver.close() }
    }
}
