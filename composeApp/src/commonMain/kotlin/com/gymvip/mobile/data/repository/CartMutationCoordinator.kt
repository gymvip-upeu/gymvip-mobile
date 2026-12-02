package com.gymvip.mobile.data.repository

import com.gymvip.mobile.data.remote.api.OrderSessionGuard
import com.gymvip.mobile.data.remote.api.SupplementOrderApi
import com.gymvip.mobile.domain.error.AppError
import com.gymvip.mobile.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface CartMutation {
    data class Add(val productId: String) : CartMutation
    data class SetQuantity(val productId: String, val quantity: Int) : CartMutation
    data object Clear : CartMutation
}

data class CartEditContext(val storageReady: Boolean, val orderBusy: Boolean = false,
    val refreshingOrders: Boolean = false, val pendingAttempt: OrderCheckoutAttempt? = null)

data class CartMutationState(val isBusy: Boolean = false, val notice: String? = null)

fun cartEditBlockReason(context: CartEditContext, mutationBusy: Boolean = false): String? = when {
    !context.storageReady -> "Estamos recuperando tus pedidos. Actualiza el carrito antes de continuar."
    mutationBusy || context.orderBusy -> "Espera a que termine la operación del carrito o pedido."
    context.refreshingOrders -> "Estamos actualizando tu carrito. Intenta de nuevo al terminar."
    context.pendingAttempt != null && context.pendingAttempt.orderId.isNullOrBlank() ->
        "Hay una solicitud sin confirmar. Consulta su estado antes de cambiar el carrito."
    else -> null
}

/** One draft mutation at a time; a permit is reserved synchronously before launching its coroutine. */
class CartMutationCoordinator(private val api: SupplementOrderApi, private val session: OrderSessionGuard,
                              private val scope: OrderCheckoutScope) {
    class Task internal constructor(internal val sequence: Long, internal val action: CartMutation,
                                    internal val original: ShoppingCart)
    private val mutableState = MutableStateFlow(CartMutationState())
    val state = mutableState.asStateFlow()
    private var sequence = 0L
    private var activeTask: Long? = null

    fun clearNotice() {
        mutableState.value = mutableState.value.copy(notice = null)
    }

    fun prepare(action: CartMutation, cart: ShoppingCart, context: CartEditContext): Task? {
        val reason = cartEditBlockReason(context, mutableState.value.isBusy)
        if (reason != null) {
            mutableState.value = mutableState.value.copy(notice = reason)
            return null
        }
        if (action is CartMutation.Add && (cart.items.firstOrNull { it.product.id == action.productId }?.quantity ?: 0) >= 20) {
            mutableState.value = CartMutationState(notice = "Puedes agregar hasta 20 unidades de cada producto.")
            return null
        }
        val task = Task(++sequence, action, cart)
        activeTask = task.sequence
        mutableState.value = CartMutationState(isBusy = true)
        return task
    }

    suspend fun execute(task: Task): Result<ShoppingCart> {
        if (activeTask != task.sequence) return Result.failure(AppError.Validation("Actualiza el carrito antes de repetir la operación."))
        try {
            val result = session.call(scope) { token ->
                val bound = api.forSession(scope.accountId, token)
                when (val action = task.action) {
                    is CartMutation.Add -> bound.setQuantity(action.productId,
                        (task.original.items.firstOrNull { it.product.id == action.productId }?.quantity ?: 0) + 1)
                    is CartMutation.SetQuantity -> bound.setQuantity(action.productId, action.quantity)
                    CartMutation.Clear -> bound.clearCart().map { ShoppingCart() }
                }
            }
            result.onSuccess { mutableState.value = mutableState.value.copy(notice = null) }
            result.onFailure { error -> mutableState.value = mutableState.value.copy(notice = when (error) {
                is AppError.Unauthorized -> "Tu sesión venció. Vuelve a iniciar sesión para actualizar el carrito."
                is AppError.Forbidden -> "Tu cuenta no puede cambiar este carrito. Consulta con el gimnasio."
                is AppError.Validation, is AppError.Conflict -> "Cambió la disponibilidad del producto. Actualiza y revisa la cantidad."
                is AppError.Network -> "No pudimos actualizar el carrito. Revisa tu conexión e intenta nuevamente."
                else -> "No pudimos actualizar el carrito. Intenta nuevamente."
            }) }
            return result
        } finally {
            if (activeTask == task.sequence) {
                activeTask = null
                mutableState.value = mutableState.value.copy(isBusy = false)
            }
        }
    }
}
