package com.gymvip.mobile.features.receipts

import androidx.compose.runtime.Composable
import com.gymvip.mobile.domain.model.OrderPaymentReceipt

interface ReceiptExporter {
    val supported: Boolean
    /** Returns a user-visible saved location, or null if the document picker was cancelled. */
    suspend fun save(receipt: OrderPaymentReceipt): String?
}

@Composable
expect fun rememberReceiptExporter(): ReceiptExporter
