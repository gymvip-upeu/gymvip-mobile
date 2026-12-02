package com.gymvip.mobile.presentation.screen.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.presentation.component.EmptyView
import com.gymvip.mobile.presentation.theme.GoldPrimary

@Composable
fun CartScreen(
    cart: ShoppingCart,
    activeOrder: SupplementOrder? = null,
    orders: List<SupplementOrder> = emptyList(),
    digitalPaymentLink: DigitalPaymentLink? = null,
    culqiEnabled: Boolean = false,
    mercadoPagoSandboxEnabled: Boolean = false,
    busy: Boolean = false,
    syncState: com.gymvip.mobile.data.repository.OfflineCartUiState = com.gymvip.mobile.data.repository.OfflineCartUiState(),
    canCheckout: Boolean = true,
    onSyncCart: () -> Unit = {},
    checkoutRetryPending: Boolean = false,
    checkoutReconciliationOnly: Boolean = false,
    cancellationStatuses: Map<String, String> = emptyMap(),
    receipt: OrderPaymentReceipt? = null,
    receiptLoading: Boolean = false,
    receiptError: String? = null,
    errorMessage: String? = null,
    onQuantityChange: (String, Int) -> Unit,
    onClearCart: () -> Unit,
    onCheckoutOrder: (paymentMethod: String, notes: String) -> Unit = { _, _ -> },
    onRefreshPaymentLink: () -> Unit = {},
    onSubmitPaymentEvidence: (reference: String, notes: String) -> Unit = { _, _ -> },
    onCancelOrder: (reason: String) -> Unit = {},
    onRefresh: () -> Unit = {},
    onViewReceipt: (String) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showEvidenceDialog by remember { mutableStateOf(false) }
    var showTicketDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showReceiptDialog by remember { mutableStateOf(false) }
    var linkOpenError by remember { mutableStateOf<String?>(null) }

    var selectedPaymentMethod by remember { mutableStateOf("EFECTIVO_MOSTRADOR") }
    val uriHandler = LocalUriHandler.current
    val estimatedAmounts = syncState.offline || syncState.pendingCount > 0
    val eligibleItems = if (estimatedAmounts) cart.items else cart.items.filter { item -> item.availableStock?.let { it >= item.quantity } == true }
    val eligibleSubtotal = ShoppingCart(eligibleItems).totalPrice
    val blockedItems = cart.items.size - eligibleItems.size
    val culqiAvailable = culqiEnabled && cart.totalPrice.cents in 600..999900
    val availableMethods = buildSet {
        add("EFECTIVO_MOSTRADOR")
        if (culqiAvailable) add("CULQI")
        if (mercadoPagoSandboxEnabled) add("MERCADOPAGO_SANDBOX")
    }
    LaunchedEffect(availableMethods) {
        if (selectedPaymentMethod !in availableMethods) selectedPaymentMethod = "EFECTIVO_MOSTRADOR"
    }
    var orderNotes by remember { mutableStateOf("") }
    var paymentReferenceInput by remember { mutableStateOf("") }
    var paymentNotesInput by remember { mutableStateOf("") }
    var cancelReasonInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Volver al catálogo") }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Mi Carrito de Suplementos",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Reserva suplementos y elige efectivo en recepción o pago seguro por enlace.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        TextButton(onClick = onRefresh, enabled = !busy) { Text("Actualizar carrito y pedidos") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        CartSyncNotice(syncState, onSyncCart)
        if (syncState.canCheckout) Text("Carrito sincronizado", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary)
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        linkOpenError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (checkoutRetryPending) {
            Text(if (checkoutReconciliationOnly)
                "Recuperamos una solicitud anterior. Para proteger tu privacidad, sus notas no se guardaron y no se reenviarán. Actualiza para consultar el estado o pide ayuda al gimnasio."
                else "Hay una solicitud de pago en seguimiento. Consulta su estado antes de confirmar otro pedido.",
                style = MaterialTheme.typography.bodySmall)
            if (checkoutReconciliationOnly) {
                TextButton(onClick = onRefresh, enabled = !busy) { Text("Consultar pedido recuperado") }
            } else if (cart.items.isEmpty()) {
                TextButton(onClick = { onCheckoutOrder(selectedPaymentMethod, orderNotes) }, enabled = !busy && canCheckout) { Text("Reintentar misma solicitud") }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Si existe un pedido activo, mostrar banner de seguimiento
        if (activeOrder != null) {
            ActiveOrderBanner(
                order = activeOrder,
                digitalPaymentLink = digitalPaymentLink,
                busy = busy,
                cancellationStatus = cancellationStatuses[activeOrder.id],
                onViewTicket = { showTicketDialog = true },
                onSubmitEvidence = { showEvidenceDialog = true },
                onCancelOrder = { showCancelDialog = true },
                onOpenPaymentLink = { url ->
                    linkOpenError = null
                    runCatching { uriHandler.openUri(url) }.onFailure { linkOpenError = "No pudimos abrir el enlace de pago. Intenta nuevamente." }
                },
                onRefreshPaymentLink = onRefreshPaymentLink,
                onViewReceipt = { showReceiptDialog = true; onViewReceipt(activeOrder.id) }
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (cart.items.isEmpty()) {
            if (orders.isEmpty()) {
                EmptyView(
                    icon = Icons.Outlined.ShoppingCart,
                    title = "Tu Carrito está Vacío",
                    message = "Agrega suplementos desde el catálogo para generar tu pedido.",
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Historial de pedidos", style = MaterialTheme.typography.titleMedium)
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(orders, key = { it.id }) { order ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(order.orderNumber, fontWeight = FontWeight.Bold)
                                Text("${order.orderStatus.label} · ${order.total.amountInSoles}")
                                Text("Pago: ${order.paymentStatus.label} · Retiro: ${order.fulfillmentStatus.label}")
                                if (order.paymentEnvironment == "SANDBOX") Text("Operación de prueba", style = MaterialTheme.typography.labelMedium)
                                if (order.financialReviewRequired) Text("Requiere revisión del gimnasio", color = MaterialTheme.colorScheme.error)
                                if (order.paymentStatus in setOf(PaymentStatus.VERIFICADO, PaymentStatus.DEVUELTO)) {
                                    TextButton(onClick = { showReceiptDialog = true; onViewReceipt(order.id) }, enabled = !receiptLoading) { Text("Consultar constancia interna") }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(cart.items, key = { it.product.id }) { item ->
                    CartItemRow(
                        item = item,
                        onQuantityChange = onQuantityChange,
                        enabled = !busy && !checkoutRetryPending,
                        pending = item.product.id in syncState.pendingProductIds,
                        allowUnverifiedQuantity = syncState.offline || syncState.pendingCount > 0
                    )
                }
            }

            // Panel de Resumen de Carrito
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (estimatedAmounts) "Subtotal estimado" else "Subtotal disponible",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = eligibleSubtotal.amountInSoles,
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (blockedItems > 0) {
                        Text(
                            "Ajusta o retira los productos indicados antes de confirmar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Al confirmar, el stock se reserva por 30 minutos. El enlace digital vence antes de la reserva.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )

                    Button(
                        enabled = !busy && canCheckout && (checkoutRetryPending || blockedItems == 0),
                        onClick = {
                            if (checkoutReconciliationOnly) onRefresh()
                            else if (checkoutRetryPending) onCheckoutOrder(selectedPaymentMethod, orderNotes)
                            else showCheckoutDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                    ) {
                        Text(
                            text = if (checkoutReconciliationOnly) "Consultar pedido recuperado"
                                else if (checkoutRetryPending) "Reintentar misma solicitud" else "Confirmar Pedido y Reservar Stock",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(
                        onClick = onClearCart,
                        enabled = !busy && !checkoutRetryPending,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Vaciar Carrito", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    // Modal de Checkout / Confirmación de Pedido
    if (showCheckoutDialog) {
        AlertDialog(
            onDismissRequest = { showCheckoutDialog = false },
            title = { Text("Confirmar Compra de Suplementos") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Total: ${cart.totalPrice.amountInSoles} (${cart.totalQuantity} productos)",
                        fontWeight = FontWeight.SemiBold,
                        color = GoldPrimary
                    )
                    Text("Elige cómo deseas pagar. El pedido se confirma únicamente después del cobro verificado.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedPaymentMethod == "EFECTIVO_MOSTRADOR", onClick = { selectedPaymentMethod = "EFECTIVO_MOSTRADOR" })
                        Text("Efectivo en recepción")
                    }
                    if (culqiAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedPaymentMethod == "CULQI", onClick = { selectedPaymentMethod = "CULQI" })
                        Text("Pago en línea con CulqiLink")
                    }
                    if (mercadoPagoSandboxEnabled) Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedPaymentMethod == "MERCADOPAGO_SANDBOX", onClick = { selectedPaymentMethod = "MERCADOPAGO_SANDBOX" })
                        Text("Mercado Pago · prueba")
                    }
                    if (selectedPaymentMethod in setOf("CULQI", "MERCADOPAGO_SANDBOX")) {
                        Text(if (selectedPaymentMethod == "MERCADOPAGO_SANDBOX")
                            "Operación de prueba. Volver a la app no confirma el pago; actualiza el estado del pedido." else
                            "Abrirás un enlace seguro de Culqi. Volver a la app no confirma el pago; espera el estado verificado.",
                            style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedTextField(
                        value = orderNotes,
                        onValueChange = { orderNotes = it },
                        label = { Text("Notas o instrucciones (opcional)") },
                        placeholder = { Text("Ej: Retiro por la tarde") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "⚠ Se generará una reserva temporal con bloqueo de stock de 30 minutos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCheckoutDialog = false
                        onCheckoutOrder(selectedPaymentMethod, orderNotes)
                    },
                    enabled = !busy && canCheckout && selectedPaymentMethod in availableMethods,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                ) {
                    Text("Confirmar Pedido", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCheckoutDialog = false }) {
                    Text("Volver")
                }
            }
        )
    }

    // Modal de Subida de Evidencia de Pago
    if (showEvidenceDialog && activeOrder != null) {
        AlertDialog(
            onDismissRequest = { showEvidenceDialog = false },
            title = { Text("Registrar Comprobante de Pago") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pedido: ${activeOrder.orderNumber}")
                    Text(
                        text = "Total a Pagar: ${activeOrder.total.amountInSoles}",
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )

                    OutlinedTextField(
                        value = paymentReferenceInput,
                        onValueChange = { paymentReferenceInput = it },
                        label = { Text("N° de Operación o Referencia *") },
                        placeholder = { Text("Ej: 78945612") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = paymentNotesInput,
                        onValueChange = { paymentNotesInput = it },
                        label = { Text("Observaciones (opcional)") },
                        placeholder = { Text("Ej: Yape a nombre de Carlos") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "La referencia será verificada en caja antes de autorizar la entrega de suplementos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (paymentReferenceInput.isNotBlank()) {
                            showEvidenceDialog = false
                            onSubmitPaymentEvidence(paymentReferenceInput.trim(), paymentNotesInput.trim())
                        }
                    },
                    enabled = paymentReferenceInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                ) {
                    Text("Enviar Comprobante", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEvidenceDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Modal de visualización del código de retiro
    if (showTicketDialog && activeOrder?.pickupToken != null && activeOrder.canShowPickup()) {
        AlertDialog(
            onDismissRequest = { showTicketDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.QrCode, contentDescription = null, tint = GoldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Código de Retiro en Mostrador")
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = activeOrder.orderNumber,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    activeOrder.ticketMetadata?.let { metadata ->
                        metadata.organizationName?.let { Text(it) }
                        metadata.branchName?.let { Text(it) }
                        metadata.expiresAtUtc?.let { Text("Vigencia: $it", style = MaterialTheme.typography.bodySmall) }
                        if (metadata.paymentEnvironment == "SANDBOX") Text("Ticket de prueba", style = MaterialTheme.typography.labelMedium)
                    }

                    // El código completo es la credencial verificable; no se muestra un QR decorativo.
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(2.dp, GoldPrimary, RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = activeOrder.pickupToken,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = Color.DarkGray
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Presente este código en el mostrador de recepción para retirar sus productos.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "⚠ Advertencia: Este ticket es una credencial de entrega física y no constituye comprobante de pago electrónico ante SUNAT.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTicketDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                ) {
                    Text("Entendido", color = Color.Black)
                }
            }
        )
    }

    // Modal de Cancelación de Pedido
    if (showCancelDialog && activeOrder != null) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancelar Pedido") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (activeOrder.needsSandboxCancellation(digitalPaymentLink))
                        "Solicitarás la cancelación de prueba. Actualiza el estado para comprobar el resultado; la solicitud no confirma la cancelación." else
                        "¿Deseas cancelar el pedido ${activeOrder.orderNumber}?")
                    OutlinedTextField(
                        value = cancelReasonInput,
                        onValueChange = { cancelReasonInput = it.take(500) },
                        enabled = cancellationStatuses[activeOrder.id] != "UNKNOWN",
                        label = { Text("Motivo de cancelación") },
                        placeholder = { Text("Ej: Cambio de opinión") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        showCancelDialog = false
                        onCancelOrder(cancelReasonInput.ifBlank { "Cancelado por el usuario" })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirmar Cancelación", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Volver")
                }
            }
        )
    }

    if (showReceiptDialog) {
        AlertDialog(
            onDismissRequest = { showReceiptDialog = false },
            title = { Text("Constancia interna") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        receiptLoading -> { CircularProgressIndicator(); Text("Consultando constancia…") }
                        receiptError != null -> Text(receiptError, color = MaterialTheme.colorScheme.error)
                        receipt != null -> {
                            Text("Pedido ${receipt.orderNumber}", fontWeight = FontWeight.Bold)
                            Text(receipt.organizationName)
                            Text(receipt.branchName)
                            if (receipt.paymentEnvironment == "SANDBOX") Text("Operación de prueba", color = MaterialTheme.colorScheme.primary)
                            Text("Total del pedido: ${receipt.total.amountInSoles}")
                            Text("Importe verificado: ${receipt.verifiedAmount.amountInSoles}")
                            Text("Fecha de verificación: ${receipt.verifiedAtUtc}")
                            Text(when (receipt.paymentStatus) {
                                "VERIFICADO" -> "Pago verificado"
                                "DEVUELTO" -> "Pago devuelto"
                                else -> "Consulta el estado actual con el gimnasio"
                            })
                            if (receipt.financialReviewRequired) Text("Requiere revisión del gimnasio. El retiro no está autorizado.", color = MaterialTheme.colorScheme.error)
                            receipt.items.forEach { Text("${it.quantity} × ${it.productName} · ${it.lineTotal.amountInSoles}") }
                            Text("Constancia interna. No es boleta ni factura electrónica. El ticket de retiro se consulta por separado.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReceiptDialog = false }) { Text("Cerrar") } }
        )
    }
}

@Composable
private fun ActiveOrderBanner(
    order: SupplementOrder,
    digitalPaymentLink: DigitalPaymentLink?,
    busy: Boolean,
    cancellationStatus: String?,
    onViewTicket: () -> Unit,
    onSubmitEvidence: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenPaymentLink: (String) -> Unit,
    onRefreshPaymentLink: () -> Unit,
    onViewReceipt: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pedido ${order.orderNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = order.orderStatus.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Total: ${order.total.amountInSoles} · Pago: ${order.paymentStatus.label} · Retiro: ${order.fulfillmentStatus.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (order.paymentEnvironment == "SANDBOX") Text("Operación de prueba", style = MaterialTheme.typography.labelMedium)
                if (order.financialReviewRequired) Text("Este pedido requiere revisión del gimnasio. El retiro está bloqueado.", color = MaterialTheme.colorScheme.error)
                cancellationStatus?.let {
                    Text(when (it) {
                        "REQUESTED" -> "Cancelación solicitada. Actualiza el pedido para consultar el resultado."
                        "UNKNOWN" -> "No se pudo confirmar la cancelación. Actualiza el estado o reintenta la misma solicitud."
                        "CONFIRMED" -> "Solicitud procesada. Consulta el estado actualizado del pedido."
                        else -> "La cancelación requiere revisión del gimnasio."
                    }, style = MaterialTheme.typography.bodySmall)
                }
                if (order.canShowPickup() && order.pickupToken != null) {
                    Button(
                        onClick = onViewTicket,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)
                    ) {
                        Icon(Icons.Default.QrCode, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ver código de retiro", color = Color.Black)
                    }
                }
                if (order.paymentStatus == PaymentStatus.PENDIENTE) {
                    if (order.paymentMethod == "TARJETA_PASARELA") {
                        Column {
                            val linkState = when (digitalPaymentLink?.status) {
                                "PENDING" -> "enlace activo"
                                "EXPIRED" -> "enlace vencido"
                                "REVIEW" -> "pago en revisión"
                                "UNKNOWN" -> "resultado sin confirmar; actualiza o consulta al gimnasio"
                                "CREATING" -> "solicitud en proceso"
                                "PAID" -> "actualizando el estado del pedido"
                                else -> "consultando enlace"
                            }
                            Text("Pago digital pendiente · $linkState",
                                style = MaterialTheme.typography.bodySmall)
                            val checkoutUrl = digitalPaymentLink?.takeIf { it.orderId == order.id }?.safeCheckoutUrl()
                            if (checkoutUrl != null && !order.financialReviewRequired && cancellationStatus == null) {
                                Button(onClick = { onOpenPaymentLink(checkoutUrl) }, enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary)) {
                                    Text("Abrir pago seguro", color = Color.Black)
                                }
                            }
                            TextButton(onClick = onRefreshPaymentLink, enabled = !busy) { Text("Actualizar estado") }
                        }
                    } else Text("Pago pendiente en caja", style = MaterialTheme.typography.bodySmall)
                    if (cancellationStatus == null || cancellationStatus == "UNKNOWN") {
                        OutlinedButton(onClick = onCancelOrder, enabled = !busy) {
                            Text(if (cancellationStatus == "UNKNOWN") "Reintentar cancelación" else "Cancelar pedido")
                        }
                    }
                }
                if (order.paymentStatus in setOf(PaymentStatus.VERIFICADO, PaymentStatus.DEVUELTO)) {
                    TextButton(onClick = onViewReceipt, enabled = !busy) { Text("Consultar constancia interna") }
                }
            }
        }
    }
}

@Composable
private fun CartItemRow(
    item: CartItem,
    onQuantityChange: (String, Int) -> Unit,
    enabled: Boolean = true,
    pending: Boolean = false,
    allowUnverifiedQuantity: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(item.product.name, style = MaterialTheme.typography.titleSmall)
            if (pending) Text("Pendiente de sincronización", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
            val warning = if (allowUnverifiedQuantity) null else when (val remaining = item.availableStock) {
                null -> "Actualiza el carrito para comprobar el stock."
                0 -> "Agotado. Quita este producto."
                else -> if (remaining < item.quantity) "Quedan $remaining unidades. Ajusta la cantidad." else null
            }
            if (warning != null) {
                Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.unitPrice.amountInSoles + " c/u", style = MaterialTheme.typography.bodySmall)
                    Text(
                        item.subtotal.amountInSoles,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (warning == null) GoldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onQuantityChange(item.product.id, item.quantity - 1) }, enabled = enabled) {
                        Icon(
                            if (item.quantity == 1) Icons.Default.Delete else Icons.Default.Remove,
                            contentDescription = if (item.quantity == 1) "Quitar producto" else "Disminuir cantidad"
                        )
                    }
                    Text(item.quantity.toString(), style = MaterialTheme.typography.titleMedium)
                    IconButton(
                        onClick = { onQuantityChange(item.product.id, item.quantity + 1) },
                        enabled = enabled && item.quantity < if (allowUnverifiedQuantity) 20 else minOf(20, item.availableStock ?: 0)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Aumentar cantidad")
                    }
                }
            }
        }
    }
}
