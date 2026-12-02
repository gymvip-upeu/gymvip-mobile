package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*

/** Durable command identity only. Never persist notes, JWTs or payment URLs. */
class PendingCheckoutRepository(private val database: GymVipDatabase) {
    private val queries get() = database.gymVipDatabaseQueries
    private val inMemoryCommands = mutableMapOf<OrderCheckoutScope, OrderCheckoutAttempt>()
    data class Execution(val attempt: OrderCheckoutAttempt, val result: Result<DigitalPaymentLink>)

    fun load(scope: OrderCheckoutScope): OrderCheckoutAttempt? =
        queries.selectPendingCheckout(scope.accountId, scope.backendOrigin).executeAsOneOrNull()?.let {
            OrderCheckoutAttempt(it.paymentMethod, "", it.requestId, it.orderId, reconciliationOnly = it.notesOmitted != 0L)
        }

    /** Must finish before network I/O. An unresolved command cannot be replaced by another UUID. */
    fun begin(scope: OrderCheckoutScope, candidate: OrderCheckoutAttempt): OrderCheckoutAttempt = database.transactionWithResult {
        require(candidate.method in setOf("CULQI", "MERCADOPAGO_SANDBOX", "TARJETA_PASARELA"))
        require(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}").matches(candidate.requestId))
        val existing = load(scope)
        if (existing != null) {
            // Never replace the original notes with text supplied by a later retry.
            val original = inMemoryCommands[scope]
            if (existing.requestId == candidate.requestId && original?.requestId == existing.requestId) {
                original.copy(orderId = existing.orderId)
            } else existing
        } else {
            require(!candidate.reconciliationOnly)
            queries.insertPendingCheckout(scope.accountId, scope.backendOrigin, candidate.requestId,
                candidate.method, candidate.orderId, if (candidate.notes.isEmpty()) 0L else 1L)
            inMemoryCommands[scope] = candidate
            candidate
        }
    }

    suspend fun perform(scope: OrderCheckoutScope, candidate: OrderCheckoutAttempt,
                        send: suspend (OrderCheckoutAttempt) -> Result<DigitalPaymentLink>): Execution {
        val retained = begin(scope, candidate)
        if (retained.reconciliationOnly) return Execution(retained, Result.failure(AppError.Conflict(
            "CHECKOUT_RECONCILIATION_REQUIRED", "Consulta el estado del pedido recuperado antes de continuar.")))
        val result = send(retained)
        result.onSuccess { bindResponse(scope, retained.requestId, it) }
        // A generic 400/409 does not prove that a previous request never created an order.
        return Execution(retained, result)
    }

    /** Compare command and order identities: a replay cannot rebind a different order. */
    fun bindResponse(scope: OrderCheckoutScope, requestId: String, link: DigitalPaymentLink): Boolean = database.transactionWithResult {
        val existing = load(scope)
        if (existing == null || existing.requestId != requestId || !existing.matchesDigitalResponse(link)) false
        else {
            queries.bindPendingCheckoutOrder(link.orderId, scope.accountId, scope.backendOrigin, requestId)
            true
        }
    }

    /** Only the matching authenticated order settles the command. HTTP/link states alone never do. */
    fun resolve(scope: OrderCheckoutScope, requestId: String, order: SupplementOrder): Boolean = database.transactionWithResult {
        val existing = load(scope)
        val matchingEnvironment = existing?.method != "MERCADOPAGO_SANDBOX" || order.paymentEnvironment == "SANDBOX"
        if (existing == null || existing.requestId != requestId || existing.orderId != order.id ||
            order.paymentMethod != "TARJETA_PASARELA" || !matchingEnvironment || !order.resolvesCheckout()) false
        else {
            queries.deletePendingCheckout(scope.accountId, scope.backendOrigin, requestId)
            inMemoryCommands.remove(scope)
            true
        }
    }
}
