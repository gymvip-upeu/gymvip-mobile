package com.gymvip.mobile.features.receipts

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.gymvip.mobile.domain.model.OrderItemSnapshot
import com.gymvip.mobile.domain.model.OrderPaymentReceipt
import java.io.ByteArrayOutputStream

/** Native, searchable A4 PDF. Does not store credentials, pickup tokens or unmasked documents. */
internal object ReceiptPdf {
    fun create(receipt: OrderPaymentReceipt): ByteArray {
        val document = PdfDocument()
        try {
            val layout = ReceiptLayout(document)
            layout.paragraph(receipt.organizationName, 17f, bold = true, color = layout.blue)
            receipt.organizationTaxId?.takeIf(String::isNotBlank)?.let { layout.paragraph("RUC $it") }
            layout.paragraph(receipt.branchName, bold = true)
            receipt.branchAddress?.takeIf(String::isNotBlank)?.let { layout.paragraph(it, color = layout.muted) }
            layout.gap(12f)
            if (receipt.paymentEnvironment == "SANDBOX") {
                layout.notice("OPERACIÓN DE PRUEBA · Entorno sandbox", warning = false)
            }
            layout.field("Pedido", receipt.orderNumber)
            layout.field("Estado actual del pago", receipt.paymentLabel())
            layout.field("Fecha de verificación", receiptDate(receipt.verifiedAtUtc))
            receipt.customerName?.takeIf(String::isNotBlank)?.let { layout.field("Socio", it) }
            receipt.customerDocumentMasked?.takeIf(String::isNotBlank)?.let { layout.field("Documento", it) }
            layout.field("Método de pago", receipt.methodLabel())
            receipt.paymentReference?.takeIf(String::isNotBlank)?.let { layout.field("Referencia", it) }
            if (receipt.financialReviewRequired) layout.notice("Requiere revisión del gimnasio. El retiro no está autorizado.", warning = true)
            if (receipt.paymentStatus == "DEVUELTO") layout.notice("Pago devuelto. Se conserva el registro histórico de la operación.", warning = true)
            layout.gap(10f)
            layout.startTable()
            receipt.items.forEach(layout::item)
            layout.endTable()
            layout.gap(12f)
            receipt.subtotal?.let { layout.total("Subtotal", it.amountInSoles) }
            receipt.discount?.let { layout.total("Descuento", it.amountInSoles) }
            layout.total("Total del pedido", receipt.total.amountInSoles, prominent = true)
            layout.total("Importe verificado", receipt.verifiedAmount.amountInSoles)
            layout.gap(12f)
            layout.field("Estado del retiro", receipt.pickupLabel())
            layout.paragraph(receipt.internalDisclaimer(), 9f, color = layout.muted)
            layout.finish()
            return ByteArrayOutputStream().use { output -> document.writeTo(output); output.toByteArray() }
        } finally { document.close() }
    }
}

private class ReceiptLayout(private val document: PdfDocument) {
    val blue = Color.rgb(30, 62, 98)
    val muted = Color.rgb(71, 85, 105)
    private val ink = Color.rgb(15, 23, 42)
    private val lineColor = Color.rgb(215, 223, 232)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var number = 0
    private var page: PdfDocument.Page? = null
    private lateinit var canvas: Canvas
    private var y = 0f
    private var table = false

    init { newPage() }

