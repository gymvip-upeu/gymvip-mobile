package com.gymvip.mobile.domain

import com.gymvip.mobile.domain.model.*
import kotlin.test.*

class OrdersCheckoutPolicyTest {
    private val checkoutUrl = "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789"
    private fun link(url: String, status: String = "PENDING", provider: String = "MERCADOPAGO_SANDBOX", environment: String = "SANDBOX") =
        DigitalPaymentLink("link", "order", MoneyPen(1000), status, url, "", provider, environment)

    @Test fun opensOnlyTheExactSandboxOrdersCheckout() {
        assertNotNull(link(checkoutUrl).safeCheckoutUrl())
        listOf(
            "http://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789",
            "https://www.mercadopago.com.pe.evil.test/checkout/v1/redirect?order_id=ORDTST0123456789",
            "https://user@www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORD123",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789&access_token=secret",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789&order_id=ORDTST9876543210",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST0123456789#secret"
        ).forEach { assertNull(link(it).safeCheckoutUrl(), it) }
        listOf("ORDTST123", "ORDTST012345678a", "ORDTST01234_6789", "ORDTST01234-6789", "ORDTST" + "A".repeat(61))
            .forEach { assertNull(link("https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=$it").safeCheckoutUrl(), it) }
        assertNotNull(link("https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST" + "A".repeat(60)).safeCheckoutUrl())
    }

    @Test fun uncertainOrHeldLinksNeverOpenEvenWithAValidUrl() {
        val url = checkoutUrl
        listOf("CREATING", "UNKNOWN", "REVIEW", "EXPIRED", "PAID").forEach { assertNull(link(url, it).safeCheckoutUrl()) }
        assertNull(link(url, environment = "PRODUCTION").safeCheckoutUrl())
        assertNotNull(link("https://link.culqi.com/pago", provider = "CULQI", environment = "NOT_CLASSIFIED").safeCheckoutUrl())
        assertNull(link("https://user@link.culqi.com/pago", provider = "CULQI").safeCheckoutUrl())
        assertNull(link("https://@link.culqi.com/pago", provider = "CULQI").safeCheckoutUrl())
        assertNull(link("https://link.culqi.com/pago?access_token=secret", provider = "CULQI").safeCheckoutUrl())
        assertNull(link(url, provider = "UNKNOWN").safeCheckoutUrl())
    }

    @Test fun uncertainCheckoutKeepsTheSameUuidAndPayloadUntilThatOrderIsResolved() {
        val attempt = OrderCheckoutAttempt("MERCADOPAGO_SANDBOX", "Retiro tarde", "11111111-1111-4111-8111-111111111111")
        listOf("CREATING", "UNKNOWN", "REVIEW").forEach { state ->
            val retained = assertNotNull(attempt.afterDigitalResponse(link(checkoutUrl, state)))
            assertEquals(attempt.requestId, retained.requestId)
            assertEquals("Retiro tarde", retained.notes)
            assertEquals("MERCADOPAGO_SANDBOX", retained.method)
            assertEquals("order", retained.orderId)
            assertEquals(retained, retained.afterDigitalResponse(link(checkoutUrl, state)))
            assertEquals(retained, retained.afterDigitalResponse(link(checkoutUrl).copy(orderId = "another-order")))
        }
        val retained = assertNotNull(attempt.afterDigitalResponse(link(checkoutUrl, "UNKNOWN")))
        // A link acknowledgement is not authoritative order verification. Keep the durable command.
        assertEquals(retained, retained.afterDigitalResponse(link(checkoutUrl)))
        assertEquals(retained, retained.afterDigitalResponse(link("", "PAID")))
        assertEquals(retained, retained.afterDigitalResponse(link("", "EXPIRED")))
        assertNotNull(retained.afterDigitalResponse(link("https://untrusted.test", "PENDING")))
        assertEquals(retained, retained.afterDigitalResponse(link(checkoutUrl).copy(provider = "CULQI")))
        assertEquals(retained, retained.afterDigitalResponse(link("", "PAID").copy(paymentEnvironment = "PRODUCTION")))
    }

    @Test fun financialHoldAndInconsistentPreparationBlockPickup() {
        val ready = SupplementOrder("order", "P-1", emptyList(), MoneyPen(1000), MoneyPen.ZERO, MoneyPen(1000),
            OrderStatus.LISTO_PARA_RETIRO, PaymentStatus.VERIFICADO, FulfillmentStatus.LISTO,
            "TARJETA_PASARELA", null, null, "opaque", true)
        assertTrue(ready.canShowPickup())
        assertFalse(ready.copy(financialReviewRequired = true).canShowPickup())
        assertFalse(ready.copy(orderStatus = OrderStatus.CANCELADO).canShowPickup())
        assertFalse(ready.copy(fulfillmentStatus = FulfillmentStatus.PENDIENTE).canShowPickup())
        assertFalse(ready.copy(paymentStatus = PaymentStatus.DEVUELTO).canShowPickup())
    }
}
