package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.local.GymVipDatabase
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

interface CartRemote {
    suspend fun fetch(): Result<ShoppingCart>
    suspend fun setQuantity(productId: String, quantity: Int): Result<ShoppingCart>
}

data class OfflineCartUiState(
    val cart: ShoppingCart = ShoppingCart(),
    val pendingCount: Int = 0,
    val pendingProductIds: Set<String> = emptySet(),
    val syncing: Boolean = false,
    val offline: Boolean = false,
    val serverValidated: Boolean = false,
    val error: String? = null,
    val localRevision: Long = 0
) {
    val canCheckout get() = serverValidated && !offline && !syncing && pendingCount == 0 && error == null
}

@Serializable
private data class CartChange(
    val id: String,
    val product: Product,
    val add: Boolean,
    val quantity: Int,
    val preparedBase: Int? = null,
    val preparedTarget: Int? = null,
    val rejection: String? = null
)

@Serializable
private data class SavedCart(
    val serverCart: ShoppingCart = ShoppingCart(),
    val pending: List<CartChange> = emptyList(),
    val revision: Long = 0
)

/** Durable cart intent only. This repository never creates orders, reservations or payments. */
@OptIn(ExperimentalUuidApi::class)
class OfflineCartRepository(private val database: GymVipDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val states = mutableMapOf<OrderCheckoutScope, MutableStateFlow<OfflineCartUiState>>()
    private val syncing = Mutex()
    private val queries get() = database.gymVipDatabaseQueries

    private fun load(scope: OrderCheckoutScope): SavedCart = queries.selectOfflineCart(scope.accountId, scope.backendOrigin)
        .executeAsOneOrNull()?.let { json.decodeFromString<SavedCart>(it) } ?: SavedCart()

    private fun visible(saved: SavedCart): ShoppingCart = saved.pending.fold(saved.serverCart) { cart, change ->
        val existing = cart.items.firstOrNull { it.product.id == change.product.id }
        val quantity = if (change.add) ((existing?.quantity ?: 0) + change.quantity).coerceAtMost(20) else change.quantity
        if (quantity <= 0) cart.changeQuantity(change.product.id, 0)
        else if (existing != null) cart.changeQuantity(change.product.id, quantity)
        else cart.copy(items = cart.items + CartItem(change.product, change.product.currentPrice, quantity))
    }

    fun observe(scope: OrderCheckoutScope): StateFlow<OfflineCartUiState> = states.getOrPut(scope) {
        val saved = load(scope)
        MutableStateFlow(OfflineCartUiState(cart = visible(saved), pendingCount = saved.pending.size,
            pendingProductIds = saved.pending.map { it.product.id }.toSet(), localRevision = saved.revision))
    }

    private fun write(scope: OrderCheckoutScope, saved: SavedCart) {
        queries.saveOfflineCart(scope.accountId, scope.backendOrigin, json.encodeToString(saved))
        val state = states.getOrPut(scope) { MutableStateFlow(OfflineCartUiState()) }
        state.value = state.value.copy(cart = visible(saved), pendingCount = saved.pending.size,
            pendingProductIds = saved.pending.map { it.product.id }.toSet(), localRevision = saved.revision)
    }

    private fun change(scope: OrderCheckoutScope, block: (SavedCart) -> SavedCart) = database.transaction {
        write(scope, block(load(scope)))
    }

    fun add(scope: OrderCheckoutScope, product: Product) {
        require(product.category == ProductCategory.SUPLEMENTO)
        require(product.availability == "DISPONIBLE") { "Este producto no figura disponible en el catálogo guardado." }
        change(scope) { saved ->
            val quantity = visible(saved).items.firstOrNull { it.product.id == product.id }?.quantity ?: 0
            require(quantity < 20) { "El máximo por producto es de 20 unidades." }
            saved.copy(pending = saved.pending + CartChange(Uuid.random().toString(), product, true, 1), revision = saved.revision + 1)
        }
    }

    fun setQuantity(scope: OrderCheckoutScope, productId: String, quantity: Int) {
        require(quantity in 0..20)
        change(scope) { saved ->
            val product = visible(saved).items.firstOrNull { it.product.id == productId }?.product
                ?: saved.pending.firstOrNull { it.product.id == productId }?.product
                ?: return@change saved
            // A definite stock/validation rejection can be replaced by an explicit user correction.
            val retained = saved.pending.filterNot { it.product.id == productId && it.rejection != null }
            saved.copy(pending = retained + CartChange(Uuid.random().toString(), product, false, quantity), revision = saved.revision + 1)
        }
    }

    fun clear(scope: OrderCheckoutScope) {
        val ids = observe(scope).value.cart.items.map { it.product.id }
        database.transaction { ids.forEach { setQuantity(scope, it, 0) } }
    }

    fun markOffline(scope: OrderCheckoutScope) {
        observe(scope)
        states.getValue(scope).value = states.getValue(scope).value.copy(offline = true, serverValidated = false)
    }

    /** Absolute quantities are persisted BEFORE sending, so a lost response never duplicates an ADD. */
    suspend fun synchronize(scope: OrderCheckoutScope, remote: CartRemote, retryRejected: Boolean = false) {
        observe(scope)
        if (!syncing.tryLock()) return
        fun status(block: (OfflineCartUiState) -> OfflineCartUiState) {
            states.getValue(scope).value = block(states.getValue(scope).value)
        }
        status { it.copy(syncing = true, error = null) }
        try {
            if (retryRejected) change(scope) { saved -> saved.copy(pending = saved.pending.map { it.copy(rejection = null) }) }
            val fetched = remote.fetch().getOrElse { failed -> fail(scope, failed); return }
            change(scope) { it.copy(serverCart = fetched) }
            status { it.copy(offline = false, serverValidated = true) }
            // A bounded pass keeps cancellation and account changes responsive even with a large queue.
            repeat(100) {
                val saved = load(scope)
                val command = saved.pending.firstOrNull() ?: return
                if (command.rejection != null) {
                    status { it.copy(error = command.rejection) }; return
                }
                val current = saved.serverCart.items.firstOrNull { it.product.id == command.product.id }?.quantity ?: 0
                if (command.preparedTarget != null && current == command.preparedTarget) {
                    acknowledge(scope, command.id, saved.serverCart); return@repeat
                }
                if (command.preparedTarget != null && current != command.preparedBase) {
                    reject(scope, command.id, "La cantidad cambió en otro dispositivo. Revisa este producto y ajusta su cantidad.")
                    return
                }
                val target = command.preparedTarget ?: if (command.add) current + command.quantity else command.quantity
                if (target !in 0..20) {
                    reject(scope, command.id, "El carrito del servidor alcanzó el máximo de 20 unidades. Ajusta la cantidad.")
                    return
                }
                change(scope) { latest -> latest.copy(pending = latest.pending.map {
                    if (it.id == command.id) it.copy(preparedBase = current, preparedTarget = target) else it
                }) }
                val updated = remote.setQuantity(command.product.id, target).getOrElse { error ->
                    if (error is AppError.Conflict || error is AppError.Validation || error is AppError.NotFound) {
                        reject(scope, command.id, error.message ?: "Revisa la disponibilidad del producto.")
                    } else fail(scope, error)
                    return
                }
                val actual = updated.items.firstOrNull { it.product.id == command.product.id }?.quantity ?: 0
                if (actual != target) {
                    change(scope) { it.copy(serverCart = updated) }
                    reject(scope, command.id, "El servidor actualizó la cantidad disponible. Revisa este producto.")
                    return
                }
                acknowledge(scope, command.id, updated)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            status { it.copy(syncing = false) }
            syncing.unlock()
        }
    }

    private fun acknowledge(scope: OrderCheckoutScope, id: String, cart: ShoppingCart) = change(scope) {
        it.copy(serverCart = cart, pending = it.pending.filterNot { command -> command.id == id })
    }

    private fun reject(scope: OrderCheckoutScope, id: String, message: String) {
        var superseded = false
        change(scope) { saved ->
            val rejected = saved.pending.firstOrNull { it.id == id } ?: return@change saved
            val position = saved.pending.indexOf(rejected)
            val correction = saved.pending.drop(position + 1).lastOrNull { it.product.id == rejected.product.id && !it.add }
            if (correction != null) {
                superseded = true
                val correctionIndex = saved.pending.indexOf(correction)
                saved.copy(pending = saved.pending.filterIndexed { index, command ->
                    command.product.id != rejected.product.id || index >= correctionIndex
                })
            } else saved.copy(pending = saved.pending.map { command -> if (command.id == id) command.copy(rejection = message) else command })
        }
        states.getValue(scope).value = states.getValue(scope).value.copy(error = if (superseded) null else message, offline = false)
    }

    private fun fail(scope: OrderCheckoutScope, error: Throwable) {
        states.getValue(scope).value = states.getValue(scope).value.copy(
            error = if (error is AppError.Network) null else error.message ?: "No pudimos sincronizar el carrito.",
            offline = error is AppError.Network, serverValidated = false)
    }
}
