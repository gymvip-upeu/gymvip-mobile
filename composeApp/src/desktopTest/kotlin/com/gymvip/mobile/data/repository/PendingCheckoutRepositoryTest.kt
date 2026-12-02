package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.local.prepareJdbcDatabase
import com.gymvip.mobile.data.remote.api.OrderSessionGuard
import com.gymvip.mobile.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.*

class PendingCheckoutRepositoryTest {
    private val scope = OrderCheckoutScope("account-a", "https://api-a.example.test")
    private val requestId = "11111111-1111-4111-8111-111111111111"
    private fun attempt(notes: String = "") = OrderCheckoutAttempt("MERCADOPAGO_SANDBOX", notes, requestId)
    private fun link(status: String = "UNKNOWN", orderId: String = "order-a") = DigitalPaymentLink(
        "link-a", orderId, MoneyPen(1000), status, "", "", "MERCADOPAGO_SANDBOX", "SANDBOX")
    private fun order(id: String = "order-a", status: OrderStatus = OrderStatus.PENDIENTE_PAGO,
                      payment: PaymentStatus = PaymentStatus.PENDIENTE) = SupplementOrder(
        id, "P-1", emptyList(), MoneyPen(1000), MoneyPen.ZERO, MoneyPen(1000), status, payment,
        FulfillmentStatus.PENDIENTE, "TARJETA_PASARELA", null, null, null, false, "SANDBOX")

    @Test fun restartRestoresUuidMethodAndOrderWithoutPersistingPrivateNotes() {
        val directory = Files.createDirectories(java.nio.file.Path.of("build", "tmp", "checkout-tests"))
        val file = Files.createTempFile(directory, "gymvip-checkout-", ".db")
        try {
            JdbcSqliteDriver("jdbc:sqlite:$file").use { driver ->
                GymVipDatabase.Schema.create(driver)
                val repository = PendingCheckoutRepository(GymVipDatabase(driver))
                repository.begin(scope, attempt("PRIVATE-NOTE-DO-NOT-STORE"))
                assertTrue(repository.bindResponse(scope, requestId, link()))
            }
            JdbcSqliteDriver("jdbc:sqlite:$file").use { driver ->
                val recovered = assertNotNull(PendingCheckoutRepository(GymVipDatabase(driver)).load(scope))
                assertEquals(requestId, recovered.requestId)
                assertEquals("MERCADOPAGO_SANDBOX", recovered.method)
                assertEquals("order-a", recovered.orderId)
                assertEquals("", recovered.notes)
                assertTrue(recovered.reconciliationOnly)
            }
            assertFalse(Files.readAllBytes(file).toString(Charsets.UTF_8).contains("PRIVATE-NOTE-DO-NOT-STORE"))
        } finally {
            // Windows can retain SQLite's file handle until this test worker exits.
            file.toFile().deleteOnExit()
        }
    }

    @Test fun emptyNotesAllowTheOriginalPayloadToBeRetriedAfterRecreation() = withDatabase { database ->
        PendingCheckoutRepository(database).begin(scope, attempt())
        val recovered = assertNotNull(PendingCheckoutRepository(database).load(scope))
        assertEquals(requestId, recovered.requestId)
        assertEquals("", recovered.notes)
        assertFalse(recovered.reconciliationOnly)
    }

    @Test fun anotherAccountOrBackendCannotReadReplaceOrResolveTheAttempt() = withDatabase { database ->
        val repository = PendingCheckoutRepository(database)
        repository.begin(scope, attempt())
        repository.bindResponse(scope, requestId, link())
        val otherAccount = scope.copy(accountId = "account-b")
        val otherBackend = scope.copy(backendOrigin = "https://api-b.example.test")
        listOf(otherAccount, otherBackend).forEach { foreign ->
            assertNull(repository.load(foreign))
            assertFalse(repository.bindResponse(foreign, requestId, link("PAID")))
            assertFalse(repository.resolve(foreign, requestId, order(payment = PaymentStatus.VERIFICADO)))
        }
        repository.begin(otherAccount, attempt().copy(requestId = "22222222-2222-4222-8222-222222222222"))
        assertEquals(requestId, repository.load(scope)?.requestId)
        assertEquals("order-a", repository.load(scope)?.orderId)
    }

