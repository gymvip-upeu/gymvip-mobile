package com.gymvip.mobile.data.sync

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.FavoriteApi
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.CatalogApi
import com.gymvip.mobile.data.repository.CatalogRepositoryImpl
import com.gymvip.mobile.data.repository.FavoriteRepositoryImpl
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SyncQueueManagerTest {

    private lateinit var database: GymVipDatabase
    private val store = QueueTestTokenStore()

    @BeforeTest
    fun setup() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        GymVipDatabase.Schema.create(driver)
        database = GymVipDatabase(driver)
    }

    @Test
    fun testEnqueueAndDeduplicateCreateAndUpdate() = runTest {
        val mockEngine = MockEngine { respond("", HttpStatusCode.OK) }
        val client = GymVipHttpClient.create(engine = mockEngine, tokenStore = store, enableLogging = false)
        val api = FavoriteApi(client)
        val queueManager = SyncQueueManager(database, api)

        // 1. Encolar CREATE
        queueManager.enqueueFavoriteCreate("temp_1", "acc_1", "prod_1", "Nota inicial")
        val ops1 = database.gymVipDatabaseQueries.selectPendingOperations("acc_1").executeAsList()
        assertEquals(1, ops1.size)
        assertEquals("CREATE", ops1[0].operation)

        // 2. Encolar UPDATE sobre la misma entidad antes del envío
        queueManager.enqueueFavoriteUpdate("temp_1", "acc_1", "Nota modificada")
        val ops2 = database.gymVipDatabaseQueries.selectPendingOperations("acc_1").executeAsList()
        assertEquals(1, ops2.size) // No duplica la fila, optimiza el payload existente
        assertEquals("CREATE", ops2[0].operation)
    }

    @Test
    fun testEnqueueCreateThenDeleteCancelsOperationLocally() = runTest {
        val mockEngine = MockEngine { respond("", HttpStatusCode.OK) }
        val client = GymVipHttpClient.create(engine = mockEngine, tokenStore = store, enableLogging = false)
        val api = FavoriteApi(client)
        val queueManager = SyncQueueManager(database, api)

        // Insertar registro local provisional
        database.gymVipDatabaseQueries.insertOrReplaceFavorite(
            id = "temp_2",
            accountId = "acc_1",
            productId = "prod_2",
            productName = "Shaker",
            productCategory = "MERCHANDISING",
            productPriceCents = 4500L,
            personalNote = "Nota",
            createdAt = "2026-10-15T10:00:00Z",
            updatedAt = "2026-10-15T10:00:00Z",
            syncStatus = "PENDING_CREATE"
        )
        queueManager.enqueueFavoriteCreate("temp_2", "acc_1", "prod_2", "Nota")

        // Eliminar antes de sincronizar
        queueManager.enqueueFavoriteDelete("temp_2", "acc_1")

        // La cola se vacía y el registro local se elimina físicamente sin necesidad de llamada HTTP
        val ops = database.gymVipDatabaseQueries.selectPendingOperations("acc_1").executeAsList()
        assertEquals(0, ops.size)

        val local = database.gymVipDatabaseQueries.selectFavoriteById("temp_2", "acc_1").executeAsOneOrNull()
        assertEquals(null, local)
    }

    @Test
    fun testProcessQueueSuccessReconciliation() = runTest {
        val mockEngine = MockEngine { request ->
            respond(
                content = """{
                    "id":"server_fav_999",
                    "accountId":"acc_1",
                    "productId":"prod_1",
                    "productName":"Proteína",
                    "productCategory":"SUPLEMENTO",
                    "pricePen":165.0,
                    "personalNote":"Nota de prueba",
                    "createdAt":"2026-10-15T10:00:00Z",
                    "updatedAt":"2026-10-15T10:00:00Z"
                }""",
                status = HttpStatusCode.Created,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val client = GymVipHttpClient.create(engine = mockEngine, tokenStore = store, enableLogging = false)
        val api = FavoriteApi(client)
        val queueManager = SyncQueueManager(database, api)

        database.gymVipDatabaseQueries.insertOrReplaceFavorite(
            "temp_local_id", "acc_1", "prod_1", "Proteína", "SUPLEMENTO", 16500L,
            "Nota de prueba", "2026-10-15T10:00:00Z", "2026-10-15T10:00:00Z", "PENDING_CREATE"
        )
        // Encolar y procesar
        queueManager.enqueueFavoriteCreate("temp_local_id", "acc_1", "prod_1", "Nota de prueba")
        val processed = queueManager.processQueue("acc_1").getOrThrow()

        assertEquals(1, processed)
        // La cola debe estar vacía
        val pending = database.gymVipDatabaseQueries.selectPendingOperations("acc_1").executeAsList()
        assertEquals(0, pending.size)

        // El registro debe existir con el ID emitido por el servidor
        val reconciled = database.gymVipDatabaseQueries.selectFavoriteById("server_fav_999", "acc_1").executeAsOneOrNull()
        assertEquals("server_fav_999", reconciled?.id)
        assertEquals("SYNCED", reconciled?.syncStatus)
    }

    @Test
    fun repeatedUpdatesAndDeletesKeepOneOperationPerEntity() = runTest {
        val client = GymVipHttpClient.create(MockEngine { respond("", HttpStatusCode.NoContent) }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteUpdate("server_1", "acc_1", "primera")
        queue.enqueueFavoriteUpdate("server_1", "acc_1", "última")
        assertEquals(1, pending().size)
        assertTrue(pending().single().payloadJson.contains("última"))
        queue.enqueueFavoriteDelete("server_1", "acc_1")
        queue.enqueueFavoriteDelete("server_1", "acc_1")
        assertEquals(listOf("DELETE"), pending().map { it.operation })
    }

    @Test
    fun operationIdsCannotCollideAcrossAccounts() = runTest {
        val client = GymVipHttpClient.create(MockEngine { respond("", HttpStatusCode.NoContent) }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteUpdate("same_id", "acc_1", "a")
        queue.enqueueFavoriteUpdate("same_id", "acc_2", "b")
        assertEquals(1, pending().size)
        assertEquals(1, database.gymVipDatabaseQueries.selectPendingOperations("acc_2").executeAsList().size)
    }

    @Test
    fun cancellationEscapesWithoutCountingAnAttempt() = runTest {
        val client = GymVipHttpClient.create(MockEngine { throw CancellationException("cancelled") }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteDelete("server_1", "acc_1")
        assertFailsWith<CancellationException> { queue.processQueue("acc_1") }
        assertEquals(0L, pending().single().attempts)
        assertEquals(null, pending().single().lastError)
    }

    @Test
    fun concurrentSyncOnlySendsEachOperationOnce() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var requests = 0
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            entered.complete(Unit)
            release.await()
            respond("", HttpStatusCode.NoContent)
        }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteDelete("server_1", "acc_1")
        val first = async { queue.processQueue("acc_1").getOrThrow() }
        entered.await()
        val second = async { queue.processQueue("acc_1").getOrThrow() }
        runCurrent()
        release.complete(Unit)
        assertEquals(1, first.await() + second.await())
        assertEquals(1, requests)
        assertEquals(0, pending().size)
    }

    @Test
    fun failedOperationDoesNotBlockAnIndependentFavorite() = runTest {
        val sent = mutableListOf<String>()
        val client = GymVipHttpClient.create(MockEngine { request ->
            sent += request.url.encodedPath.substringAfterLast('/')
            if (sent.last() == "bad") respond("{}", HttpStatusCode.Conflict)
            else respond("", HttpStatusCode.NoContent)
        }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteDelete("bad", "acc_1")
        queue.enqueueFavoriteDelete("good", "acc_1")
        assertTrue(queue.processQueue("acc_1").isFailure)
        assertEquals(listOf("bad", "good"), sent)
        assertEquals("bad", pending().single().entityId)
        assertEquals(1L, pending().single().attempts)
    }

    @Test
    fun accountSwitchStopsRemainingOperationsWithoutUsingTheNewToken() = runTest {
        val authorization = mutableListOf<String?>()
        val client = GymVipHttpClient.create(MockEngine { request ->
            authorization += request.headers[HttpHeaders.Authorization]
            store.account = "acc_2"
            respond("", HttpStatusCode.NoContent)
        }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteDelete("one", "acc_1")
        queue.enqueueFavoriteDelete("two", "acc_1")
        assertTrue(queue.processQueue("acc_1").isFailure)
        assertEquals(listOf<String?>("Bearer token_acc_1"), authorization)
        assertEquals("two", pending().single().entityId)
        assertEquals(0L, pending().single().attempts)
    }

    @Test
    fun tokenChangeWhilePreparingRequestCannotSendOldAccountData() = runTest {
        var requests = 0
        store.switchDuringTokenRead = true
        val client = GymVipHttpClient.create(MockEngine {
            requests++
            respond("", HttpStatusCode.NoContent)
        }, store, false)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        queue.enqueueFavoriteDelete("private_favorite", "acc_1")
        assertTrue(queue.processQueue("acc_1").isFailure)
        assertEquals(0, requests)
        assertEquals(0L, pending().single().attempts)
    }

    @Test
    fun unknownOperationIsRetainedForDiagnosisInsteadOfDeleted() = runTest {
        val client = GymVipHttpClient.create(MockEngine { error("No HTTP expected") }, store, false)
        database.gymVipDatabaseQueries.insertSyncOperation("unknown", "acc_1", "FAVORITE", "one", "FUTURE_ACTION", "{}", 1, 0, "2026-11-29T00:00:00Z", null)
        val queue = SyncQueueManager(database, FavoriteApi(client))
        assertTrue(queue.processQueue("acc_1").isFailure)
        assertEquals("unknown", pending().single().id)
        assertEquals(1L, pending().single().attempts)
    }

    @Test
    fun repositoryDoesNotSwallowSynchronizationCancellation() = runTest {
        val client = GymVipHttpClient.create(MockEngine { throw CancellationException("cancelled") }, store, false)
        val api = FavoriteApi(client)
        val queue = SyncQueueManager(database, api)
        val repository = FavoriteRepositoryImpl(api, CatalogRepositoryImpl(CatalogApi(client), database), database, queue)
        database.gymVipDatabaseQueries.insertOrReplaceFavorite(
            "server_1", "acc_1", "prod_1", "Proteína", "SUPLEMENTO", 16500L,
            "antes", "2026-11-29T00:00:00Z", "2026-11-29T00:00:00Z", "SYNCED"
        )
        assertFailsWith<CancellationException> { repository.updateNote("acc_1", "server_1", "después") }
        assertEquals(0L, pending().single().attempts)
        assertEquals("después", database.gymVipDatabaseQueries.selectFavoriteById("server_1", "acc_1").executeAsOne().personalNote)
    }

    @Test
    fun localEditWaitsForReconciliationAndKeepsTheLatestNote() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var requests = 0
        val client = GymVipHttpClient.create(MockEngine {
            val requestNumber = ++requests
            if (requestNumber == 1) { entered.complete(Unit); release.await() }
            val note = if (requestNumber == 1) "antes" else "después"
            respond(
                """{"id":"server_1","accountId":"acc_1","productId":"prod_1","productName":"Proteína","productCategory":"SUPLEMENTO","pricePen":165.0,"personalNote":"$note","createdAt":"2026-11-29T00:00:00Z","updatedAt":"2026-11-29T00:00:00Z"}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json")
            )
        }, store, false)
        val api = FavoriteApi(client)
        val queue = SyncQueueManager(database, api)
        val repository = FavoriteRepositoryImpl(api, CatalogRepositoryImpl(CatalogApi(client), database), database, queue)
        database.gymVipDatabaseQueries.insertOrReplaceFavorite(
            "server_1", "acc_1", "prod_1", "Proteína", "SUPLEMENTO", 16500L,
            "antes", "2026-11-29T00:00:00Z", "2026-11-29T00:00:00Z", "PENDING_UPDATE"
        )
        queue.enqueueFavoriteUpdate("server_1", "acc_1", "antes")
        val syncing = async { queue.processQueue("acc_1").getOrThrow() }
        entered.await()
        val editing = async { repository.updateNote("acc_1", "server_1", "después").getOrThrow() }
        runCurrent()
        assertEquals("antes", database.gymVipDatabaseQueries.selectFavoriteById("server_1", "acc_1").executeAsOne().personalNote)
        release.complete(Unit)
        syncing.await()
        assertEquals("después", editing.await().personalNote)
        assertEquals("después", database.gymVipDatabaseQueries.selectFavoriteById("server_1", "acc_1").executeAsOne().personalNote)
        assertEquals(2, requests)
        assertEquals(0, pending().size)
    }

    private fun pending() = database.gymVipDatabaseQueries.selectPendingOperations("acc_1").executeAsList()
}

private class QueueTestTokenStore : SecureTokenStore {
    var account = "acc_1"
    var switchDuringTokenRead = false
    override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) { account = accountId }
    override suspend fun getAccessToken(): String {
        if (switchDuringTokenRead) { switchDuringTokenRead = false; account = "acc_2" }
        return "token_$account"
    }
    override suspend fun getRefreshToken(): String? = null
    override suspend fun getAccountId() = account
    override suspend fun clear() { account = "" }
    override suspend fun saveRememberedIdentifier(identifier: String) {}
    override suspend fun getRememberedIdentifier(): String? = null
    override suspend fun clearRememberedIdentifier() {}
}
