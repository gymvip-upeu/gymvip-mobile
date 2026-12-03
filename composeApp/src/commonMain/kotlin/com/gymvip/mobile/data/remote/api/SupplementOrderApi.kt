package com.gymvip.mobile.data.remote.api

import com.gymvip.mobile.domain.model.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
private data class CartItemResponse(
    val supplementId: String, val name: String, val brand: String? = null,
    val presentation: String? = null, val flavor: String? = null,
    val unitPricePen: Double, val quantity: Int, val availableStock: Int? = null
)

@Serializable
private data class CartResponse(val items: List<CartItemResponse> = emptyList())

@Serializable
private data class UpdateCartRequest(val supplementId: String, val quantity: Int)

@Serializable
private data class CashCheckoutRequest(val paymentMethod: String, val customerNotes: String, val idempotencyKey: String)

@Serializable
private data class DigitalCheckoutRequest(val customerNotes: String, val idempotencyKey: String, val provider: String = "CULQI")

@Serializable
private data class PaymentConfigResponse(val culqiEnabled: Boolean = false, val mercadoPagoSandboxEnabled: Boolean = false)

@Serializable
private data class DigitalPaymentLinkResponse(
    val id: String, val orderId: String, val amountPen: Double,
    val status: String, val url: String? = null, val expiresAt: String? = null,
    val provider: String = "CULQI", val paymentEnvironment: String = "NOT_CLASSIFIED"
)

@Serializable
private data class CancelOrderRequest(val reason: String)

@Serializable
private data class SandboxCancelRequest(val requestId: String, val reason: String)

@Serializable
private data class SandboxActionResponse(val status: String, val paymentEnvironment: String = "SANDBOX")

@Serializable
private data class OrderResponse(
    val id: String, val orderNumber: String,
    val orderStatus: String, val paymentStatus: String, val fulfillmentStatus: String,
    val subtotalPen: Double, val discountPen: Double, val totalPen: Double,
    val paymentMethod: String, val paymentReference: String? = null,
    val reservationExpiresAtUtc: String? = null, val hasPickupToken: Boolean = false,
    val items: List<OrderItemResponse> = emptyList(),
    val paymentEnvironment: String = "NOT_CLASSIFIED", val financialReviewRequired: Boolean = false
)

@Serializable
private data class OrderItemResponse(
    val productName: String, val productBrand: String, val productPresentation: String,
    val quantity: Int, val unitFinalPricePen: Double, val lineTotalPen: Double
)

@Serializable
private data class PickupTicketResponse(val pickupToken: String, val organizationName: String? = null,
    val branchName: String? = null, val expiresAtUtc: String? = null, val paymentEnvironment: String = "NOT_CLASSIFIED")

@Serializable
private data class PaymentReceiptResponse(val orderId: String, val orderNumber: String, val organizationName: String,
    val branchName: String, val verifiedAtUtc: String, val totalPen: Double, val verifiedAmountPen: Double,
    val paymentStatus: String, val financialReviewRequired: Boolean = false,
    val paymentEnvironment: String = "NOT_CLASSIFIED", val items: List<OrderItemResponse> = emptyList(),
    val organizationTaxId: String? = null, val branchAddress: String? = null,
    val customerName: String? = null, val customerDocumentMasked: String? = null,
    val paymentMethod: String? = null, val paymentReference: String? = null,
    val subtotalPen: Double? = null, val discountPen: Double? = null,
    val pickupStatus: String? = null, val disclaimer: String? = null)

class SupplementOrderApi private constructor(private val client: HttpClient, private val accountId: String?, private val accessToken: String?) {
    constructor(client: HttpClient) : this(client, null, null)
    fun forSession(accountId: String, accessToken: String): SupplementOrderApi {
        require(accountId.isNotBlank() && accessToken.isNotBlank())
        return SupplementOrderApi(client, accountId, accessToken)
    }
    private fun HttpRequestBuilder.bindSession() {
        val account = accountId ?: throw com.gymvip.mobile.domain.error.AppError.Unauthorized("Vuelve a iniciar sesión para consultar tus pedidos.")
        attributes.put(GymVipHttpClient.expectedAccountId, account)
        attributes.put(GymVipHttpClient.expectedAccessToken, requireNotNull(accessToken))
        header("Cache-Control", "no-store")
    }
    private val base get() = "${GymVipHttpClient.baseUrl}/api/v1/member-app"

