package com.gymvip.mobile.data.repository

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.*
import com.gymvip.mobile.domain.model.*
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class CartMutationCoordinatorTest {
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private val cartJson = """{"items":[{"supplementId":"new-product","name":"Creatina","unitPricePen":10,"quantity":1,"availableStock":8}]}"""
    private val pending = OrderCheckoutAttempt("MERCADOPAGO_SANDBOX", "", "11111111-1111-4111-8111-111111111111", "old-order")
    private val ready = CartEditContext(storageReady = true)

    @Test fun pendingAcknowledgedOrderAfterRestartDoesNotBlockNewDraft() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val session = Session()
        val scope = OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl)
        var requests = 0
        val client = GymVipHttpClient.create(MockEngine { request ->
            requests++
            assertEquals(HttpMethod.Put, request.method)
            assertTrue(request.url.encodedPath.endsWith("/member-app/cart"))
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals("new-product", body["supplementId"]?.jsonPrimitive?.content)
            assertEquals(1, body["quantity"]?.jsonPrimitive?.int)
            respond(cartJson, HttpStatusCode.OK, headers)
        }, tokenStore = session, enableLogging = false)
        try {
            GymVipDatabase.Schema.create(driver)
            val db = GymVipDatabase(driver)
            val store = PendingCheckoutRepository(db)
            store.begin(scope, pending.copy(orderId = null, notes = "Private original notes"))
            store.bindResponse(scope, pending.requestId, DigitalPaymentLink("link", "old-order", MoneyPen(1000), "PENDING", "", "", "MERCADOPAGO_SANDBOX", "SANDBOX"))
            val recovered = assertNotNull(PendingCheckoutRepository(db).load(scope))
            assertTrue(recovered.reconciliationOnly)
            val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), scope)
            val task = assertNotNull(coordinator.prepare(CartMutation.Add("new-product"), ShoppingCart(), ready.copy(pendingAttempt = recovered)))
            val updated = coordinator.execute(task).getOrThrow()
            assertEquals(1, requests)
            assertEquals(1, updated.totalQuantity)
            assertEquals("new-product", updated.items.single().product.id)
            assertEquals(pending.requestId, store.load(scope)?.requestId)
            assertEquals("old-order", store.load(scope)?.orderId)
        } finally { client.close(); driver.close() }
    }

    @Test fun unacknowledgedAttemptBlocksMutationWithAnExplanationAndNoRequest() = runTest {
        val session = Session()
        var requests = 0
        val client = GymVipHttpClient.create(MockEngine { requests++; respond(cartJson, HttpStatusCode.OK, headers) }, tokenStore = session, enableLogging = false)
        try {
            val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl))
            assertNull(coordinator.prepare(CartMutation.Add("new-product"), ShoppingCart(), ready.copy(pendingAttempt = pending.copy(orderId = null))))
            assertNotNull(coordinator.state.value.notice)
            assertFalse(coordinator.state.value.isBusy)
            assertEquals(0, requests)
        } finally { client.close() }
    }

    @Test fun busyIsReservedBeforeLaunchingAndASecondClickCannotStartAnotherRequest() = runTest {
        val session = Session()
        var requests = 0
        val client = GymVipHttpClient.create(MockEngine { requests++; respond(cartJson, HttpStatusCode.OK, headers) }, tokenStore = session, enableLogging = false)
        try {
            val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl))
            val first = assertNotNull(coordinator.prepare(CartMutation.Add("new-product"), ShoppingCart(), ready))
            assertTrue(coordinator.state.value.isBusy)
            assertNull(coordinator.prepare(CartMutation.Add("new-product"), ShoppingCart(), ready))
            coordinator.execute(first).getOrThrow()
            assertEquals(1, requests)
            assertFalse(coordinator.state.value.isBusy)
            assertNull(coordinator.state.value.notice)
        } finally { client.close() }
    }

    @Test fun acknowledgedOrderAlsoAllowsQuantityChangesAndClearingTheDraft() = runTest {
        val session = Session()
        val methods = mutableListOf<HttpMethod>()
        val client = GymVipHttpClient.create(MockEngine { request ->
            methods += request.method
            respond(if (request.method == HttpMethod.Delete) "" else cartJson, HttpStatusCode.OK, headers)
        }, tokenStore = session, enableLogging = false)
        try {
            val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl))
            val context = ready.copy(pendingAttempt = pending)
            val change = assertNotNull(coordinator.prepare(CartMutation.SetQuantity("new-product", 1), ShoppingCart(), context))
            val cart = coordinator.execute(change).getOrThrow()
            val clear = assertNotNull(coordinator.prepare(CartMutation.Clear, cart, context))
            assertEquals(0, coordinator.execute(clear).getOrThrow().totalQuantity)
            assertEquals(listOf(HttpMethod.Put, HttpMethod.Delete), methods)
        } finally { client.close() }
    }

    @Test fun authorizationStockAndNetworkFailuresKeepTheDraftAndShowSafeReasons() = runTest {
        val product = Product("kept", "Producto previo", "", ProductCategory.SUPLEMENTO, MoneyPen(1000))
        val original = ShoppingCart(listOf(CartItem(product, product.price, 2, 10)))
        val expectedReasons = listOf("sesión", "disponibilidad", "conexión")
        repeat(3) { scenario ->
            val session = Session()
            val client = GymVipHttpClient.create(MockEngine {
                when (scenario) {
                    0 -> respond("{}", HttpStatusCode.Unauthorized, headers)
                    1 -> respond("""{"message":"private-stock-internal-detail"}""", HttpStatusCode.BadRequest, headers)
                    else -> throw java.io.IOException("private-network-internal-detail")
                }
            }, tokenStore = session, enableLogging = false)
            try {
                val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl))
                val task = assertNotNull(coordinator.prepare(CartMutation.Add("new-product"), original, ready))
                var visibleCart = original
                coordinator.execute(task).onSuccess { visibleCart = it }
                assertEquals(original, visibleCart)
                assertContains(assertNotNull(coordinator.state.value.notice), expectedReasons[scenario], ignoreCase = true)
                assertFalse(coordinator.state.value.notice.orEmpty().contains("private-"))
                assertFalse(coordinator.state.value.isBusy)
            } finally { client.close() }
        }
    }

    @Test fun responseFromAnotherSessionCannotReplaceTheVisibleCart() = runTest {
        val session = Session()
        val client = GymVipHttpClient.create(MockEngine {
            session.token = "session-b"
            respond(cartJson, HttpStatusCode.OK, headers)
        }, tokenStore = session, enableLogging = false)
        try {
            val coordinator = CartMutationCoordinator(SupplementOrderApi(client), OrderSessionGuard(session), OrderCheckoutScope.fromBackend(session.account, GymVipHttpClient.baseUrl))
            val original = ShoppingCart()
            var visibleCart = original
            val task = assertNotNull(coordinator.prepare(CartMutation.Add("new-product"), original, ready))
            assertFailsWith<CancellationException> { coordinator.execute(task).onSuccess { visibleCart = it } }
            assertEquals(original, visibleCart)
            assertFalse(coordinator.state.value.isBusy)
        } finally { client.close() }
    }

    private class Session : SecureTokenStore {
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