    private fun font(size: Float, bold: Boolean = false, color: Int = ink) {
        paint.textSize = size
        paint.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        paint.color = color
        paint.style = Paint.Style.FILL
    }
    private fun newPage() {
        page?.let { finishPage(it) }
        number++
        page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, number).create())
        canvas = requireNotNull(page).canvas
        canvas.drawColor(Color.WHITE)
        paint.color = blue
        canvas.drawRect(0f, 0f, 595f, 100f, paint)
        font(20f, true, Color.WHITE)
        canvas.drawText("GYM VIP", 40f, 43f, paint)
        font(13f, color = Color.WHITE)
        canvas.drawText("Constancia interna de compra", 40f, 70f, paint)
        paint.color = Color.rgb(231, 197, 121)
        canvas.drawRect(40f, 86f, 555f, 89f, paint)
        y = 124f
        if (table) tableHeader()
    }
    private fun finishPage(current: PdfDocument.Page) {
        paint.color = lineColor
        canvas.drawRect(40f, 792f, 555f, 793f, paint)
        font(8f, color = muted)
        canvas.drawText("GYM VIP · Documento interno · No es boleta ni factura", 40f, 810f, paint)
        val label = "Página $number"
        canvas.drawText(label, 555f - paint.measureText(label), 810f, paint)
        document.finishPage(current)
    }
    private fun ensure(height: Float) { if (y + height > 770f) newPage() }
    fun gap(height: Float) { ensure(height); y += height }
    private fun lines(text: String, width: Float): List<String> {
        val result = mutableListOf<String>()
        text.replace('\t', ' ').split('\n').forEach { paragraph ->
            var remaining = paragraph.trim()
            if (remaining.isEmpty()) result += ""
            while (remaining.isNotEmpty()) {
                var length = paint.breakText(remaining, true, width, null).coerceAtLeast(1)
                if (length < remaining.length) {
                    val space = remaining.lastIndexOf(' ', length - 1)
                    if (space > 0) length = space
                }
                result += remaining.take(length)
                remaining = remaining.drop(length).trimStart()
            }
        }
        return result
    }
    fun paragraph(text: String, size: Float = 10f, bold: Boolean = false, color: Int = ink) {
        font(size, bold, color)
        val wrapped = lines(text, 515f)
        wrapped.forEach {
            ensure(size * 1.45f)
            font(size, bold, color)
            canvas.drawText(it, 40f, y + size, paint)
            y += size * 1.45f
        }
        y += 3f
    }
    fun field(label: String, value: String) {
        font(10f)
        val values = lines(value, 340f)
        val height = maxOf(1, values.size) * 14f + 7f
        // A normal field stays together. Exceptionally long references flow across pages.
        if (height < 600f) ensure(height)
        font(9f, color = muted)
        canvas.drawText(label, 40f, y + 10f, paint)
        values.forEach { text ->
            ensure(14f)
            font(10f)
            canvas.drawText(text, 215f, y + 10f, paint)
            y += 14f
        }
        y += 7f
    }
    fun notice(text: String, warning: Boolean) {
        font(10f, true)
        val wrapped = lines(text, 491f)
        ensure(wrapped.size * 15f + 24f)
        paint.color = if (warning) Color.rgb(255, 241, 242) else Color.rgb(234, 241, 249)
        canvas.drawRect(40f, y, 555f, y + wrapped.size * 15f + 18f, paint)
        y += 9f
        wrapped.forEach {
            font(10f, true, if (warning) Color.rgb(159, 18, 57) else blue)
            canvas.drawText(it, 52f, y + 10f, paint)
            y += 15f
        }
        y += 15f
    }
    fun startTable() { ensure(60f); table = true; tableHeader() }
    private fun tableHeader() {
        paint.color = Color.rgb(237, 242, 247)
        canvas.drawRect(40f, y, 555f, y + 27f, paint)
        font(9f, true, blue)
        canvas.drawText("Producto", 48f, y + 17f, paint)
        canvas.drawText("Cant.", 324f, y + 17f, paint)
        canvas.drawText("P. unitario", 377f, y + 17f, paint)
        canvas.drawText("Importe", 488f, y + 17f, paint)
        y += 34f
    }
    fun item(item: OrderItemSnapshot) {
        font(10f, true)
        val name = lines(item.productName, 267f)
        font(9f)
        val description = listOf(item.brand, item.presentation).filter(String::isNotBlank).joinToString(" · ")
        val detail = if (description.isBlank()) emptyList() else lines(description, 267f)
        val rowHeight = name.size * 14f + detail.size * 13f + 20f
        if (rowHeight < 560f) ensure(rowHeight)
        var first = true
        (name.map { it to true } + detail.map { it to false }).forEach { (text, isName) ->
            ensure(15f)
            font(if (isName) 10f else 9f, isName, if (isName) ink else muted)
            canvas.drawText(text, 48f, y + 10f, paint)
            if (first) {
                font(9f)
                rightText(item.quantity.toString(), 346f, y + 10f)
                rightText(item.unitPrice.amountInSoles, 446f, y + 10f)
                font(9f, true)
                rightText(item.lineTotal.amountInSoles, 547f, y + 10f)
                first = false
            }
            y += if (isName) 14f else 13f
        }
        y += 8f
        paint.color = lineColor
        canvas.drawRect(40f, y, 555f, y + 0.6f, paint)
        y += 9f
    }
    private fun rightText(text: String, right: Float, baseline: Float) {
        canvas.drawText(text, right - paint.measureText(text), baseline, paint)
    }
    fun endTable() { table = false }
    fun total(label: String, amount: String, prominent: Boolean = false) {
        ensure(if (prominent) 38f else 23f)
        if (prominent) {
            paint.color = Color.rgb(234, 241, 249)
            canvas.drawRect(40f, y, 555f, y + 32f, paint)
        }
        font(if (prominent) 13f else 10f, prominent, if (prominent) blue else ink)
        canvas.drawText(label, 48f, y + if (prominent) 21f else 12f, paint)
        rightText(amount, 547f, y + if (prominent) 21f else 12f)
        y += if (prominent) 38f else 23f
    }
    fun finish() { page?.let { finishPage(it) }; page = null }
}