    @Test fun uncertainAttemptIsNeverReplacedByANewUuidOrDifferentPayload() = withDatabase { database ->
        val repository = PendingCheckoutRepository(database)
        val original = attempt("No cambiar las notas")
        repository.begin(scope, original)
        assertEquals("No cambiar las notas", repository.begin(scope, original.copy(notes = "Texto modificado")).notes)
        repository.bindResponse(scope, requestId, link())
        val retained = repository.begin(scope, OrderCheckoutAttempt("CULQI", "Otra nota",
            "22222222-2222-4222-8222-222222222222"))
        assertEquals(requestId, retained.requestId)
        assertEquals("MERCADOPAGO_SANDBOX", retained.method)
        assertEquals("order-a", retained.orderId)
        assertTrue(retained.reconciliationOnly)
        assertFalse(repository.bindResponse(scope, "22222222-2222-4222-8222-222222222222", link("PAID")))
        assertEquals(requestId, repository.load(scope)?.requestId)
    }

    @Test fun onlyTheBoundOrderVerifiedOrTerminalResponseClearsTheAttempt() = withDatabase { database ->
        val repository = PendingCheckoutRepository(database)
        repository.begin(scope, attempt())
        assertFalse(repository.resolve(scope, requestId, order(payment = PaymentStatus.VERIFICADO)))
        assertTrue(repository.bindResponse(scope, requestId, link()))
        listOf("UNKNOWN", "CREATING", "PENDING", "PAID", "EXPIRED").forEach { status ->
            assertTrue(repository.bindResponse(scope, requestId, link(status)))
            assertNotNull(repository.load(scope))
        }
        assertFalse(repository.resolve(scope, requestId, order()))
        assertFalse(repository.resolve(scope, requestId, order(id = "another-order", payment = PaymentStatus.VERIFICADO)))
        assertFalse(repository.resolve(scope, "another-request", order(payment = PaymentStatus.VERIFICADO)))
        assertTrue(repository.resolve(scope, requestId, order(payment = PaymentStatus.VERIFICADO)))
        assertNull(repository.load(scope))
        listOf(OrderStatus.CANCELADO, OrderStatus.EXPIRADO, OrderStatus.RECHAZADO,
            OrderStatus.DEVUELTO, OrderStatus.ENTREGADO).forEach { terminal ->
            repository.begin(scope, attempt())
            repository.bindResponse(scope, requestId, link())
            assertTrue(repository.resolve(scope, requestId, order(status = terminal)))
            assertNull(repository.load(scope))
        }
    }

    @Test fun mismatchedProviderEnvironmentOrOrderCannotRebindAPersistedAttempt() = withDatabase { database ->
        val repository = PendingCheckoutRepository(database)
        repository.begin(scope, attempt())
        assertFalse(repository.bindResponse(scope, requestId, link().copy(provider = "CULQI")))
        assertFalse(repository.bindResponse(scope, requestId, link().copy(paymentEnvironment = "PRODUCTION")))
        assertTrue(repository.bindResponse(scope, requestId, link()))
        assertFalse(repository.bindResponse(scope, requestId, link(orderId = "another-order")))
        assertEquals("order-a", repository.load(scope)?.orderId)
    }

    @Test fun lateResponseAfterAccountTokenOrBackendChangeCannotBeApplied() = runTest {
        listOf("account", "token", "backend").forEach { changed ->
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            try {
                GymVipDatabase.Schema.create(driver)
                val repository = PendingCheckoutRepository(GymVipDatabase(driver))
                repository.begin(scope, attempt())
                val session = TestSession()
                var backend = scope.backendOrigin
                val guard = OrderSessionGuard(session) { backend }
                assertFailsWith<CancellationException> {
                    repository.perform(scope, attempt()) {
                        guard.call(scope) {
                            when (changed) {
                                "account" -> session.account = "account-b"
                                "token" -> session.token = "new-session"
                                "backend" -> backend = "https://api-b.example.test"
                            }
                            Result.success(link())
                        }
                    }
                }
                assertNull(repository.load(scope)?.orderId)
                assertNull(repository.load(scope.copy(accountId = "account-b")))
            } finally { driver.close() }
        }
    }

