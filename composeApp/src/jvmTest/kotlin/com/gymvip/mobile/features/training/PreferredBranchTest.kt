package com.gymvip.mobile.features.training

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.*

class PreferredBranchTest {
    private val first = PublishedBranchDto("first-branch", name = "Sede Central")
    private val second = PublishedBranchDto("second-branch", name = "Sede Central")

    @Test fun serverConfirmsOnlyTheSelectedBranchIdWithSameNamedBranches() = runTest {
        withFixture(MockEngine { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/v1/preferences", request.url.encodedPath)
            assertEquals("Bearer test-session", request.headers[HttpHeaders.Authorization])
            assertEquals(Json.parseToJsonElement("""{"preferredBranchId":"second-branch"}"""),
                Json.parseToJsonElement(request.body.toByteArray().decodeToString()))
            respond("""{"preferredBranchId":"second-branch","showGuides":false,"experienceMode":"COMPACT"}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { config, training, _ ->
            config.setPreferredBranch(first.id, first.name)
            assertTrue(training.selectPreferredBranch("account-a", second).isSuccess)
            val current = config.getPreferredBranch().first()
            assertEquals(second.id, current?.id)
            assertNotEquals(first.id, current?.id)
            assertEquals(second.name, current?.name)
        }
    }

    @Test fun forbiddenResponseKeepsPreviouslyConfirmedPreference() = runTest {
        withFixture(MockEngine {
            respond("""{"code":"MEMBERSHIP_REQUIRED","message":"private details"}""",
                HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { config, training, _ ->
            config.setPreferredBranch(first.id, first.name)
            val rejected = training.selectPreferredBranch("account-a", second)
            assertIs<AppError.Forbidden>(rejected.exceptionOrNull())
            assertEquals(first.id, config.getPreferredBranch().first()?.id)
        }
    }

    @Test fun staleAccountCannotWritePreferenceUsingTheCurrentToken() = runTest {
        var calls = 0
        withFixture(MockEngine { calls++; respond("{}") }) { config, training, session ->
            session.owner = "account-b"
            config.setActiveAccount("account-b")
            assertTrue(training.selectPreferredBranch("account-a", second).isFailure)
            assertEquals(0, calls)
            assertNull(config.getPreferredBranch().first())
        }
    }

    @Test fun lateConfirmationIsDiscardedWhenAccountChanges() = runTest {
        val session = Session()
        lateinit var config: ConfigRepositoryImpl
        withFixture(MockEngine {
            session.owner = "account-b"
            config.setActiveAccount("account-b")
            respond("""{"preferredBranchId":"second-branch"}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }, session) { current, training, _ ->
            config = current
            config.setPreferredBranch(first.id, first.name)
            assertTrue(training.selectPreferredBranch("account-a", second).isFailure)
            assertNull(config.getPreferredBranch().first())
            config.setActiveAccount("account-a")
            assertEquals(first.id, config.getPreferredBranch().first()?.id)
        }
    }

    @Test fun responseMustConfirmTheRequestedBranch() = runTest {
        withFixture(MockEngine {
            respond("""{"preferredBranchId":"first-branch"}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { config, training, _ ->
            assertTrue(training.selectPreferredBranch("account-a", second).isFailure)
            assertNull(config.getPreferredBranch().first())
        }
    }

    private suspend fun withFixture(
        engine: MockEngine,
        session: Session = Session(),
        block: suspend (ConfigRepositoryImpl, EnterpriseTrainingRepository, Session) -> Unit
    ) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        val config = ConfigRepositoryImpl(database)
        val client = GymVipHttpClient.create(engine, session, false)
        try {
            config.setActiveAccount("account-a")
            block(config, EnterpriseTrainingRepository(EnterpriseTrainingApi(client), database, config), session)
        } finally {
            client.close()
            driver.close()
        }
    }

    private class Session(var owner: String = "account-a") : SecureTokenStore {
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) { owner = accountId }
        override suspend fun getAccessToken() = "test-session"
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getAccountId() = owner
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }
}
