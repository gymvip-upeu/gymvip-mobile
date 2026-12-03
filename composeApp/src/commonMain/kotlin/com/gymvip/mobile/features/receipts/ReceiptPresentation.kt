package com.gymvip.mobile.features.receipts

import com.gymvip.mobile.domain.model.OrderPaymentReceipt
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

fun OrderPaymentReceipt.paymentLabel(): String = when (paymentStatus) {
    "VERIFICADO" -> "Pago verificado"
    "DEVUELTO" -> "Pago devuelto"
    "PENDIENTE" -> "Pago pendiente"
    "RECHAZADO" -> "Pago rechazado"
    "EVIDENCIA_SUBIDA" -> "Evidencia en revisión"
    else -> "Estado por confirmar con el gimnasio"
}

fun OrderPaymentReceipt.methodLabel(): String = when (paymentMethod) {
    "EFECTIVO_MOSTRADOR", "EFECTIVO" -> "Efectivo en recepción"
    "TARJETA_PASARELA" -> "Pasarela de pago"
    "CULQI" -> "Culqi"
    "MERCADOPAGO_SANDBOX" -> "Mercado Pago · prueba"
    null, "" -> "No registrado"
    else -> paymentMethod.orEmpty().replace('_', ' ')
}

fun OrderPaymentReceipt.pickupLabel(): String = when (pickupStatus) {
    "PENDIENTE" -> "Pendiente"
    "EN_PREPARACION" -> "En preparación"
    "LISTO" -> "Listo para retiro"
    "ENTREGADO" -> "Entregado"
    "ANULADO" -> "Anulado"
    else -> "Consulta tu pedido"
}

fun receiptDate(utc: String): String = try {
    val date = Instant.parse(utc).toLocalDateTime(TimeZone.of("America/Lima"))
    "${date.dayOfMonth.toString().padStart(2, '0')}/${date.monthNumber.toString().padStart(2, '0')}/${date.year} · " +
        "${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')} (Lima)"
} catch (_: IllegalArgumentException) { "Fecha no disponible" }

fun receiptFilename(orderNumber: String): String {
    val safe = orderNumber.map { if (it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-') it else '_' }
        .joinToString("").trim('_').take(60).ifBlank { "pedido" }
    return "GYM-VIP-Constancia-$safe.pdf"
}

fun OrderPaymentReceipt.internalDisclaimer(): String =
    disclaimer?.takeIf(String::isNotBlank)
        ?: "Constancia interna. No es boleta ni factura electrónica SUNAT. El ticket de retiro se consulta por separado."
