package com.gymvip.mobile.domain.model

import io.ktor.http.Url

/** No navigation or payment side effects: callers must use the returned URL only. */
fun DigitalPaymentLink.safeCheckoutUrl(): String? {
    if (status != "PENDING" || url.any { it.isWhitespace() || it.code <= 32 || it.code == 127 || it == '\\' }) return null
    val parsed = runCatching { Url(url) }.getOrNull() ?: return null
    if (!url.startsWith("https://") || parsed.protocol.name != "https" || parsed.port != 443 ||
        !parsed.user.isNullOrEmpty() || !parsed.password.isNullOrEmpty() || parsed.fragment.isNotEmpty() ||
        url.substringAfter("https://").substringBefore('/').contains('@') ||
        parsed.parameters.names().any { it.lowercase() in setOf("access_token", "token", "secret", "key", "api_key", "password") }) return null
    return when (provider) {
        "CULQI" -> url.takeIf { parsed.host == "culqi.com" || parsed.host.endsWith(".culqi.com") }
        "MERCADOPAGO_SANDBOX" -> url.takeIf {
            paymentEnvironment == "SANDBOX" && Regex(
                "https://www[.]mercadopago[.]com[.]pe/checkout/v1/redirect[?]order_id=ORDTST[A-Z0-9]{10,60}"
            ).matches(it)
        }
        else -> null
    }
}

fun SupplementOrder.canShowPickup(): Boolean = !financialReviewRequired && hasPickupToken &&
    orderStatus == OrderStatus.LISTO_PARA_RETIRO && paymentStatus == PaymentStatus.VERIFICADO &&
    fulfillmentStatus == FulfillmentStatus.LISTO

fun SupplementOrder.needsSandboxCancellation(link: DigitalPaymentLink?): Boolean =
    paymentEnvironment == "SANDBOX" || (link?.orderId == id && link.provider == "MERCADOPAGO_SANDBOX")

fun OrderCheckoutAttempt.matchesDigitalResponse(link: DigitalPaymentLink): Boolean {
    val expectedProvider = if (method == "TARJETA_PASARELA") "CULQI" else method
    return expectedProvider == link.provider && link.orderId.isNotBlank() &&
        (expectedProvider != "MERCADOPAGO_SANDBOX" || link.paymentEnvironment == "SANDBOX") &&
        (orderId == null || orderId == link.orderId)
}

/** An HTTP acknowledgement does not resolve the payment attempt. Never generate a new UUID here. */
fun OrderCheckoutAttempt.afterDigitalResponse(link: DigitalPaymentLink): OrderCheckoutAttempt? {
    if (!matchesDigitalResponse(link)) return this
    return copy(orderId = link.orderId)
}

fun SupplementOrder.resolvesCheckout(): Boolean = paymentStatus in setOf(PaymentStatus.VERIFICADO, PaymentStatus.DEVUELTO) ||
    orderStatus in setOf(OrderStatus.ENTREGADO, OrderStatus.CANCELADO, OrderStatus.RECHAZADO, OrderStatus.EXPIRADO, OrderStatus.DEVUELTO)
