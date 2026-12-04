package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.domain.error.AppError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogAccessCacheTest {
    @Test fun authorizationFailureRemovesCachedProductsForOnlyTheAffectedAccount() = runTest {
        for (status in listOf(HttpStatusCode.Forbidden, HttpStatusCode.Unauthorized)) {
            val session = Session()
            withCatalogDatabase(session, MockEngine { request ->
                assertEquals("Bearer session-a", request.headers[HttpHeaders.Authorization])
                respond("{}", status)
            }) { repository, database ->
                assertNotNull(repository.getProductById("product-a"))
                val denied = repository.refreshCatalog().exceptionOrNull()
                if (status == HttpStatusCode.Forbidden) assertIs<AppError.Forbidden>(denied)
                else assertIs<AppError.Unauthorized>(denied)
                assertTrue(repository.observeProducts().first().isEmpty())
                assertNull(repository.getProductById("product-a"))
                assertEquals("kept", database.gymVipDatabaseQueries.selectPreference("account-a", "theme").executeAsOne())
                session.owner = "account-b"
                session.accessToken = "session-b"
                assertEquals("product-b", repository.observeProducts().first().single().id)
            }
        }
    }

    @Test fun transientFailurePreservesLastAuthorizedSnapshot() = runTest {
        val session = Session()
        withCatalogDatabase(session, MockEngine { respond("{}", HttpStatusCode.ServiceUnavailable) }) { repository, _ ->
            assertIs<AppError.Server>(repository.refreshCatalog().exceptionOrNull())
            assertEquals("product-a", repository.observeProducts().first().single().id)
        }
    }

    @Test fun rejectedResponseFromReplacedSessionCannotInvalidateCurrentSnapshot() = runTest {
        val session = Session()
        withCatalogDatabase(session, MockEngine {
            session.accessToken = "replaced-session"
            respond("{}", HttpStatusCode.Forbidden)
        }) { repository, _ ->
            assertTrue(repository.refreshCatalog().isFailure)
            assertEquals("product-a", repository.observeProducts().first().single().id)
        }
    }

    private suspend fun withCatalogDatabase(
        session: Session,
        engine: MockEngine,
        block: suspend (CatalogRepositoryImpl, GymVipDatabase) -> Unit
    ) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        val key = "catalog_snapshot_v1:" + GymVipHttpClient.baseUrl
        for (suffix in listOf("a", "b")) {
            database.gymVipDatabaseQueries.upsertPreference(
                "account-$suffix", key,
                """[{"id":"product-$suffix","name":"Creatina","category":"SUPLEMENTO","pricePen":12.5,"description":""}]"""
            )
        }
        database.gymVipDatabaseQueries.upsertPreference("account-a", "theme", "kept")
        val client = GymVipHttpClient.create(engine, session, enableLogging = false)
        try {
            block(CatalogRepositoryImpl(CatalogApi(client), database, session), database)
        } finally {
            client.close()
            driver.close()
        }
    }

    private class Session : SecureTokenStore {
        var owner = "account-a"
        var accessToken = "session-a"
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {
            owner = accountId
            this.accessToken = accessToken
        }
        override suspend fun getAccessToken() = accessToken
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getAccountId() = owner
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }
}
