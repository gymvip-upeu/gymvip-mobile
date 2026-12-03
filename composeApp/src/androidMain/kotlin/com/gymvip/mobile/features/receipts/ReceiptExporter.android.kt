package com.gymvip.mobile.features.receipts

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.gymvip.mobile.domain.model.OrderPaymentReceipt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberReceiptExporter(): ReceiptExporter {
    val context = LocalContext.current.applicationContext
    var pendingPicker by remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        pendingPicker?.complete(uri)
    }
    DisposableEffect(Unit) { onDispose { pendingPicker?.cancel() } }
    return remember(context, picker) {
        object : ReceiptExporter {
            override val supported = true
            override suspend fun save(receipt: OrderPaymentReceipt): String? {
                val bytes = withContext(Dispatchers.IO) { ReceiptPdf.create(receipt) }
                val filename = receiptFilename(receipt.orderNumber)
                if (Build.VERSION.SDK_INT >= 29) return withContext(Dispatchers.IO) {
                    saveReceiptPdfToDownloads(context, bytes, filename)
                }
                // Android 7–9: use the system picker instead of requesting broad storage access.
                val uri = withContext(Dispatchers.Main.immediate) {
                    check(pendingPicker == null) { "Ya hay una descarga en curso." }
                    val request = CompletableDeferred<Uri?>()
                    pendingPicker = request
                    try { picker.launch(filename); request.await() }
                    finally { if (pendingPicker === request) pendingPicker = null }
                } ?: return null
                return withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                        ?: error("No se pudo abrir el archivo elegido.")
                    "PDF guardado en la ubicación elegida."
                }
            }
        }
    }
}

/** Publishes only complete documents; a failed write cannot leave a broken PDF in Downloads. */
internal fun saveReceiptPdfToDownloads(context: Context, bytes: ByteArray, filename: String): String {
    check(Build.VERSION.SDK_INT >= 29)
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, filename)
        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GYMVIP")
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: error("No se pudo crear la constancia.")
    try {
        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("No se pudo escribir la constancia.")
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null) == 1)
    } catch (failure: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw failure
    }
    return "PDF guardado en Descargas/GYMVIP."
}
