package com.gymvip.mobile.features.training

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class TrainingQueueIsolationTest {
    @Test fun replacedProgressSessionCannotFallBackToPreviousAccountsLocalHistory() = runTest {
        fixture { f ->
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.session.owner = "b"
            assertFailsWith<AppError.Unauthorized> { f.repo().fetchProgress("a") }
            f.session.owner = "a"
            f.online = true
            f.onRequest = { f.session.token = "replacement" }
            assertFailsWith<AppError.Unauthorized> { f.repo().fetchProgress("a") }
            assertEquals(1, f.repo().pendingWorkoutCount("a"))
        }
    }

    @Test fun anotherAccountCannotSendOrRemoveTheOwnersQueue() = runTest {
        fixture { f ->
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.online = true
            f.session.owner = "b"
            assertEquals(0, f.repo().syncPendingWorkouts("a"))
            assertEquals(0, f.sent.size)
            assertEquals(1, f.repo().pendingWorkoutCount("a"))
            f.session.owner = "a"
            assertEquals(1, f.repo().syncPendingWorkouts("a"))
        }
    }

    @Test fun anotherOriginCannotConsumeQueueAndReturningOriginCanRetry() = runTest {
        fixture { f ->
            val origin = GymVipHttpClient.baseUrl
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.online = true
            assertEquals(0, f.repo("https://other.example.test").syncPendingWorkouts("a"))
            assertEquals(0, f.sent.size)
            assertEquals(1, f.repo(origin).syncPendingWorkouts("a"))
        }
    }

    @Test fun replacedTokenAccountOrOriginDiscardsLateSuccessAndKeepsQueue() = runTest {
        val replacements = if (com.gymvip.mobile.util.isDevelopmentBuild)
            listOf("token", "account", "origin", "origin-during-token-read") else listOf("token", "account")
        for (replacement in replacements) fixture { f ->
            val origin = GymVipHttpClient.baseUrl
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.online = true
            f.onRequest = {
                when (replacement) {
                    "token" -> f.session.token = "replacement"
                    "account" -> f.session.owner = "b"
                    "origin-during-token-read" -> f.session.onNextTokenRead = { GymVipHttpClient.baseUrl = "https://other.example.test" }
                    else -> GymVipHttpClient.baseUrl = "https://other.example.test"
                }
            }
            try {
                assertEquals(0, f.repo().syncPendingWorkouts("a"))
                assertEquals(1, f.repo(origin).pendingWorkoutCount("a"))
            } finally { GymVipHttpClient.baseUrl = origin }
            f.onRequest = {}
            f.session.owner = "a"
            assertEquals(1, f.repo().syncPendingWorkouts("a"))
            assertEquals(listOf("sync-1", "sync-1"), f.sent)
        }
    }

    @Test fun failuresRetryWithSameIdAndDuplicateSaveDoesNotDuplicateLocalHistory() = runTest {
        fixture { f ->
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.repo().saveAndSyncWorkoutSession("a", payload())
            assertEquals(1, f.repo().pendingWorkoutCount("a"))
            f.online = true
            f.status = HttpStatusCode.ServiceUnavailable
            assertEquals(0, f.repo().syncPendingWorkouts("a"))
            f.status = HttpStatusCode.Created
            assertEquals(1, f.repo().syncPendingWorkouts("a"))
            assertEquals(0, f.repo().syncPendingWorkouts("a"))
            assertEquals(listOf("sync-1", "sync-1"), f.sent)
            f.online = false
            assertEquals(1, f.repo().fetchProgress("a").totalSessions)
        }
    }

    @Test fun unknownLegacyOriginIsPreservedWithoutAutomaticReplay() = runTest {
        fixture { f ->
            val raw = Json.encodeToString(listOf(payload("legacy")))
            f.db.gymVipDatabaseQueries.upsertPreference("a", "pending_workout_sync_json", raw)
            f.db.gymVipDatabaseQueries.upsertPreference("a", "local_workout_sessions_json",
                Json.encodeToString(listOf(WorkoutSessionSummaryDto("legacy", "Anterior"))))
            f.repo().toggleFavoriteGym("a", "gym-1")
            f.repo().rememberLastWorkoutWeights("a", payload().sets)
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.online = true
            assertEquals(1, f.repo().syncPendingWorkouts("a"))
            assertEquals(listOf("sync-1"), f.sent)
            assertEquals(raw, f.db.gymVipDatabaseQueries.selectPreference("a", "pending_workout_sync_json").executeAsOne())
            assertEquals(setOf("gym-1"), f.repo().getFavoriteGymIds("a"))
            assertEquals(20.0, f.repo().lastWeightKg("a", "exercise-1", "Press"))
            f.online = false
            assertEquals(setOf("legacy", "sync-1"), f.repo().fetchProgress("a").recentSessions.map { it.id }.toSet())
        }
    }

    @Test fun queueAddedWhileSendingIsNotOverwrittenByEarlierResponse() = runTest {
        fixture { f ->
            f.repo().saveAndSyncWorkoutSession("a", payload())
            f.online = true
            f.onRequest = {
                // Simulates another repository persisting a completed workout during this request.
                val key = "training_pending_workout_sync_v2:${GymVipHttpClient.baseUrl}"
                f.db.gymVipDatabaseQueries.upsertPreference("a", key, Json.encodeToString(listOf(payload(), payload("sync-2"))))
            }
            assertEquals(1, f.repo().syncPendingWorkouts("a"))
            assertTrue(f.repo().hasQueuedWorkout("a", "sync-2"))
            assertFalse(f.repo().hasQueuedWorkout("a", "sync-1"))
        }
    }

    private suspend fun fixture(block: suspend (Fixture) -> Unit) {
        val f = Fixture()
        try { block(f) } finally { f.client.close(); f.driver.close() }
    }

    private class Fixture {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val db = GymVipDatabase(driver).also { GymVipDatabase.Schema.create(driver) }
        val session = Session()
        var online = false
        var status = HttpStatusCode.Created
        var onRequest: () -> Unit = {}
        val sent = mutableListOf<String>()
        val client = GymVipHttpClient.create(MockEngine { request ->
            if (!online) throw java.io.IOException("offline")
            assertEquals("a", request.attributes.getOrNull(GymVipHttpClient.expectedAccountId))
            assertEquals(session.token, request.attributes.getOrNull(GymVipHttpClient.expectedAccessToken))
            if (request.method == HttpMethod.Get) return@MockEngine respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            val body = (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes().decodeToString()
            sent += Json.decodeFromString<WorkoutSessionPayload>(body).clientSyncId
            onRequest()
            respond("{}", status, headersOf(HttpHeaders.ContentType, "application/json"))
        }, session, enableLogging = false)
        fun repo(origin: String? = null) = EnterpriseTrainingRepository(EnterpriseTrainingApi(client, origin), db, ConfigRepositoryImpl(db), session)
    }

    private class Session : SecureTokenStore {
        var owner = "a"
        var token = "test-session"
        var onNextTokenRead: (() -> Unit)? = null
        override suspend fun getAccountId() = owner
        override suspend fun getAccessToken(): String {
            val callback = onNextTokenRead
            onNextTokenRead = null
            callback?.invoke()
            return token
        }
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) { owner = accountId; token = accessToken }
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }

    companion object {
        private fun payload(id: String = "sync-1") = WorkoutSessionPayload(
            routineTitle = "Fuerza", durationSeconds = 60, clientSyncId = id,
            startedAt = "2026-12-07T10:00:00", completedAt = "2026-12-07T10:01:00",
            sets = listOf(WorkoutSetPayload("exercise-1", "Press", 1, 8, 20.0))
        )
    }
}
