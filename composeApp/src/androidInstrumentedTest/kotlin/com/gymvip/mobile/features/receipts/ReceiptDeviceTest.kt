package com.gymvip.mobile.features.receipts

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import com.gymvip.mobile.MainActivity
import com.gymvip.mobile.domain.model.*
import com.gymvip.mobile.presentation.theme.GymVipTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Uses invented sandbox records; no live purchase, verification or customer data is created. */
class ReceiptDeviceTest {
    private fun fixture(count: Int = 2): OrderPaymentReceipt {
        val items = List(count) { i -> OrderItemSnapshot("Creatina monohidratada de prueba ${i + 1}", "Marca demostración",
            "Envase de 300 g · Sin sabor", 1, MoneyPen(15900), MoneyPen(15900)) }
        return OrderPaymentReceipt("qa-order", "QA-PDF-${System.currentTimeMillis()}", "Gimnasio de prueba", "Sede de demostración",
            "2026-12-02T15:30:00Z", MoneyPen(15900L * count), MoneyPen(15900L * count), "VERIFICADO", false,
            "SANDBOX", items, organizationTaxId = "PRUEBA", branchAddress = "Dirección ficticia · Lima",
            customerName = "Socio de prueba", customerDocumentMasked = "***123", paymentMethod = "MERCADOPAGO_SANDBOX",
            paymentReference = "REFERENCIA-DE-PRUEBA", subtotal = MoneyPen(15900L * count), discount = MoneyPen.ZERO,
            pickupStatus = "PENDIENTE")
    }

    @Test fun nativePdfSupportsMultiplePagesAndDownloadsArePublishedComplete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val receipt = fixture(35)
        val bytes = ReceiptPdf.create(receipt)
        assertTrue(bytes.size > 2000)
        assertEquals("%PDF", bytes.take(4).toByteArray().toString(Charsets.US_ASCII))
        val file = File(context.getExternalFilesDir(null), "receipt-multipage-qa.pdf")
        file.writeBytes(bytes)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertTrue("Long receipts must paginate", renderer.pageCount >= 3)
                listOf(0, renderer.pageCount - 1).forEach { index ->
                    renderer.openPage(index).use { page ->
                        assertEquals(595, page.width)
                        assertEquals(842, page.height)
                        val bitmap = Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, Matrix().apply { setScale(2f, 2f) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(context.getExternalFilesDir(null), "receipt-page-$index-qa.png").outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bitmap.recycle()
                    }
                }
            }
        }
        val filename = receiptFilename(receipt.orderNumber)
        try {
            assertEquals("PDF guardado en Descargas/GYMVIP.", saveReceiptPdfToDownloads(context, bytes, filename))
            context.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads.SIZE, MediaStore.Downloads.IS_PENDING, MediaStore.Downloads.MIME_TYPE),
                "${MediaStore.Downloads.DISPLAY_NAME} = ?", arrayOf(filename), null)!!.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(bytes.size.toLong(), cursor.getLong(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals("application/pdf", cursor.getString(2))
            }
        } finally {
            context.contentResolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${MediaStore.Downloads.DISPLAY_NAME} = ?", arrayOf(filename))
        }
    }

    @Test fun receiptDialogCanDownloadWithoutStoragePermissionOrBrowser() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val receipt = fixture()
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        val args = InstrumentationRegistry.getArguments()
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    GymVipTheme(themePreference = args.getString("qaTheme", "DARK"),
                        fontScale = args.getString("qaFontScale", "1.0").toFloat(), showGuides = false) {
                        Surface(Modifier.fillMaxSize()) { PaymentReceiptDialog(receipt, false, null, {}) }
                    }
                }
            }
            instrumentation.waitForIdleSync()
            val deadline = System.currentTimeMillis() + 8000
            var download: AccessibilityNodeInfo? = null
            while (download == null && System.currentTimeMillis() < deadline) {
                download = find(instrumentation.uiAutomation.rootInActiveWindow, "Descargar PDF")
                if (download == null) Thread.sleep(150)
            }
            assertNotNull("Receipt download button is reachable", download)
            instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                File(context.getExternalFilesDir(null), "receipt-dialog-qa.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bitmap.recycle()
            }
            var actionNode = download
            while (actionNode != null && !actionNode.isClickable) actionNode = actionNode.parent
            assertTrue("Download action is clickable", actionNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
            val saveDeadline = System.currentTimeMillis() + 10000
            var saved = false
            while (!saved && System.currentTimeMillis() < saveDeadline) {
                saved = find(instrumentation.uiAutomation.rootInActiveWindow, "PDF guardado en Descargas/GYMVIP.") != null
                if (!saved) Thread.sleep(150)
            }
            assertTrue("The UI must confirm a completed download", saved)
        } finally {
            context.contentResolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${MediaStore.Downloads.DISPLAY_NAME} = ?", arrayOf(receiptFilename(receipt.orderNumber)))
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }
    private fun find(node: AccessibilityNodeInfo?, text: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString() == text) return node
        repeat(node.childCount) { index -> find(node.getChild(index), text)?.let { return it } }
        return null
    }
}