    suspend fun cart(): Result<ShoppingCart> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/cart") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<CartResponse>().toDomain()
    }

    suspend fun setQuantity(productId: String, quantity: Int): Result<ShoppingCart> = GymVipHttpClient.safeApiCall {
        val response = client.put("$base/cart") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(UpdateCartRequest(productId, quantity))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<CartResponse>().toDomain()
    }

    suspend fun clearCart(): Result<Unit> = GymVipHttpClient.safeApiCall {
        val response = client.delete("$base/cart") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
    }

    suspend fun checkoutCash(idempotencyKey: String, notes: String): Result<SupplementOrder> = GymVipHttpClient.safeApiCall {
        val response = client.post("$base/orders/checkout") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(CashCheckoutRequest("EFECTIVO_MOSTRADOR", notes, idempotencyKey))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<OrderResponse>().toDomain()
    }

    suspend fun paymentConfig(): Result<OrderPaymentConfig> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/orders/payment-config") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<PaymentConfigResponse>().let { OrderPaymentConfig(it.culqiEnabled, it.mercadoPagoSandboxEnabled) }
    }

    suspend fun checkoutDigital(idempotencyKey: String, notes: String, provider: String = "CULQI"): Result<DigitalPaymentLink> = GymVipHttpClient.safeApiCall {
        require(provider in setOf("CULQI", "MERCADOPAGO_SANDBOX"))
        val response = client.post("$base/orders/checkout-digital") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(DigitalCheckoutRequest(notes, idempotencyKey, provider))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<DigitalPaymentLinkResponse>().toDomain()
    }

    suspend fun checkoutCulqi(idempotencyKey: String, notes: String): Result<DigitalPaymentLink> = GymVipHttpClient.safeApiCall {
        val response = client.post("$base/orders/checkout-culqi") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(DigitalCheckoutRequest(notes, idempotencyKey))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<DigitalPaymentLinkResponse>().toDomain()
    }

    suspend fun paymentLinkForOrder(orderId: String): Result<DigitalPaymentLink> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/orders/$orderId/payment-link") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<DigitalPaymentLinkResponse>().toDomain()
    }

    suspend fun orders(): Result<List<SupplementOrder>> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/orders") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<List<OrderResponse>>().map { order -> order.toDomain() }
    }

    suspend fun pickupTicket(orderId: String): Result<OrderPickupTicket> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/orders/$orderId/pickup-ticket") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<PickupTicketResponse>().let { OrderPickupTicket(it.pickupToken,
            PickupTicketMetadata(it.organizationName, it.branchName, it.expiresAtUtc, it.paymentEnvironment)) }
    }

    suspend fun cancel(orderId: String, reason: String): Result<SupplementOrder> = GymVipHttpClient.safeApiCall {
        val response = client.post("$base/orders/$orderId/cancel") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(CancelOrderRequest(reason))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<OrderResponse>().toDomain()
    }

    suspend fun cancelSandbox(orderId: String, requestId: String, reason: String): Result<SandboxOrderAction> = GymVipHttpClient.safeApiCall {
        val response = client.post("$base/orders/$orderId/sandbox-cancel") {
            bindSession()
            contentType(ContentType.Application.Json)
            setBody(SandboxCancelRequest(requestId, reason))
        }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<SandboxActionResponse>().let { SandboxOrderAction(it.status, it.paymentEnvironment) }
    }

    suspend fun paymentReceipt(orderId: String): Result<OrderPaymentReceipt> = GymVipHttpClient.safeApiCall {
        val response = client.get("$base/orders/$orderId/payment-receipt") { bindSession() }
        if (!response.status.isSuccess()) throw GymVipHttpClient.parseResponseError(response)
        response.body<PaymentReceiptResponse>().let { receipt -> OrderPaymentReceipt(receipt.orderId, receipt.orderNumber,
            receipt.organizationName, receipt.branchName, receipt.verifiedAtUtc, MoneyPen.fromDouble(receipt.totalPen),
            MoneyPen.fromDouble(receipt.verifiedAmountPen), receipt.paymentStatus, receipt.financialReviewRequired,
            receipt.paymentEnvironment, receipt.items.map { it.toDomain() },
            receipt.organizationTaxId, receipt.branchAddress, receipt.customerName, receipt.customerDocumentMasked,
            receipt.paymentMethod, receipt.paymentReference, receipt.subtotalPen?.let(MoneyPen::fromDouble),
            receipt.discountPen?.let(MoneyPen::fromDouble), receipt.pickupStatus, receipt.disclaimer) }
    }

    private fun CartResponse.toDomain() = ShoppingCart(items.map { item ->
        val price = MoneyPen.fromDouble(item.unitPricePen)
        CartItem(
            Product(item.supplementId, item.name, "", ProductCategory.SUPLEMENTO, price,
                brand = item.brand, presentation = item.presentation, flavor = item.flavor,
                availability = when (item.availableStock) { null -> null; 0 -> "AGOTADO"; else -> "DISPONIBLE" }),
            price, item.quantity, item.availableStock
        )
    })

    private fun DigitalPaymentLinkResponse.toDomain() = DigitalPaymentLink(
        id, orderId, MoneyPen.fromDouble(amountPen), status, url.orEmpty(), expiresAt.orEmpty(), provider, paymentEnvironment
    )

    private fun OrderResponse.toDomain() = SupplementOrder(
        id, orderNumber,
        items.map { it.toDomain() },
        MoneyPen.fromDouble(subtotalPen), MoneyPen.fromDouble(discountPen), MoneyPen.fromDouble(totalPen),
        enumValueOf(orderStatus), enumValueOf(paymentStatus), enumValueOf(fulfillmentStatus),
        paymentMethod, paymentReference, reservationExpiresAtUtc, null, hasPickupToken, paymentEnvironment, financialReviewRequired
    )
    private fun OrderItemResponse.toDomain() = OrderItemSnapshot(productName, productBrand, productPresentation,
        quantity, MoneyPen.fromDouble(unitFinalPricePen), MoneyPen.fromDouble(lineTotalPen))
}
