package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class OfflineCartRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    private val database = GymVipDatabase(driver).also { GymVipDatabase.Schema.create(driver) }
    private val scope = OrderCheckoutScope("member-a", "https://azure.example.test")
    private val product = Product("creatine", "Creatina", "Polvo", ProductCategory.SUPLEMENTO,
        MoneyPen(15900), availability = "DISPONIBLE")
    private val repository = OfflineCartRepository(database)
    @AfterTest fun close() { driver.close() }

    private inner class Server : CartRemote {
        var cart = ShoppingCart()
        var offline = false
        var loseNextResponse = false
        var reject = false
        val writes = mutableListOf<Pair<String, Int>>()
        var beforeWrite: (suspend () -> Unit)? = null
        override suspend fun fetch() = if (offline) Result.failure(AppError.Network("offline")) else Result.success(cart)
        override suspend fun setQuantity(productId: String, quantity: Int): Result<ShoppingCart> {
            beforeWrite?.invoke()
            if (reject && quantity > 0) return Result.failure(AppError.Conflict("INSUFFICIENT_STOCK", "Sin stock en tu sede."))
            writes += productId to quantity
            cart = if (quantity == 0) cart.changeQuantity(productId, 0)
                else cart.copy(items = cart.items.filterNot { it.product.id == productId } + CartItem(product, MoneyPen(14900), quantity, 20))
            if (loseNextResponse) { loseNextResponse = false; return Result.failure(AppError.Network("response lost")) }
            return Result.success(cart)
        }
    }

    @Test fun offlineSelectionPersistsAndCannotCheckout() {
        repository.markOffline(scope)
        repository.add(scope, product)
        repository.add(scope, product)
        val recovered = OfflineCartRepository(database).observe(scope).value
        assertEquals(2, recovered.cart.totalQuantity)
        assertEquals(2, recovered.pendingCount)
        assertEquals(MoneyPen(31800), recovered.cart.totalPrice)
        assertFalse(recovered.canCheckout)
        assertEquals(setOf(product.id), recovered.pendingProductIds)
    }

    @Test fun upgradeFromPreviousAndroidSchemaKeepsCheckoutAndJournalPreferences() {
        val scopeOfCheckout = OrderCheckoutScope(scope.accountId, scope.backendOrigin)
        val requestId = "11111111-1111-4111-8111-111111111111"
        database.gymVipDatabaseQueries.upsertPreference(scope.accountId, "journal_entries_v1_json", "saved journal")
        PendingCheckoutRepository(database).begin(scopeOfCheckout, OrderCheckoutAttempt("CULQI", "", requestId))
        driver.execute(null, "DROP TABLE offline_cart_state", 0)
        driver.execute(null, "DROP TABLE scoped_catalog_cache", 0)
        driver.execute(null, "DROP TABLE scoped_catalog_thumbnail", 0)
        driver.execute(null, "PRAGMA user_version = 3", 0)
        com.gymvip.mobile.data.local.prepareJdbcDatabase(driver, false)
        assertEquals(requestId, PendingCheckoutRepository(database).load(scopeOfCheckout)?.requestId)
        assertEquals("saved journal", database.gymVipDatabaseQueries.selectPreference(scope.accountId, "journal_entries_v1_json").executeAsOne())
        repository.add(scope, product)
        assertEquals(1, repository.observe(scope).value.pendingCount)
    }

    @Test fun reconnectSendsQuantitiesAndUsesAuthoritativePrice() = runTest {
        val server = Server()
        repository.add(scope, product)
        repository.add(scope, product)
        repository.synchronize(scope, server)
        val state = repository.observe(scope).value
        assertEquals(listOf(product.id to 1, product.id to 2), server.writes)
        assertEquals(0, state.pendingCount)
        assertEquals(MoneyPen(29800), state.cart.totalPrice)
        assertTrue(state.canCheckout)
        assertFalse(state.offline)
    }

    @Test fun offlineIncrementMergesWithAnExistingServerCart() = runTest {
        val server = Server().apply { cart = ShoppingCart(listOf(CartItem(product, MoneyPen(14900), 3, 20))) }
        repository.add(scope, product) // Server snapshot is not available yet on this device.
        repository.synchronize(scope, server)
        assertEquals(4, server.cart.totalQuantity)
        assertEquals(listOf(product.id to 4), server.writes)
    }

    @Test fun lostSuccessfulResponseDoesNotDuplicateUnitEvenAfterRestart() = runTest {
        val server = Server().apply { loseNextResponse = true }
        repository.add(scope, product)
        repository.synchronize(scope, server)
        assertEquals(1, server.cart.totalQuantity)
        assertEquals(1, repository.observe(scope).value.pendingCount)
        val recovered = OfflineCartRepository(database)
        recovered.synchronize(scope, server)
        assertEquals(1, server.writes.size)
        assertEquals(1, recovered.observe(scope).value.cart.totalQuantity)
        assertEquals(0, recovered.observe(scope).value.pendingCount)
    }

    @Test fun networkFailureKeepsIntentAndRestoresAfterConnection() = runTest {
        val server = Server().apply { offline = true }
        repository.add(scope, product)
        repository.synchronize(scope, server)
        assertEquals(1, repository.observe(scope).value.pendingCount)
        assertTrue(repository.observe(scope).value.offline)
        assertTrue(server.writes.isEmpty())
        server.offline = false
        repository.synchronize(scope, server)
        assertEquals(0, repository.observe(scope).value.pendingCount)
    }

    @Test fun rejectedStockRemainsPendingUntilUserCorrectsQuantity() = runTest {
        val server = Server().apply { reject = true }
        repository.add(scope, product)
        repository.synchronize(scope, server)
        assertEquals(1, repository.observe(scope).value.pendingCount)
        assertContains(repository.observe(scope).value.error.orEmpty(), "stock")
        assertFalse(repository.observe(scope).value.canCheckout)
        repository.setQuantity(scope, product.id, 0)
        repository.synchronize(scope, server)
        assertTrue(repository.observe(scope).value.cart.items.isEmpty())
        assertEquals(0, repository.observe(scope).value.pendingCount)
    }

    @Test fun localChangesWhileSendingAreNotLost() = runTest {
        repository.add(scope, product)
        val entered = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        val server = Server().apply { beforeWrite = { entered.complete(Unit); resume.await() } }
        val job = launch { repository.synchronize(scope, server) }
        entered.await()
        repository.add(scope, product)
        resume.complete(Unit)
        job.join()
        assertEquals(2, server.cart.totalQuantity)
        assertEquals(0, repository.observe(scope).value.pendingCount)
    }

    @Test fun sessionCancellationRetainsPreparedChangeForSafeRetry() = runTest {
        val server = Server().apply { beforeWrite = { throw CancellationException("account changed") } }
        repository.add(scope, product)
        assertFailsWith<CancellationException> { repository.synchronize(scope, server) }
        assertEquals(1, repository.observe(scope).value.pendingCount)
        assertFalse(repository.observe(scope).value.syncing)
        server.beforeWrite = null
        repository.synchronize(scope, server)
        assertEquals(1, server.cart.totalQuantity)
    }

    @Test fun anotherAccountOrServerNeverSeesOrReplaysThisCart() = runTest {
        repository.add(scope, product)
        for (other in listOf(OrderCheckoutScope("member-b", scope.backendOrigin), OrderCheckoutScope(scope.accountId, "https://other.example.test"))) {
            val server = Server()
            assertTrue(repository.observe(other).value.cart.items.isEmpty())
            repository.synchronize(other, server)
            assertTrue(server.writes.isEmpty())
        }
        assertEquals(1, repository.observe(scope).value.pendingCount)
    }

    @Test fun removingWhileResponseIsLostReconcilesThenRemovesWithoutDuplicate() = runTest {
        val server = Server().apply { loseNextResponse = true }
        repository.add(scope, product)
        repository.synchronize(scope, server)
        repository.clear(scope)
        repository.synchronize(scope, server)
        assertEquals(listOf(product.id to 1, product.id to 0), server.writes)
        assertTrue(server.cart.items.isEmpty())
        assertEquals(0, repository.observe(scope).value.pendingCount)
    }

    @Test fun definiteRejectionDoesNotTrapAnAlreadyQueuedRemoval() = runTest {
        val server = Server().apply { reject = true }
        repository.add(scope, product)
        repository.setQuantity(scope, product.id, 0)
        repository.synchronize(scope, server)
        repository.synchronize(scope, server)
        assertEquals(0, repository.observe(scope).value.pendingCount)
        assertTrue(server.cart.items.isEmpty())
    }

    @Test fun concurrentRemoteEditIsReportedRatherThanOverwrittenAfterLostResponse() = runTest {
        val server = Server().apply { loseNextResponse = true }
        repository.add(scope, product)
        repository.synchronize(scope, server)
        server.cart = server.cart.changeQuantity(product.id, 5)
        repository.synchronize(scope, server)
        assertContains(repository.observe(scope).value.error.orEmpty(), "otro dispositivo")
        assertEquals(1, server.writes.size)
        assertEquals(5, server.cart.totalQuantity)
    }
}
