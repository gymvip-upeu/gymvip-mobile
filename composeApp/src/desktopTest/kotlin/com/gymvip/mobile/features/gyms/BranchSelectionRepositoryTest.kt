package com.gymvip.mobile.features.gyms

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.repository.ConfigRepositoryImpl
import com.gymvip.mobile.data.sync.NetworkConnectionState
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.features.training.EnterpriseTrainingApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class BranchSelectionRepositoryTest {
    private class Session : SecureTokenStore {
        var account = "member-a"
        override suspend fun getAccountId() = account
        override suspend fun getAccessToken() = "token-for-test"
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {}
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }
    private val previousBackend = GymVipHttpClient.baseUrl
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val db = GymVipDatabase(driver).also { GymVipDatabase.Schema.create(driver) }
    private val session = Session()
    private val config = ConfigRepositoryImpl(db)
    private var status = HttpStatusCode.OK
    private var branches = """[{"id":"b1","name":"Sede sin publicar","status":"ACTIVO","published":false},{"id":"b2","name":"Sede inactiva","status":"INACTIVO"}]"""
    private var changeAccountDuringFetch = false
    private var confirmedBranch = "b1"
    private val writes = mutableListOf<JsonObject>()
    private val client = GymVipHttpClient.create(engine = MockEngine { request ->
        assertEquals("Bearer token-for-test", request.headers[HttpHeaders.Authorization])
        assertTrue(request.url.parameters.isEmpty())
        val headers = headersOf(HttpHeaders.ContentType, "application/json")
        when (request.url.encodedPath) {
            "/api/v1/enterprise/branches" -> {
                if (changeAccountDuringFetch) session.account = "member-b"
                respond(if (status == HttpStatusCode.OK) branches else "{}", status, headers)
            }
            "/api/v1/preferences" -> {
                assertEquals(HttpMethod.Put, request.method)
                writes += Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                respond(if (status == HttpStatusCode.OK) """{"showGuides":false,"experienceMode":"COMPACT","preferredBranchId":"$confirmedBranch"}""" else "{}", status, headers)
            }
            else -> error("The account picker must not call the public directory")
        }
    }, tokenStore = session, enableLogging = false)
    private val repository = BranchSelectionRepository(EnterpriseTrainingApi(client), db, config, session)

    @BeforeTest fun setup() { GymVipHttpClient.baseUrl = "https://branches.example.test"; NetworkConnectionState.update(true) }
    @AfterTest fun close() { client.close(); driver.close(); GymVipHttpClient.baseUrl = previousBackend; NetworkConnectionState.update(true) }

    @Test fun unpublishedAssignedBranchIsAvailableAndInactiveBranchesAreExcluded() = runTest {
        val choices = repository.load(session.account).getOrThrow()
        assertEquals(listOf("b1"), choices.branches.map { it.id })
        assertFalse(choices.cached)
    }
    @Test fun onlyConfirmedSelectionChangesTheHomePreferenceAndOtherSettingsAreNotSent() = runTest {
        config.setActiveAccount(session.account)
        config.setShowGuides(false)
        repository.load(session.account).getOrThrow()
        repository.select(session.account, "b1").getOrThrow()
        assertEquals("Sede sin publicar", config.getPreferredBranchName().first())
        assertEquals("b1", repository.preferredId(session.account))
        assertEquals(setOf("preferredBranchId"), writes.single().keys)
        assertFalse(config.getShowGuides().first())
    }
    @Test fun failedOrUnconfirmedSaveDoesNotReplaceThePreviousPreference() = runTest {
        config.setActiveAccount(session.account)
        config.setPreferredBranch("previous", "Anterior")
        repository.load(session.account).getOrThrow()
        status = HttpStatusCode.InternalServerError
        assertTrue(repository.select(session.account, "b1").isFailure)
        status = HttpStatusCode.OK; confirmedBranch = "different"
        assertTrue(repository.select(session.account, "b1").isFailure)
        assertEquals("previous", repository.preferredId(session.account))
        assertEquals("Anterior", config.getPreferredBranchName().first())
    }
    @Test fun emptyResultIsNotReplacedByOldCacheAndNetworkFailureIsNotEmptySuccess() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        assertIs<AppError.Server>(repository.load(session.account).exceptionOrNull())
        status = HttpStatusCode.OK
        repository.load(session.account).getOrThrow()
        branches = "[]"
        assertTrue(repository.load(session.account).getOrThrow().branches.isEmpty())
        NetworkConnectionState.update(false)
        val cached = repository.load(session.account).getOrThrow()
        assertTrue(cached.cached)
        assertTrue(cached.branches.isEmpty())
    }
    @Test fun cachedChoicesAreReadOnlyOfflineAndIsolatedByAccountAndBackend() = runTest {
        repository.load(session.account).getOrThrow()
        NetworkConnectionState.update(false)
        assertTrue(repository.load(session.account).getOrThrow().cached)
        assertIs<AppError.Network>(repository.select(session.account, "b1").exceptionOrNull())
        assertTrue(writes.isEmpty())
        session.account = "member-b"
        assertTrue(repository.load(session.account).isFailure)
        session.account = "member-a"; GymVipHttpClient.baseUrl = "https://other.example.test"
        assertTrue(repository.load(session.account).isFailure)
    }
    @Test fun forbiddenDoesNotFallBackToStoredBranchesAndCannotSelectAnUnlistedBranch() = runTest {
        repository.load(session.account).getOrThrow()
        status = HttpStatusCode.Forbidden
        assertIs<AppError.Forbidden>(repository.load(session.account).exceptionOrNull())
        status = HttpStatusCode.OK
        assertIs<AppError.Validation>(repository.select(session.account, "b1").exceptionOrNull())
        assertIs<AppError.Validation>(repository.select(session.account, "another-tenant").exceptionOrNull())
        assertTrue(writes.isEmpty())
    }
    @Test fun accountChangeWhileLoadingCannotCacheOrSaveAnotherAccountsBranches() = runTest {
        changeAccountDuringFetch = true
        assertFailsWith<CancellationException> { repository.load("member-a") }
        NetworkConnectionState.update(false)
        session.account = "member-a"
        assertTrue(repository.load("member-a").isFailure)
    }
}
