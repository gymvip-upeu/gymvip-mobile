package com.gymvip.mobile.features.training

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.features.exercises.ExerciseCatalogRepository
import com.gymvip.mobile.features.journal.JournalRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class TrainingOfflineAccessTest {
    @Test fun deniedTrainingReadInvalidatesOnlyItsSnapshotAndPreservesLocalFavorites() = runTest {
        for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
            for (exercises in listOf(false, true)) {
                withTraining { fixture ->
                    val repo = fixture.repository()
                    fixture.session.owner = "b"
                    assertTrue(fixture.read(repo, exercises, "b").isSuccess)
                    fixture.session.owner = "a"
                    assertTrue(fixture.read(repo, exercises).isSuccess)
                    if (!exercises) assertEquals(1, JournalRepository(fixture.db).routines("a").size)
                    val favorites = ExerciseCatalogRepository(fixture.db, repo)
                    favorites.toggleFavorite("a", "exercise-1")
                    repo.rememberLastWorkoutWeights("a", listOf(WorkoutSetPayload("exercise-1", "Press", 1, 8, 20.0)))
                    fixture.status = status
                    val failure = fixture.read(repo, exercises).exceptionOrNull()
                    if (status == HttpStatusCode.Forbidden) assertIs<AppError.Forbidden>(failure)
                    else assertIs<AppError.Unauthorized>(failure)
                    fixture.offline = true
                    assertTrue(fixture.read(fixture.repository(), exercises).isFailure)
                    if (!exercises) assertTrue(JournalRepository(fixture.db).routines("a").isEmpty())
                    fixture.session.owner = "b"
                    assertTrue(fixture.read(repo, exercises, "b").isSuccess)
                    assertEquals(setOf("exercise-1"), favorites.favorites("a"))
                    assertEquals(20.0, repo.lastWeightKg("a", "exercise-1", "Press"))
                }
            }
        }
    }

    @Test fun transientFailureAndRepositoryRecreationKeepAccountScopedSnapshots() = runTest {
        withTraining { fixture ->
            for (exercises in listOf(false, true)) {
                assertTrue(fixture.read(fixture.repository(), exercises).isSuccess)
            }
            fixture.status = HttpStatusCode.ServiceUnavailable
            for (exercises in listOf(false, true)) {
                assertTrue(fixture.read(fixture.repository(), exercises).isSuccess)
            }
            fixture.offline = true
            fixture.session.owner = "b"
            assertTrue(fixture.read(fixture.repository(), false, "b").isFailure)
            assertTrue(fixture.read(fixture.repository(), true, "b").isFailure)
        }
    }

    @Test fun sameAccountCannotReuseTrainingFromAnotherBackendOrLegacyUnscopedCache() = runTest {
        withTraining { fixture ->
            for (exercises in listOf(false, true)) assertTrue(fixture.read(fixture.repository(), exercises).isSuccess)
            fixture.db.gymVipDatabaseQueries.upsertPreference("a", "cache_routines_json", "[]")
            fixture.db.gymVipDatabaseQueries.upsertPreference("a", "cache_exercises_json", "[]")
            fixture.offline = true
            val other = fixture.repository("https://other.example.test")
            assertTrue(fixture.read(other, false).isFailure)
            assertTrue(fixture.read(other, true).isFailure)
            assertTrue(fixture.read(fixture.repository(), false).isSuccess)
            assertTrue(fixture.read(fixture.repository(), true).isSuccess)
        }
    }

    @Test fun delayedDenialOrSuccessFromReplacedSessionCannotDeleteOrOverwriteNewSnapshot() = runTest {
        for (status in listOf(HttpStatusCode.Forbidden, HttpStatusCode.OK)) {
            for (exercises in listOf(false, true)) {
                withTraining { fixture ->
                    val repo = fixture.repository()
                    assertTrue(fixture.read(repo, exercises).isSuccess)
                    fixture.responseId = "stale-response"
                    fixture.status = status
                    fixture.onRequest = { fixture.session.token = "replacement" }
                    assertIs<AppError.Unauthorized>(fixture.read(repo, exercises).exceptionOrNull())
                    fixture.onRequest = {}
                    fixture.offline = true
                    assertEquals(listOf("authorized"), fixture.read(fixture.repository(), exercises).getOrThrow())
                }
            }
        }
    }

    private suspend fun withTraining(block: suspend (Fixture) -> Unit) {
        val fixture = Fixture()
        try { block(fixture) } finally { fixture.client.close(); fixture.driver.close() }
    }

    private class Fixture {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val db = GymVipDatabase(driver).also { GymVipDatabase.Schema.create(driver) }
        val session = Session()
        var status = HttpStatusCode.OK
        var offline = false
        var responseId = "authorized"
        var onRequest: () -> Unit = {}
        val client = GymVipHttpClient.create(MockEngine { request ->
            if (offline) throw java.io.IOException("offline")
            onRequest()
            val content = if (request.url.encodedPath.endsWith("exercises"))
                """[{"id":"$responseId","name":"Press","muscleGroup":"Pecho","equipment":"Barra","technique":"Control"}]"""
            else """[{"id":"$responseId","title":"Fuerza","goal":"Fuerza"}]"""
            respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }, session, enableLogging = false)

        fun repository(origin: String? = null) = EnterpriseTrainingRepository(
            EnterpriseTrainingApi(client, origin), db, ConfigRepositoryImpl(db), session
        )
        suspend fun read(repository: EnterpriseTrainingRepository, exercises: Boolean, accountId: String = "a"): Result<List<String>> =
            if (exercises) repository.fetchExercises(accountId).map { rows -> rows.map { it.id } }
            else repository.fetchRoutines(accountId).map { rows -> rows.map { it.id } }
    }

    private class Session : SecureTokenStore {
        var owner = "a"
        var token = "test-session"
        override suspend fun getAccountId() = owner
        override suspend fun getAccessToken() = token
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) { owner = accountId; token = accessToken }
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }
}
