package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.MemberApi
import com.gymvip.mobile.util.isDevelopmentBuild
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeStringUtf8
import kotlin.test.*

class InboxRepositoryTest {
    @Test fun failedReadKeepsNoticeUnreadAndCanBeRetried() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("notice", "member", "Vencimiento", "Renueva en recepción", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        var offline = true
        var requests = 0
        val session = Session("member")
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            assertEquals("Bearer fixture-session", it.headers[HttpHeaders.Authorization])
            respond("{}", if (offline) HttpStatusCode.ServiceUnavailable else HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        try {
            val repository = InboxRepositoryImpl(MemberApi(client, GymVipHttpClient.baseUrl), database, session)
            assertTrue(repository.markAsRead("member", "notice").isFailure)
            assertEquals(0L, database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().isRead)
            offline = false
            assertTrue(repository.markAsRead("member", "notice").isSuccess)
            assertEquals(1L, database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().isRead)
            assertEquals(2, requests)
        } finally { client.close(); driver.close() }
    }

    @Test fun anotherActiveAccountCannotAcknowledgeThePreviousAccountsNotice() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("notice", "member", "Aviso", "Contenido", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        var requests = 0
        val session = Session("other")
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        try {
            val repository = InboxRepositoryImpl(MemberApi(client, GymVipHttpClient.baseUrl), database, session)
            assertTrue(repository.markAsRead("member", "notice").isFailure)
            assertEquals(0, requests)
            assertEquals(0L, database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().isRead)
        } finally { client.close(); driver.close() }
    }

    @Test fun anotherActiveAccountCannotRefreshThePreviousAccountsCache() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("owned", "member", "Aviso propio", "Contenido previo", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        var requests = 0
        val session = Session("other")
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            respond("""[{"id":"foreign","accountId":"other","title":"Aviso ajeno","message":"Contenido ajeno","category":"RECORDATORIO","createdAt":"2026-11-19T12:00:00Z","isRead":false}]""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        try {
            val repository = InboxRepositoryImpl(MemberApi(client, GymVipHttpClient.baseUrl), database, session)
            assertTrue(repository.refreshInbox("member").isFailure)
            assertEquals(0, requests)
            assertEquals("owned", database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().id)
        } finally { client.close(); driver.close() }
    }

    @Test fun lateReadResponseCannotUpdateCacheAfterTheSessionChanges() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("notice", "member", "Aviso propio", "Contenido", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        val session = Session("member")
        val client = GymVipHttpClient.create(MockEngine {
            session.account = "other"
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        try {
            val repository = InboxRepositoryImpl(MemberApi(client, GymVipHttpClient.baseUrl), database, session)
            assertTrue(repository.markAsRead("member", "notice").isFailure)
            assertEquals(0L, database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().isRead)
        } finally { client.close(); driver.close() }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun changingSessionWhileTheBodyIsPendingDoesNotReplaceThePreviousCache() = runTest {
      for (change in listOf("account", "token", "roles")) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("owned", "member", "Aviso previo", "Contenido propio", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        val session = Session("member")
        val headersSeen = CompletableDeferred<Unit>()
        val body = ByteChannel(autoFlush = true)
        val parent = GymVipHttpClient.create(MockEngine {
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        val client = parent.config {
            install(createClientPlugin("ObserveScheduleInboxHeaders") {
                onResponse { headersSeen.complete(Unit) }
            })
        }
        try {
            val repository = InboxRepositoryImpl(MemberApi(client, GymVipHttpClient.baseUrl), database, session)
            val pending = async { repository.refreshInbox("member") }
            headersSeen.await()
            runCurrent()
            assertFalse(pending.isCompleted, "The response body must still be held after headers")
            when (change) {
                "account" -> session.account = "other"
                "token" -> session.token = "replacement-fixture-session"
                "roles" -> session.roles = listOf("ENTRENADOR")
            }
            body.writeStringUtf8("""[{"id":"late","accountId":"member","title":"Aviso tardío","message":"Respuesta anterior","category":"RECORDATORIO","createdAt":"2026-11-19T12:00:00Z","isRead":false}]""")
            body.flushAndClose()
            assertTrue(pending.await().isFailure, "Changed $change must invalidate the held response")
            assertEquals("owned", database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().id)
        } finally {
            body.cancel(IllegalStateException("Fixture finished"))
            client.close(); parent.close(); driver.close()
        }
      }
    }

    @Test fun backendSwitchBeforeDispatchNeverSendsThePreviousTokenToTheNewOrigin() = runTest {
        val originalOrigin = GymVipHttpClient.baseUrl
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        val database = GymVipDatabase(driver)
        database.gymVipDatabaseQueries.insertOrReplaceInboxItem("owned", "member", "Aviso previo", "Contenido", "RECORDATORIO", "2026-11-19T12:00:00Z", 0L)
        val session = Session("member")
        var reads = 0
        var requests = 0
        session.onAccountRead = {
            if (++reads == 2) GymVipHttpClient.baseUrl = "https://new-backend.example.test"
        }
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            respond("[]", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, tokenStore = session, enableLogging = false)
        try {
            val repository = InboxRepositoryImpl(MemberApi(client), database, session)
            val result = repository.refreshInbox("member")
            if (isDevelopmentBuild) {
                assertTrue(result.isFailure)
                assertEquals(0, requests, "No request or token may reach the newly selected backend")
                assertEquals("owned", database.gymVipDatabaseQueries.selectInboxByAccountId("member").executeAsOne().id)
            } else {
                assertEquals(originalOrigin, GymVipHttpClient.baseUrl, "Release must keep its compiled origin")
                assertTrue(result.isSuccess)
                assertEquals(1, requests)
            }
        } finally { GymVipHttpClient.baseUrl = originalOrigin; client.close(); driver.close() }
    }

    private class Session(var account: String) : SecureTokenStore {
        var onAccountRead: (() -> Unit)? = null
        var token = "fixture-session"
        var roles: List<String> = emptyList()
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) = Unit
        override suspend fun getAccessToken() = token
        override suspend fun getAccountRoles() = roles
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getAccountId(): String { onAccountRead?.invoke(); return account }
        override suspend fun clear() = Unit
        override suspend fun saveRememberedIdentifier(identifier: String) = Unit
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() = Unit
    }
}
