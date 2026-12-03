package com.gymvip.mobile.features.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymvip.mobile.domain.model.OrderPaymentReceipt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun PaymentReceiptDialog(receipt: OrderPaymentReceipt?, loading: Boolean, error: String?, onDismiss: () -> Unit) {
    val exporter = rememberReceiptExporter()
    val scope = rememberCoroutineScope()
    var saving by remember(receipt?.orderId) { mutableStateOf(false) }
    var exportMessage by remember(receipt?.orderId) { mutableStateOf<String?>(null) }
    var exportFailed by remember(receipt?.orderId) { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 6.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Outlined.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Constancia de compra", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(start = 10.dp))
                        IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Cerrar constancia") }
                    }
                    HorizontalDivider()
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        when {
                            loading -> { CircularProgressIndicator(); Text("Consultando constancia…") }
                            error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                            receipt != null -> ReceiptContent(receipt)
                        }
                    }
                    if (receipt != null && !loading && error == null) {
                        HorizontalDivider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            exportMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                                color = if (exportFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
                            if (!exporter.supported) Text("Descarga PDF disponible en la app Android.", style = MaterialTheme.typography.bodySmall)
                            Button(onClick = {
                                saving = true; exportMessage = null; exportFailed = false
                                scope.launch {
                                    try { exportMessage = exporter.save(receipt) }
                                    catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { exportFailed = true; exportMessage = "No se pudo guardar el PDF. Revisa el espacio disponible y vuelve a intentar." }
                                    finally { saving = false }
                                }
                            }, enabled = exporter.supported && !saving, modifier = Modifier.fillMaxWidth()) {
                                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                else Icon(Icons.Outlined.FileDownload, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (saving) "Guardando PDF…" else "Descargar PDF")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptContent(receipt: OrderPaymentReceipt) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (receipt.paymentEnvironment == "SANDBOX") Text("OPERACIÓN DE PRUEBA", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(receipt.organizationName, style = MaterialTheme.typography.titleMedium)
        receipt.organizationTaxId?.takeIf(String::isNotBlank)?.let { Text("RUC $it", style = MaterialTheme.typography.bodySmall) }
        Text(receipt.branchName, style = MaterialTheme.typography.bodyMedium)
        receipt.branchAddress?.takeIf(String::isNotBlank)?.let { Text(it, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ReceiptDetail("Pedido", receipt.orderNumber)
        ReceiptDetail("Estado del pago", receipt.paymentLabel())
        ReceiptDetail("Verificado el", receiptDate(receipt.verifiedAtUtc))
        receipt.customerName?.takeIf(String::isNotBlank)?.let { ReceiptDetail("Socio", it) }
        receipt.customerDocumentMasked?.takeIf(String::isNotBlank)?.let { ReceiptDetail("Documento", it) }
        ReceiptDetail("Método de pago", receipt.methodLabel())
        receipt.paymentReference?.takeIf(String::isNotBlank)?.let { ReceiptDetail("Referencia", it) }
    }
    if (receipt.financialReviewRequired) Text("Requiere revisión del gimnasio. El retiro no está autorizado.",
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    if (receipt.paymentStatus == "DEVUELTO") Text("El pago fue devuelto. Esta constancia conserva el registro de la operación.",
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    HorizontalDivider()
    Text("Detalle de productos", style = MaterialTheme.typography.titleSmall)
    receipt.items.forEach { item ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            listOf(item.brand, item.presentation).filter(String::isNotBlank).joinToString(" · ").takeIf(String::isNotBlank)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ReceiptDetail("${item.quantity} × ${item.unitPrice.amountInSoles}", item.lineTotal.amountInSoles)
        }
    }
    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        receipt.subtotal?.let { ReceiptDetail("Subtotal", it.amountInSoles) }
        receipt.discount?.let { ReceiptDetail("Descuento", it.amountInSoles) }
        ReceiptDetail("Total del pedido", receipt.total.amountInSoles, prominent = true)
        ReceiptDetail("Importe verificado", receipt.verifiedAmount.amountInSoles)
        ReceiptDetail("Retiro", receipt.pickupLabel())
    }
    Text(receipt.internalDisclaimer(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ReceiptDetail(label: String, value: String, prominent: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.25f), style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (prominent) FontWeight.Bold else FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
