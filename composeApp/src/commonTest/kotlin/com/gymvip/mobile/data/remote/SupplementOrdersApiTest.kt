package com.gymvip.mobile.data.remote

import com.gymvip.mobile.data.local.SecureTokenStore
import com.gymvip.mobile.data.remote.api.GymVipHttpClient
import com.gymvip.mobile.data.remote.api.SupplementOrderApi
import com.gymvip.mobile.domain.model.canShowPickup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class SupplementOrdersApiTest {
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")
    private class Session : SecureTokenStore {
        var account = "account-a"
        var token = "test-session-token"
        override suspend fun getAccountId() = account
        override suspend fun getAccessToken() = token
        override suspend fun getRefreshToken(): String? = null
        override suspend fun saveTokens(accessToken: String, refreshToken: String?, accountId: String) {}
        override suspend fun clear() {}
        override suspend fun saveRememberedIdentifier(identifier: String) {}
        override suspend fun getRememberedIdentifier(): String? = null
        override suspend fun clearRememberedIdentifier() {}
    }

    @Test fun configAndProviderCheckoutPreserveSessionAndStableRequestContent() = runTest {
        val session = Session()
        val posted = mutableListOf<JsonObject>()
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("Bearer test-session-token", request.headers[HttpHeaders.Authorization])
            assertEquals("no-store", request.headers[HttpHeaders.CacheControl])
            assertTrue(request.url.parameters.isEmpty())
            when (request.url.encodedPath) {
                "/api/v1/member-app/orders/payment-config" -> respond("""{"culqiEnabled":false,"mercadoPagoSandboxEnabled":true}""", HttpStatusCode.OK, headers)
                "/api/v1/member-app/orders/checkout-digital" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    posted += Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                    respond("""{"id":"link","orderId":"order","amountPen":10,"status":"UNKNOWN","url":null,"expiresAt":null,"provider":"MERCADOPAGO_SANDBOX","paymentEnvironment":"SANDBOX"}""", HttpStatusCode.OK, headers)
                }
                else -> error("Unexpected order route")
            }
        }, tokenStore = session, enableLogging = false)
        try {
            val api = SupplementOrderApi(client).forSession(session.account, session.token)
            val config = api.paymentConfig().getOrThrow()
            assertFalse(config.culqiEnabled)
            assertTrue(config.mercadoPagoSandboxEnabled)
            repeat(2) {
                val link = api.checkoutDigital("11111111-1111-4111-8111-111111111111", "Retiro tarde", "MERCADOPAGO_SANDBOX").getOrThrow()
                assertEquals("UNKNOWN", link.status)
                assertEquals("SANDBOX", link.paymentEnvironment)
            }
            assertEquals(2, posted.size)
            posted.forEach {
                assertEquals("MERCADOPAGO_SANDBOX", it["provider"]?.jsonPrimitive?.content)
                assertEquals("Retiro tarde", it["customerNotes"]?.jsonPrimitive?.content)
                assertEquals("11111111-1111-4111-8111-111111111111", it["idempotencyKey"]?.jsonPrimitive?.content)
                assertFalse(it.containsKey("amountPen"))
            }
        } finally { client.close() }
    }

    @Test fun pinnedSessionRejectsChangedAccountOrTokenBeforeSending() = runTest {
        val session = Session()
        var sent = 0
        val client = GymVipHttpClient.create(engine = MockEngine {
            sent++
            respond("{}", HttpStatusCode.OK, headers)
        }, tokenStore = session, enableLogging = false)
        try {
            val api = SupplementOrderApi(client).forSession(session.account, session.token)
            session.account = "account-b"
            assertTrue(api.paymentConfig().isFailure)
            session.account = "account-a"
            session.token = "another-session"
            assertTrue(api.checkoutDigital("11111111-1111-4111-8111-111111111111", "").isFailure)
            assertEquals(0, sent)
        } finally { client.close() }
    }

    @Test fun unavailableConfigurationDefaultsClosedAndMappedHoldBlocksPickup() = runTest {
        val session = Session()
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            respond(if (request.url.encodedPath.endsWith("/payment-config")) "{}" else
                """[{"id":"order","orderNumber":"P-1","orderStatus":"LISTO_PARA_RETIRO","paymentStatus":"VERIFICADO","fulfillmentStatus":"LISTO","subtotalPen":10,"discountPen":0,"totalPen":10,"paymentMethod":"TARJETA_PASARELA","hasPickupToken":true,"financialReviewRequired":true,"paymentEnvironment":"SANDBOX","items":[]}]""",
                HttpStatusCode.OK, headers)
        }, tokenStore = session, enableLogging = false)
        try {
            val api = SupplementOrderApi(client).forSession(session.account, session.token)
            assertFalse(api.paymentConfig().getOrThrow().mercadoPagoSandboxEnabled)
            val order = api.orders().getOrThrow().single()
            assertFalse(order.canShowPickup())
            assertEquals("SANDBOX", order.paymentEnvironment)
        } finally { client.close() }
    }

    @Test fun sandboxCancelRetainsUuidAndReasonAndReceiptNeverUsesBrowserCredentials() = runTest {
        val session = Session()
        var cancels = 0
        val client = GymVipHttpClient.create(engine = MockEngine { request ->
            assertEquals("Bearer test-session-token", request.headers[HttpHeaders.Authorization])
            assertTrue(request.url.parameters.isEmpty())
            if (request.url.encodedPath.endsWith("/sandbox-cancel")) {
                val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                assertEquals("22222222-2222-4222-8222-222222222222", body["requestId"]?.jsonPrimitive?.content)
                assertEquals("Cambio de pedido", body["reason"]?.jsonPrimitive?.content)
                cancels++
                respond("""{"id":"command","kind":"CANCEL","status":"UNKNOWN","paymentEnvironment":"SANDBOX"}""", HttpStatusCode.OK, headers)
            } else {
                assertTrue(request.url.encodedPath.endsWith("/payment-receipt"))
                respond("""{"orderId":"order","orderNumber":"P-1","organizationName":"Gimnasio de prueba","organizationTaxId":"RUC-TEST","branchName":"Sede de prueba","branchAddress":"Dirección de prueba","customerName":"Socio de prueba","customerDocumentMasked":"***123","verifiedAtUtc":"2026-12-02T12:00:00Z","paymentMethod":"MERCADOPAGO_SANDBOX","paymentReference":"REF-TEST","subtotalPen":12,"discountPen":2,"totalPen":10,"verifiedAmountPen":10,"paymentStatus":"DEVUELTO","financialReviewRequired":true,"pickupStatus":"ANULADO","disclaimer":"Constancia interna de prueba","paymentEnvironment":"SANDBOX","items":[{"productName":"Creatina","productBrand":"Marca","productPresentation":"300 g","quantity":2,"unitFinalPricePen":6,"lineTotalPen":12}]}""", HttpStatusCode.OK, headers)
            }
        }, tokenStore = session, enableLogging = false)
        try {
            val api = SupplementOrderApi(client).forSession(session.account, session.token)
            repeat(2) { assertEquals("UNKNOWN", api.cancelSandbox("order", "22222222-2222-4222-8222-222222222222", "Cambio de pedido").getOrThrow().status) }
            assertEquals(2, cancels)
            val receipt = api.paymentReceipt("order").getOrThrow()
            assertTrue(receipt.financialReviewRequired)
            assertEquals("DEVUELTO", receipt.paymentStatus)
            assertEquals("RUC-TEST", receipt.organizationTaxId)
            assertEquals("Dirección de prueba", receipt.branchAddress)
            assertEquals("Socio de prueba", receipt.customerName)
            assertEquals("***123", receipt.customerDocumentMasked)
            assertEquals("MERCADOPAGO_SANDBOX", receipt.paymentMethod)
            assertEquals("REF-TEST", receipt.paymentReference)
            assertEquals(1200L, receipt.subtotal?.cents)
            assertEquals(200L, receipt.discount?.cents)
            assertEquals("ANULADO", receipt.pickupStatus)
            assertEquals("Constancia interna de prueba", receipt.disclaimer)
            assertEquals(2, receipt.items.single().quantity)
        } finally { client.close() }
    }
}
