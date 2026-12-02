package com.gymvip.mobile

import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.repository.CartRemote
import com.gymvip.mobile.data.repository.OfflineCartRepository
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Isolated Android SQLite storage and deterministic cart gateway; never sends real orders. */
class OfflineCartDeviceTest {
    @Test fun androidStorageSurvivesRestartAndReconnectWithoutDuplicatingAnAcceptedChange() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "offline-cart-test-${java.util.UUID.randomUUID()}.db"
        val scope = OrderCheckoutScope("device-test-member", "https://device-test.example.invalid")
        val product = Product("device-creatine", "Creatina de prueba", "", ProductCategory.SUPLEMENTO,
            MoneyPen(15900), availability = "DISPONIBLE")
        var serverCart = ShoppingCart()
        var loseResponse = true
        var writes = 0
        val remote = object : CartRemote {
            override suspend fun fetch() = Result.success(serverCart)
            override suspend fun setQuantity(productId: String, quantity: Int): Result<ShoppingCart> {
                writes++
                serverCart = ShoppingCart(listOf(CartItem(product, MoneyPen(14900), quantity, 10)))
                if (loseResponse) { loseResponse = false; return Result.failure(AppError.Network("Test: response lost")) }
                return Result.success(serverCart)
            }
        }
        AndroidSqliteDriver(GymVipDatabase.Schema, context, name).use { driver ->
            val repository = OfflineCartRepository(GymVipDatabase(driver))
            repository.markOffline(scope)
            repository.add(scope, product)
            assertEquals(1, repository.observe(scope).value.cart.totalQuantity)
            assertFalse(repository.observe(scope).value.canCheckout)
        }
        AndroidSqliteDriver(GymVipDatabase.Schema, context, name).use { driver ->
            val repository = OfflineCartRepository(GymVipDatabase(driver))
            assertEquals(1, repository.observe(scope).value.pendingCount)
            repository.synchronize(scope, remote)
            assertEquals(1, repository.observe(scope).value.pendingCount)
        }
        AndroidSqliteDriver(GymVipDatabase.Schema, context, name).use { driver ->
            val repository = OfflineCartRepository(GymVipDatabase(driver))
            repository.synchronize(scope, remote)
            assertEquals(1, writes)
            assertEquals(0, repository.observe(scope).value.pendingCount)
            assertEquals(14900L, repository.observe(scope).value.cart.totalPrice.cents)
            assertTrue(repository.observe(scope).value.canCheckout)
        }
        context.deleteDatabase(name)
        Unit
    }
}