    @Test fun additiveMigrationKeepsExistingProfileHistoryPreferencesAndCatalog() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val database = GymVipDatabase(driver)
            database.gymVipDatabaseQueries.insertOrReplaceProfile("account-a", "member@example.test", "Socio", "Prueba", "DNI", "", null, "ACTIVO", "2026-12-02T00:00:00Z")
            database.gymVipDatabaseQueries.insertOrReplacePayment("payment", "account-a", null, 1000, "EFECTIVO", null, "2026-12-02T00:00:00Z", null, "2026-12-02T00:00:00Z")
            database.gymVipDatabaseQueries.insertOrReplaceProduct("product", "Creatina", "Cache", "SUPLEMENTO", 1000, 0, null, null, "2026-12-02T00:00:00Z")
            database.gymVipDatabaseQueries.upsertPreference("account-a", "journal_entries_v1_json", "[]")
            // Reconstruct the previous v2 fixture by removing tables added since that version.
            driver.execute(null, "DROP TABLE IF EXISTS pending_order_checkout", 0)
            driver.execute(null, "DROP TABLE offline_cart_state", 0)
            driver.execute(null, "DROP TABLE scoped_catalog_cache", 0)
            driver.execute(null, "DROP TABLE scoped_catalog_thumbnail", 0)
            // Legacy Desktop installations did not set user_version; infer v2 without recreating it.
            prepareJdbcDatabase(driver, isNew = false)
            PendingCheckoutRepository(database).begin(scope, attempt())
            assertEquals(requestId, PendingCheckoutRepository(database).load(scope)?.requestId)
            assertEquals("Socio", database.gymVipDatabaseQueries.selectProfileByAccountId("account-a").executeAsOne().firstName)
            assertEquals("payment", database.gymVipDatabaseQueries.selectPaymentsByAccountId("account-a").executeAsOne().id)
            assertEquals("Creatina", database.gymVipDatabaseQueries.selectAllProducts().executeAsOne().name)
            assertEquals("[]", database.gymVipDatabaseQueries.selectPreference("account-a", "journal_entries_v1_json").executeAsOne())
        } finally { driver.close() }
    }

    @Test fun commandIsDurableBeforeNetworkAndGeneric400Or409NeverEraseIt() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val database = GymVipDatabase(driver)
            val repository = PendingCheckoutRepository(database)
            listOf(
                com.gymvip.mobile.domain.error.AppError.Validation("Invalid request"),
                com.gymvip.mobile.domain.error.AppError.Conflict("CONFLICT", "Try again")
            ).forEach { failure ->
                val execution = repository.perform(scope, attempt()) { command ->
                    // A recreated repository must see the command before the provider request starts.
                    assertEquals(requestId, PendingCheckoutRepository(database).load(scope)?.requestId)
                    assertEquals(requestId, command.requestId)
                    Result.failure(failure)
                }
                assertTrue(execution.result.isFailure)
                assertEquals(requestId, repository.load(scope)?.requestId)
            }
        } finally { driver.close() }
    }

    @Test fun recoveredPrivateNotesAllowReconciliationButNeverAChangedPayloadOrNewUuid() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            GymVipDatabase.Schema.create(driver)
            val database = GymVipDatabase(driver)
            PendingCheckoutRepository(database).begin(scope, attempt("Private original notes"))
            val reopened = PendingCheckoutRepository(database)
            var sends = 0
            val execution = reopened.perform(scope, attempt().copy(requestId = "22222222-2222-4222-8222-222222222222")) {
                sends++
                Result.success(link())
            }
            assertEquals(0, sends)
            assertTrue(execution.result.isFailure)
            assertTrue(execution.attempt.reconciliationOnly)
            assertEquals(requestId, execution.attempt.requestId)
            assertEquals(requestId, reopened.load(scope)?.requestId)
        } finally { driver.close() }
    }
    private inline fun withDatabase(block: (GymVipDatabase) -> Unit) {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try { GymVipDatabase.Schema.create(driver); block(GymVipDatabase(driver)) }
        finally { driver.close() }
    }

    private class TestSession : SecureTokenStore {
        var account = "account-a"
        var token = "session-a"
        override suspend fun getAccountId() = account
        override suspend fun getAccessToken() = token
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {}
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }
}
